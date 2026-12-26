package app.capsa.feature.discover

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.MediaType
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SourceType
import app.capsa.core.security.BrowserSecurityGuard
import app.capsa.core.security.PreImportSecurityGate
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
import java.io.File

internal data class BrowserImportToast(
    val report: SecurityReport,
    val importedWorkId: String? = null,
)

internal data class SmartBrowserWebCallbacks(
    val onWebViewCreated: (WebView) -> Unit,
    val onProgressChanged: (Int) -> Unit,
    val onPageStarted: (url: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onPageFinished: (url: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    val onTrackerOrSchemeBlocked: () -> Unit,
    val onBlockedNavigation: (String) -> Unit,
    val onUnsupportedDownload: (url: String, contentDisposition: String?, mimeType: String?) -> Unit,
    val onInterceptDownload: (
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        userAgent: String?,
    ) -> Unit,
)

internal data class SmartBrowserUiState(
    /** Null until the saved search sites have loaded. */
    val startUrl: String? = null,
    val currentUrl: String = "",
    val addressInput: String = "",
    val searchSites: SearchSites = SearchSites(),
    val pageProgress: Int = 0,
    val isLoadingPage: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedCount: Int = 0,
    val sessionMessage: String? = null,
    val activeToast: BrowserImportToast? = null,
) {
    val isHttps: Boolean
        get() = currentUrl.startsWith("https://", ignoreCase = true)
}

internal class SmartBrowserViewModel(
    initialQuery: String,
    private val mediaType: MediaType,
    series: String?,
    private val repository: CapsaRepository,
    private val httpClient: OkHttpClient = defaultBrowserHttpClient,
    private val importer: LocalFileImporter = LocalFileImporter(securityGate = PreImportSecurityGate()),
) : ViewModel() {

    private var searchQuery = initialQuery

    /** The open page and its history, so that returning from a reader does not start the search over. */
    var savedPages: Bundle? = null

    private val _uiState = MutableStateFlow(SmartBrowserUiState())
    val uiState: StateFlow<SmartBrowserUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val seriesUrl = series?.let { seriesAddress(it) }
            repository.preferencesStore.searchSites(mediaType.isComic).collect { sites ->
                _uiState.update {
                    val url = it.startUrl ?: seriesUrl ?: urlForSite(sites.default)
                    if (it.startUrl == null) {
                        it.copy(startUrl = url, currentUrl = url, addressInput = url, searchSites = sites)
                    } else {
                        it.copy(searchSites = sites)
                    }
                }
            }
        }
    }

    /** Null if the series is gone or its address is unsafe: a restored backup may hold any address. */
    private suspend fun seriesAddress(workId: String): String? =
        repository.getSourcesForWork(workId).firstOrNull { it.sourceType == SourceType.WEB }
            ?.uriOrRemoteId
            ?.takeIf { isPublicHttpsUrl(it) && !BrowserSecurityGuard.isBlockedNavigationUrl(it) }

    /** The current search on another site. */
    fun urlForSite(site: SearchSite): String = browserSearchUrl(site, searchQuery, mediaType)

    fun onAddressInputChange(value: String) {
        _uiState.update { it.copy(addressInput = value) }
    }

    fun resolveNavigationTarget(rawInput: String): String? {
        val target = parseBrowserAddress(rawInput) ?: run {
            searchQuery = rawInput.trim()
            urlForSite(_uiState.value.searchSites.default)
        }
        if (BrowserSecurityGuard.isBlockedNavigationUrl(target)) {
            onBlockedNavigation(target)
            return null
        }
        _uiState.update {
            it.copy(
                addressInput = target,
                currentUrl = target,
            )
        }
        return target
    }

    fun onProgressChanged(newProgress: Int) {
        _uiState.update {
            it.copy(
                pageProgress = newProgress,
                isLoadingPage = newProgress < 100,
            )
        }
    }

    fun onPageStarted(
        url: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
    ) {
        _uiState.update { state ->
            state.copy(
                isLoadingPage = true,
                currentUrl = if (!url.isNullOrBlank()) url else state.currentUrl,
                addressInput = if (!url.isNullOrBlank()) url else state.addressInput,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
    }

    fun onPageFinished(
        url: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
    ) {
        _uiState.update { state ->
            state.copy(
                isLoadingPage = false,
                currentUrl = if (!url.isNullOrBlank()) url else state.currentUrl,
                addressInput = if (!url.isNullOrBlank()) url else state.addressInput,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
    }

    fun onTrackerOrSchemeBlocked() {
        _uiState.update { it.copy(blockedCount = it.blockedCount + 1) }
    }

    fun onBlockedNavigation(url: String) {
        _uiState.update {
            it.copy(
                blockedCount = it.blockedCount + 1,
                activeToast = BrowserImportToast(
                    report = blockedUrlSecurityReport(url),
                    importedWorkId = null,
                ),
            )
        }
    }

    fun onUnsupportedDownloadBlocked(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
    ) {
        val fileName = resolveDownloadFileName(url, contentDisposition, mimeType)
        _uiState.update {
            it.copy(
                blockedCount = it.blockedCount + 1,
                activeToast = BrowserImportToast(
                    report = unsupportedDownloadReport(fileName, mimeType),
                    importedWorkId = null,
                ),
            )
        }
    }

    fun onSessionCleared() {
        _uiState.update {
            it.copy(
                canGoBack = false,
                canGoForward = false,
                sessionMessage = "Session cleared · Cookies, cache & history wiped",
            )
        }
    }

    fun dismissSessionMessage() {
        _uiState.update { it.copy(sessionMessage = null) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(activeToast = null) }
    }

    fun interceptAndImportDownload(
        context: Context,
        downloadUrl: String,
        contentDisposition: String? = null,
        mimeType: String? = null,
        userAgent: String? = null,
    ) {
        if (BrowserSecurityGuard.isBlockedNavigationUrl(downloadUrl)) {
            onBlockedNavigation(downloadUrl)
            return
        }

        val appContext = context.applicationContext
        val guessedName = resolveDownloadFileName(downloadUrl, contentDisposition, mimeType)
        _uiState.update {
            it.copy(
                activeToast = BrowserImportToast(
                    report = checkingDownloadReport(guessedName),
                    importedWorkId = null,
                ),
            )
        }

        viewModelScope.launch {
            val result = downloadAndImportReadingFile(
                context = appContext,
                url = downloadUrl,
                fileName = guessedName,
                userAgent = userAgent,
            )
            _uiState.update { it.copy(activeToast = result) }
        }
    }

    private suspend fun downloadAndImportReadingFile(
        context: Context,
        url: String,
        fileName: String,
        userAgent: String?,
    ): BrowserImportToast = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val downloadDir = File(context.cacheDir, "browser_downloads").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "download.epub" }
        val tempFile = File(downloadDir, "${System.currentTimeMillis()}_$safeName")

        try {
            val httpErrorToast = fetchFileToTemp(url, fileName, userAgent, tempFile, startMs)
            if (httpErrorToast != null) return@withContext httpErrorToast

            val report = importer.importUri(
                context = context,
                uri = Uri.fromFile(tempFile),
                repository = repository,
            )
            BrowserImportToast(report = report, importedWorkId = report.workId)
        } catch (e: Exception) {
            buildAbortedToast(fileName, e.message, startMs)
        } finally {
            tempFile.delete()
        }
    }

    private fun fetchFileToTemp(
        url: String,
        fileName: String,
        userAgent: String?,
        tempFile: File,
        startMs: Long,
    ): BrowserImportToast? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: "Capsa/1.0 (FOSS Android Reading Hub)")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return buildHttpErrorToast(fileName, response.code, startMs)
            }
            val body = response.body ?: error("Empty response body")
            body.byteStream().use { input ->
                streamWithSizeLimit(input, tempFile, MAX_BROWSER_DOWNLOAD_BYTES)
            }
        }
        return null
    }

    companion object {
        private val defaultBrowserHttpClient: OkHttpClient by lazy {
            browserHttpClient { url -> runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull() }
        }

        fun factory(
            initialQuery: String,
            mediaType: MediaType,
            series: String?,
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SmartBrowserViewModel(initialQuery, mediaType, series, repository) as T
        }
    }
}
