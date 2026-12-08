package app.capsa.feature.discover

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.SecurityReport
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
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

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
    val startUrl: String = DEFAULT_START_URL,
    val currentUrl: String = DEFAULT_START_URL,
    val addressInput: String = DEFAULT_START_URL,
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
    initialUrl: String?,
    private val repository: CapsaRepository,
    private val httpClient: OkHttpClient = defaultBrowserHttpClient,
    private val importer: LocalFileImporter = LocalFileImporter(securityGate = PreImportSecurityGate()),
) : ViewModel() {

    private val resolvedStartUrl = normalizeBrowserUrl(
        initialUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_START_URL,
    )

    private val _uiState = MutableStateFlow(
        SmartBrowserUiState(
            startUrl = resolvedStartUrl,
            currentUrl = resolvedStartUrl,
            addressInput = resolvedStartUrl,
        ),
    )
    val uiState: StateFlow<SmartBrowserUiState> = _uiState.asStateFlow()

    fun onAddressInputChange(value: String) {
        _uiState.update { it.copy(addressInput = value) }
    }

    fun resolveNavigationTarget(rawInput: String): String? {
        val target = normalizeBrowserUrl(rawInput)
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
            val resolvedWorkId = resolveImportedWorkId(report.outputFilePath)
            BrowserImportToast(report = report, importedWorkId = resolvedWorkId)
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
        val cookieHeader = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val requestBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: "Capsa/1.0 (FOSS Android Reading Hub)")
        if (!cookieHeader.isNullOrBlank()) {
            requestBuilder.header("Cookie", cookieHeader)
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                return buildHttpErrorToast(fileName, response.code, startMs)
            }
            val body = response.body ?: error("Empty response body")
            body.byteStream().use { input ->
                streamWithSizeLimit(input, tempFile)
            }
        }
        return null
    }

    private fun streamWithSizeLimit(
        input: InputStream,
        destination: File,
    ) {
        var totalBytes = 0L
        FileOutputStream(destination).use { output ->
            val buffer = ByteArray(16_384)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                totalBytes += read
                if (totalBytes > MAX_BROWSER_DOWNLOAD_BYTES) {
                    error("File exceeds 250 MB safety download limit")
                }
                output.write(buffer, 0, read)
            }
            output.flush()
        }
    }

    private suspend fun resolveImportedWorkId(outputFilePath: String?): String? {
        val candidateWorkId = outputFilePath
            ?.let { path -> File(path).nameWithoutExtension }
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return repository.getWork(candidateWorkId)?.id
    }

    companion object {
        private val defaultBrowserHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun factory(
            initialUrl: String?,
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SmartBrowserViewModel(initialUrl, repository) as T
        }
    }
}
