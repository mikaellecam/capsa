package app.capsa.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.feature.library.components.aggregateFolderReports
import app.capsa.source.local.LocalFileImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val repository: CapsaRepository,
    private val fileImporter: LocalFileImporter = LocalFileImporter(),
) : ViewModel() {

    private val controls = MutableStateFlow(LibraryControlState())

    private val collectionsDataFlow = combine(
        repository.observeCollections(),
        repository.observeAllCollectionEntries(),
    ) { collections, entries ->
        shelfCollectionsOnly(collections) to entries
    }

    // Building the shelves gets slow with large libraries, so it stays off the UI thread and skips outdated states.
    private val contentFlow = combine(
        repository.observeAllWorks(),
        repository.observeWorkIdsWithFile(),
        collectionsDataFlow,
        controls,
    ) { allWorks, workIdsWithFile, (shelves, entries), control ->
        buildLibraryUiState(
            allWorks = allWorks,
            workIdsWithFile = workIdsWithFile,
            shelves = shelves,
            entries = entries,
            control = control,
        )
    }.conflate().flowOn(Dispatchers.Default)

    // The search field must echo each keystroke at once, or fast typing would lose characters.
    val uiState: StateFlow<LibraryUiState> = combine(
        contentFlow,
        controls,
        repository.observeVolumeLabels(),
    ) { content, control, volumeLabels ->
        content.copy(
            searchExpanded = control.searchExpanded,
            searchQuery = control.searchQuery,
            volumeLabels = volumeLabels,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun openCollection(collectionId: String?) {
        controls.update { current ->
            current.copy(activeCollectionId = collectionId)
        }
    }

    fun navigateUpCollection() {
        val parentId = uiState.value.activeCollection?.parentCollectionId
        controls.update { it.copy(activeCollectionId = parentId) }
    }

    fun saveCollection(
        editing: ReadingCollection?,
        name: String,
        description: String?,
        parentId: String?,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val updated = editing?.copy(
            name = cleanName,
            description = description,
            parentCollectionId = parentId,
        ) ?: ReadingCollection(
            name = cleanName,
            description = description,
            kind = CollectionKind.SHELF,
            parentCollectionId = parentId,
        )
        viewModelScope.launch {
            repository.upsertCollection(updated)
        }
    }

    fun createCollectionFromDrag(
        name: String,
        description: String?,
        parentId: String?,
        workIds: List<String>,
        childCollectionIds: List<String>,
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val sourceCollectionId = uiState.value.activeCollectionId
        viewModelScope.launch {
            repository.createCollectionWithItems(
                name = cleanName,
                description = description,
                parentCollectionId = parentId,
                workIds = workIds,
                childCollectionIds = childCollectionIds,
                removeFromCollectionId = sourceCollectionId,
            )
        }
    }

    fun commitShelfOrder(orderedItems: List<LibraryShelfItem>) {
        if (orderedItems.isEmpty()) return
        val activeColId = uiState.value.activeCollectionId
        val orderPayload = orderedItems.map { it.toShelfOrderItem() }
        viewModelScope.launch {
            if (activeColId != null) {
                repository.reorderCollectionContents(activeColId, orderPayload)
            } else {
                repository.reorderHomeShelf(orderPayload)
            }
        }
    }

    fun dropWorkIntoCollection(workId: String, targetCollectionId: String) {
        val fromCollectionId = uiState.value.activeCollectionId
        viewModelScope.launch {
            repository.moveWorkToCollection(
                workId = workId,
                targetCollectionId = targetCollectionId,
                removeFromCollectionId = fromCollectionId,
            )
        }
    }

    fun nestCollectionInto(sourceCollectionId: String, targetCollectionId: String) {
        val shelves = uiState.value.allShelfCollections
        if (!canNestCollection(sourceCollectionId, targetCollectionId, shelves)) return
        viewModelScope.launch {
            repository.reparentCollection(
                collectionId = sourceCollectionId,
                newParentId = targetCollectionId,
            )
        }
    }

    fun moveItemOutOfActiveCollection(item: LibraryShelfItem) {
        val active = uiState.value.activeCollection ?: return
        viewModelScope.launch {
            when (item) {
                is LibraryShelfItem.WorkTile -> repository.moveWorkOutOfCollection(
                    workId = item.work.id,
                    fromCollectionId = active.id,
                    parentCollectionId = active.parentCollectionId,
                )
                is LibraryShelfItem.CollectionTile -> repository.reparentCollection(
                    collectionId = item.summary.collection.id,
                    newParentId = active.parentCollectionId,
                )
            }
        }
    }

    fun deleteCollection(collection: ReadingCollection) {
        controls.update { current ->
            val nextId = if (current.activeCollectionId == collection.id) {
                collection.parentCollectionId
            } else {
                current.activeCollectionId
            }
            current.copy(activeCollectionId = nextId)
        }
        viewModelScope.launch {
            repository.softDeleteCollection(collection.id)
        }
    }

    fun toggleWorkInCollection(collectionId: String, workId: String, include: Boolean) {
        viewModelScope.launch {
            if (include) {
                repository.upsertCollectionEntry(
                    CollectionEntry(
                        collectionId = collectionId,
                        workId = workId,
                        rankPosition = 0,
                    ),
                )
            } else {
                repository.deleteCollectionEntry(collectionId = collectionId, workId = workId)
            }
        }
    }

    fun toggleSearch() {
        controls.update { current ->
            val nextExpanded = !current.searchExpanded
            current.copy(
                searchExpanded = nextExpanded,
                searchQuery = if (nextExpanded) current.searchQuery else "",
            )
        }
    }

    fun updateSearchQuery(query: String) {
        controls.update { it.copy(searchQuery = query) }
    }

    fun clearSearch() {
        controls.update {
            it.copy(searchQuery = "", searchExpanded = false)
        }
    }

    fun dismissSecurityReport() {
        controls.update { it.copy(activeSecurityReport = null, lastImportedWorkId = null) }
    }

    fun importSingleFile(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected document"
            controls.update {
                it.copy(
                    lastImportedWorkId = null,
                    activeSecurityReport = SecurityReport(
                        fileName = fileName,
                        detectedFormat = null,
                        status = SecurityStatus.CHECKING,
                        headline = "Scanning file in Security Gate…",
                        summary = "Verifying magic bytes, archive boundaries, and active content.",
                    ),
                )
            }
            val report = fileImporter.importUri(
                context = appContext,
                uri = uri,
                repository = repository,
            )
            controls.update {
                it.copy(
                    lastImportedWorkId = report.workId,
                    activeSecurityReport = report,
                )
            }
        }
    }

    fun importSafFolder(context: Context, treeUri: Uri) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val folderName = treeUri.lastPathSegment?.substringAfterLast('/') ?: "Local Folder"
            controls.update {
                it.copy(
                    lastImportedWorkId = null,
                    activeSecurityReport = SecurityReport(
                        fileName = folderName,
                        detectedFormat = null,
                        status = SecurityStatus.CHECKING,
                        headline = "Scanning SAF folder in Security Gate…",
                        summary = "Checking EPUB, PDF, and comic files inside the selected folder.",
                    ),
                )
            }
            val startMs = System.currentTimeMillis()
            val reports = fileImporter.importSafFolder(
                context = appContext,
                treeUri = treeUri,
                repository = repository,
            )
            val elapsedMs = System.currentTimeMillis() - startMs
            val firstImportedId = reports.firstOrNull { isImportedReport(it) }?.workId
            val displayFolderName = treeUri.lastPathSegment?.substringAfterLast('/') ?: "Watched Folder"
            controls.update {
                it.copy(
                    lastImportedWorkId = firstImportedId,
                    activeSecurityReport = aggregateFolderReports(
                        folderName = displayFolderName,
                        reports = reports,
                        durationMs = elapsedMs,
                    ),
                )
            }
        }
    }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LibraryViewModel(repository) as T
            }
    }
}
