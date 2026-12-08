package app.capsa.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.Work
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

    val uiState: StateFlow<LibraryUiState> = combine(
        libraryWorksFlow,
        repository.observeAllWorks(),
        repository.observeWishlistWorks(),
        continueFormatFlow,
        controls,
    ) { libraryWorks, allWorks, wishlistWorks, continueFormatLabel, control ->
        val continueWork = selectContinueWork(libraryWorks)
        val filteredWorks = filterLibraryWorks(
            libraryWorks = libraryWorks,
            allWorks = allWorks,
            selectedFilter = control.selectedFilter,
            searchQuery = control.searchQuery,
        )
        LibraryUiState(
            selectedFilter = control.selectedFilter,
            searchExpanded = control.searchExpanded,
            searchQuery = control.searchQuery,
            wishlistCount = wishlistWorks.size,
            continueWork = continueWork,
            continueFormatLabel = continueFormatLabel,
            filteredWorks = filteredWorks,
            activeSecurityReport = control.activeSecurityReport,
            lastImportedWorkId = control.lastImportedWorkId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun selectFilter(filter: String) {
        controls.update { it.copy(selectedFilter = filter) }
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
        controls.update { it.copy(searchQuery = "", selectedFilter = "All") }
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

data class LibraryUiState(
    val selectedFilter: String = "All",
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val wishlistCount: Int = 0,
    val continueWork: Work? = null,
    val continueFormatLabel: String = "READ",
    val filteredWorks: List<Work> = emptyList(),
    val activeSecurityReport: SecurityReport? = null,
    val lastImportedWorkId: String? = null,
)

private data class LibraryControlState(
    val selectedFilter: String = "All",
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val activeSecurityReport: SecurityReport? = null,
    val lastImportedWorkId: String? = null,
)

private fun isImportedReport(report: SecurityReport): Boolean =
    report.status == SecurityStatus.VERIFIED || report.status == SecurityStatus.SANITIZED

private fun selectContinueWork(libraryWorks: List<Work>): Work? =
    libraryWorks.firstOrNull { it.status == ReadingStatus.READING && it.progressPercent > 0f }
        ?: libraryWorks.firstOrNull { it.status == ReadingStatus.READING }
        ?: libraryWorks.firstOrNull()

private fun filterLibraryWorks(
    libraryWorks: List<Work>,
    allWorks: List<Work>,
    selectedFilter: String,
    searchQuery: String,
): List<Work> {
    val baseList = when (selectedFilter) {
        "Books" -> libraryWorks.filter {
            it.mediaType == MediaType.BOOK || it.mediaType == MediaType.AUDIOBOOK
        }
        "Manga" -> libraryWorks.filter { it.mediaType == MediaType.MANGA }
        "Webtoons" -> libraryWorks.filter { it.mediaType == MediaType.WEBTOON }
        "Tracked" -> allWorks.filter { isTrackedWork(it) }
        else -> libraryWorks
    }
    val query = searchQuery.trim()
    return if (query.isEmpty()) baseList else baseList.filter { it.matchesQuery(query) }
}

private fun isTrackedWork(work: Work): Boolean {
    val hasExternalLabel = !work.externalSourceLabel.isNullOrBlank() &&
        work.externalSourceLabel != "Local Storage"
    return work.externalIds.isNotEmpty() || hasExternalLabel
}

private fun Work.matchesQuery(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        authors.any { it.contains(query, ignoreCase = true) } ||
        tags.any { it.contains(query, ignoreCase = true) }
