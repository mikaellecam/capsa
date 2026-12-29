package app.capsa.feature.discover

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CapsaServer
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.source.local.LocalFileImporter
import app.capsa.source.local.blockedFilesLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SourcesPluginsUiState(
    val libraryWorkCount: Int = 0,
    val activeSecurityReport: SecurityReport? = null,
    val isImporting: Boolean = false,
    val mountedFolderLabel: String? = null,
    /** Which side of Discover is open; null until the last choice has loaded. */
    val showComics: Boolean? = null,
    /** The sites of that side. */
    val searchSites: SearchSites = SearchSites(),
    val capsaServer: CapsaServer? = null,
)

internal class SourcesPluginsViewModel(
    private val repository: CapsaRepository,
    private val importer: LocalFileImporter = LocalFileImporter(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SourcesPluginsUiState())
    val uiState: StateFlow<SourcesPluginsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.preferencesStore.discoverShowsComics.collectLatest { comics ->
                repository.preferencesStore.searchSites(comics).collect { sites ->
                    _uiState.update { it.copy(showComics = comics, searchSites = sites) }
                }
            }
        }
        viewModelScope.launch {
            repository.preferencesStore.capsaServer.collect { server ->
                _uiState.update { it.copy(capsaServer = server) }
            }
        }
        viewModelScope.launch {
            repository.observeLibraryWorks().collect { works ->
                _uiState.update { it.copy(libraryWorkCount = works.size) }
            }
        }
    }

    fun importSingleFile(
        context: Context,
        uri: Uri,
    ) {
        val appContext = context.applicationContext
        val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected file"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImporting = true,
                    activeSecurityReport = SecurityReport(
                        fileName = fileName,
                        detectedFormat = null,
                        status = SecurityStatus.CHECKING,
                        headline = "Scanning via Pre-Import Security Gate…",
                        summary = "Checking magic bytes, archive paths, and embedded scripts.",
                    ),
                )
            }
            val report = importer.importUri(appContext, uri, repository)
            _uiState.update {
                it.copy(
                    activeSecurityReport = report,
                    isImporting = false,
                )
            }
        }
    }

    fun importSafFolder(
        context: Context,
        treeUri: Uri,
    ) {
        val appContext = context.applicationContext
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val folderLabel = treeUri.lastPathSegment?.substringAfterLast(':') ?: "Selected SAF Folder"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    mountedFolderLabel = folderLabel,
                    isImporting = true,
                    activeSecurityReport = SecurityReport(
                        fileName = folderLabel,
                        detectedFormat = null,
                        status = SecurityStatus.CHECKING,
                        headline = "Scanning SAF folder through Security Gate…",
                        summary = "Verifying EPUB, PDF, and comic files inside your local folder.",
                    ),
                )
            }
            val reports = importer.importSafFolder(appContext, treeUri, repository)
            _uiState.update {
                it.copy(
                    activeSecurityReport = buildSafFolderSummaryReport(folderLabel, reports),
                    isImporting = false,
                )
            }
        }
    }

    fun setDefaultSearchSite(site: SearchSite) = updateSearchSites { it.copy(defaultTemplate = site.urlTemplate) }

    fun addSearchSite(site: SearchSite) = updateSearchSites { sites ->
        if (sites.all.any { it.urlTemplate == site.urlTemplate }) sites else sites.copy(custom = sites.custom + site)
    }

    fun removeSearchSite(site: SearchSite) = updateSearchSites { it.copy(custom = it.custom - site) }

    private fun updateSearchSites(transform: (SearchSites) -> SearchSites) {
        val comics = _uiState.value.showComics ?: return
        viewModelScope.launch { repository.preferencesStore.updateSearchSites(comics, transform) }
    }

    fun selectMedium(comics: Boolean) {
        viewModelScope.launch { repository.preferencesStore.setDiscoverShowsComics(comics) }
    }

    fun dismissSecurityReport() {
        _uiState.update { it.copy(activeSecurityReport = null) }
    }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SourcesPluginsViewModel(repository) as T
            }
    }
}

private fun buildSafFolderSummaryReport(
    folderLabel: String,
    reports: List<SecurityReport>,
): SecurityReport {
    val duplicateCount = reports.count { it.isDuplicate }
    val verifiedCount = reports.count {
        !it.isDuplicate && (it.status == SecurityStatus.VERIFIED || it.status == SecurityStatus.SANITIZED)
    }
    val rejectedCount = reports.count { it.status == SecurityStatus.REJECTED }

    val status = when {
        reports.isEmpty() -> SecurityStatus.UNVERIFIED
        rejectedCount == reports.size -> SecurityStatus.REJECTED
        rejectedCount > 0 -> SecurityStatus.SANITIZED
        else -> SecurityStatus.VERIFIED
    }
    val headline = if (reports.isEmpty()) {
        "No supported reading files found"
    } else {
        "Imported $verifiedCount file(s) · $duplicateCount already in library · $rejectedCount blocked"
    }
    val summary = if (reports.isEmpty()) {
        "Folder contained no EPUB, PDF, or comic files."
    } else {
        listOfNotNull("Checked ${reports.size} file(s).", blockedFilesLabel(reports)).joinToString(" ")
    }

    return SecurityReport(
        fileName = folderLabel,
        detectedFormat = reports.firstOrNull()?.detectedFormat,
        status = status,
        headline = headline,
        summary = summary,
        findings = reports.flatMap { it.findings }.take(8),
    )
}
