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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val repository: CapsaRepository,
    private val fileImporter: LocalFileImporter = LocalFileImporter(),
) : ViewModel() {

    private val controls = MutableStateFlow(LibraryControlState())

    private val libraryWorksFlow = repository.observeLibraryWorks()

    private val continueFormatFlow = libraryWorksFlow
        .map { selectContinueWork(it) }
        .distinctUntilChanged()
        .flatMapLatest { work ->
            if (work == null) {
                flowOf("READ")
            } else {
                repository.observeSourcesForWork(work.id).map { sources ->
                    sources.firstOrNull()?.format?.name ?: work.mediaType.shortBadge()
                }
            }
        }

    private val collectionsDataFlow = combine(
        repository.observeCollections(),
        repository.observeAllCollectionEntries(),
    ) { collections, entries ->
        shelfCollectionsOnly(collections) to entries
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            libraryWorksFlow,
            repository.observeAllWorks(),
            repository.observeWishlistWorks(),
        ) { libraryWorks, allWorks, wishlistWorks -> Triple(libraryWorks, allWorks, wishlistWorks) },
        continueFormatFlow,
        collectionsDataFlow,
        controls,
    ) { (libraryWorks, allWorks, wishlistWorks), continueFormatLabel, (shelves, entries), control ->
        buildLibraryUiState(
            libraryWorks = libraryWorks,
            allWorks = allWorks,
            wishlistCount = wishlistWorks.size,
            continueFormatLabel = continueFormatLabel,
            shelves = shelves,
            entries = entries,
            control = control,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun selectFilter(filter: String) {
        controls.update { current ->
            current.copy(
                selectedFilter = filter,
                activeCollectionId = if (filter == "Collections") current.activeCollectionId else null,
            )
        }
    }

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

    fun reorderShelf(draggedKey: String, targetKey: String, insertAfter: Boolean) {
        val state = uiState.value
        val activeColId = state.activeCollectionId
        val currentItems = when {
            activeColId != null -> state.activeCollectionItems
            state.selectedFilter == "Collections" -> state.rootCollections.map { LibraryShelfItem.CollectionTile(it) }
            else -> state.homeShelfItems
        }
        val reordered = reorderShelfItems(
            items = currentItems,
            draggedKey = draggedKey,
            targetKey = targetKey,
            insertAfter = insertAfter,
        ) ?: return
        val orderPayload = reordered.map { it.toShelfOrderItem() }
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

    fun resetFilters() {
        controls.update {
            it.copy(searchQuery = "", selectedFilter = "All", activeCollectionId = null)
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
                        summary = "Verifying magic bytes, archive boundaries, and sanitizing active content.",
                    ),
                )
            }
            val report = fileImporter.importUri(
                context = appContext,
                uri = uri,
                repository = repository,
            )
            val resolvedWorkId = resolveImportedWorkId(report)
            controls.update {
                it.copy(
                    lastImportedWorkId = resolvedWorkId,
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
                        summary = "Checking EPUB, CBZ, and PDF files inside the selected folder.",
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
            val firstImportedReport = reports.firstOrNull { isImportedReport(it) }
            val firstImportedId = firstImportedReport?.let { resolveImportedWorkId(it) }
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

    private suspend fun resolveImportedWorkId(report: SecurityReport): String? =
        report.outputFilePath
            ?.let { File(it).nameWithoutExtension }
            ?.takeIf { candidateId -> repository.getWork(candidateId) != null }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LibraryViewModel(repository) as T
            }
    }
}
