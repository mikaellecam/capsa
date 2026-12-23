package app.capsa.feature.discover

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.source.local.LocalFileImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal data class ServerConnectionEntry(
    val id: String,
    val name: String,
    val protocol: String,
    val description: String,
    val endpointUrl: String,
    val statusLabel: String,
    val isConnected: Boolean,
)

internal val DefaultServerConnections = listOf(
    ServerConnectionEntry(
        id = "standard_ebooks_opds",
        name = "Standard Ebooks",
        protocol = "OPDS 1.2",
        description = "Free, carefully typeset public-domain EPUBs",
        endpointUrl = "https://standardebooks.org/feeds/opds",
        statusLabel = "Active",
        isConnected = true,
    ),
    ServerConnectionEntry(
        id = "kavita",
        name = "Kavita",
        protocol = "OPDS / API",
        description = "Self-hosted Books, Manga & Comics server",
        endpointUrl = "",
        statusLabel = "Not configured",
        isConnected = false,
    ),
    ServerConnectionEntry(
        id = "komga",
        name = "Komga",
        protocol = "OPDS v1/v2",
        description = "Self-hosted CBZ / CBR / EPUB media server",
        endpointUrl = "",
        statusLabel = "Not configured",
        isConnected = false,
    ),
    ServerConnectionEntry(
        id = "suwayomi",
        name = "Suwayomi",
        protocol = "Tachidesk",
        description = "Self-hosted Manga catalog & chapter sync server",
        endpointUrl = "",
        statusLabel = "Not configured",
        isConnected = false,
    ),
)

internal data class SourcesPluginsUiState(
    val libraryWorkCount: Int = 0,
    val activeSecurityReport: SecurityReport? = null,
    val isImporting: Boolean = false,
    val mountedFolderLabel: String? = null,
    val serverConnections: List<ServerConnectionEntry> = DefaultServerConnections,
    val editingServer: ServerConnectionEntry? = null,
    val serverUrlDraft: String = "",
    val serverTestStatus: String? = null,
    val isTestingServer: Boolean = false,
    val searchSites: SearchSites = SearchSites(),
)

internal class SourcesPluginsViewModel(
    private val repository: CapsaRepository,
    private val importer: LocalFileImporter = LocalFileImporter(),
    private val httpClient: OkHttpClient = defaultProbeHttpClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SourcesPluginsUiState())
    val uiState: StateFlow<SourcesPluginsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.preferencesStore.searchSites.collect { sites ->
                _uiState.update { it.copy(searchSites = sites) }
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
                        summary = "Verifying EPUB, CBZ, and PDF files inside your local folder.",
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
        viewModelScope.launch { repository.preferencesStore.updateSearchSites(transform) }
    }

    fun dismissSecurityReport() {
        _uiState.update { it.copy(activeSecurityReport = null) }
    }

    fun openAddCustomOpdsDialog() {
        val draftServer = ServerConnectionEntry(
            id = "custom_opds_${System.currentTimeMillis()}",
            name = "Custom OPDS Catalog",
            protocol = "OPDS",
            description = "User-configured OPDS 1.2 / 2.0 server",
            endpointUrl = "https://",
            statusLabel = "Not configured",
            isConnected = false,
        )
        _uiState.update {
            it.copy(
                editingServer = draftServer,
                serverUrlDraft = "https://",
                serverTestStatus = null,
            )
        }
    }

    fun openConfigureServerDialog(server: ServerConnectionEntry) {
        _uiState.update {
            it.copy(
                editingServer = server,
                serverUrlDraft = server.endpointUrl.ifBlank { "https://" },
                serverTestStatus = null,
            )
        }
    }

    fun dismissServerDialog() {
        _uiState.update { it.copy(editingServer = null) }
    }

    fun onServerUrlDraftChange(url: String) {
        _uiState.update {
            it.copy(
                serverUrlDraft = url,
                serverTestStatus = null,
            )
        }
    }

    fun saveAndTestServer() {
        val server = _uiState.value.editingServer ?: return
        val trimmedUrl = _uiState.value.serverUrlDraft.trim()
        if (!trimmedUrl.startsWith("http")) return

        viewModelScope.launch {
            _uiState.update { it.copy(isTestingServer = true) }
            val reachable = probeServerEndpoint(trimmedUrl)
            val updated = server.copy(
                endpointUrl = trimmedUrl,
                statusLabel = if (reachable) "Connected" else "Saved (offline)",
                isConnected = true,
            )
            val testMessage = if (reachable) {
                "Connected · Endpoint verified"
            } else {
                "Saved · Will sync when server is reachable"
            }

            _uiState.update { state ->
                val updatedList = upsertServer(state.serverConnections, updated)
                state.copy(
                    isTestingServer = false,
                    serverConnections = updatedList,
                    serverTestStatus = testMessage,
                    editingServer = null,
                )
            }
        }
    }

    private suspend fun probeServerEndpoint(url: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Capsa/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful || it.code in 300..405 }
        }.getOrDefault(false)
    }

    private fun upsertServer(
        current: List<ServerConnectionEntry>,
        updated: ServerConnectionEntry,
    ): List<ServerConnectionEntry> {
        val index = current.indexOfFirst { it.id == updated.id }
        return if (index >= 0) {
            current.toMutableList().apply { this[index] = updated }
        } else {
            current + updated
        }
    }

    companion object {
        private val defaultProbeHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        }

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
        "Folder contained no EPUB, CBZ, or PDF files."
    } else {
        "Scanned ${reports.size} file(s) from SAF storage via Pre-Import Security Gate."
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
