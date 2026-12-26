package app.capsa.feature.discover

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.model.MediaType
import app.capsa.feature.discover.components.ComicSiteBar
import app.capsa.feature.discover.components.SmartBrowserBottomBar
import app.capsa.feature.discover.components.SmartBrowserProgressDivider
import app.capsa.feature.discover.components.SmartBrowserTopChrome
import app.capsa.feature.discover.components.SmartBrowserWebView
import app.capsa.feature.discover.components.WebChapterBar
import kotlinx.coroutines.delay

private const val PAGE_SCAN_INTERVAL_MS = 1_500L

/** With [series], opens on the chapter that followed series stopped at, and reads it at once if [resume] is set. */
@Composable
fun SmartBrowserScreen(
    initialQuery: String,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
    onReadChapter: (workId: String, isStrip: Boolean) -> Unit,
    mediaType: MediaType = MediaType.BOOK,
    series: String? = null,
    resume: Boolean = false,
) {
    val viewModel: SmartBrowserViewModel = viewModel(
        factory = SmartBrowserViewModel.factory(initialQuery, mediaType, series, repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val chapterViewModel: WebChapterViewModel = viewModel(
        factory = WebChapterViewModel.factory(context, repository, series, resume),
    )
    val chapterState by chapterViewModel.uiState.collectAsStateWithLifecycle()
    val siteViewModel: ComicSiteViewModel = viewModel(
        factory = ComicSiteViewModel.factory(repository.preferencesStore),
    )
    val siteState by siteViewModel.uiState.collectAsStateWithLifecycle()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler(enabled = uiState.canGoBack) {
        webViewRef?.goBack()
    }
    BackHandler(enabled = chapterState.isLoading, onBack = chapterViewModel::cancel)

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                viewModel.savedPages = Bundle().also(::saveState)
                stopLoading()
                webChromeClient = null
                destroy()
            }
            webViewRef = null
        }
    }

    WebChapterEffects(
        webView = webViewRef,
        ready = chapterState.ready,
        onScan = { webView ->
            webView.evaluateJavascript(FIND_PAGES_SCRIPT) {
                val isPageLoaded = webView.progress == 100
                chapterViewModel.onPageScanned(parseFoundPages(it), isPageLoaded, webView.settings.userAgentString)
            }
            webView.evaluateJavascript(FIND_SEARCH_SCRIPT) { siteViewModel.onPageScanned(parseFoundSearch(it)) }
        },
        onReady = { workId, isStrip ->
            chapterState.found?.let { siteViewModel.onChapterOpened(it.url) }
            chapterViewModel.onOpened()
            onReadChapter(workId, isStrip)
        },
    )

    fun navigateToInput(rawInput: String) {
        focusManager.clearFocus()
        val allowedTarget = viewModel.resolveNavigationTarget(rawInput)
        if (allowedTarget != null) {
            webViewRef?.loadUrl(allowedTarget)
        }
    }

    fun clearSession() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        webViewRef?.apply {
            clearCache(true)
            clearHistory()
            clearFormData()
        }
        viewModel.onSessionCleared()
    }

    val webCallbacks = remember(viewModel, context) {
        SmartBrowserWebCallbacks(
            onWebViewCreated = { webViewRef = it },
            onProgressChanged = viewModel::onProgressChanged,
            onPageStarted = viewModel::onPageStarted,
            onPageFinished = viewModel::onPageFinished,
            onTrackerOrSchemeBlocked = viewModel::onTrackerOrSchemeBlocked,
            onBlockedNavigation = viewModel::onBlockedNavigation,
            onUnsupportedDownload = viewModel::onUnsupportedDownloadBlocked,
            onInterceptDownload = { url, disposition, mimeType, userAgent ->
                viewModel.interceptAndImportDownload(
                    context = context,
                    downloadUrl = url,
                    contentDisposition = disposition,
                    mimeType = mimeType,
                    userAgent = userAgent,
                )
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SmartBrowserTopChrome(
            addressInput = uiState.addressInput,
            isHttps = uiState.isHttps,
            isLoadingPage = uiState.isLoadingPage,
            blockedCount = uiState.blockedCount,
            sessionMessage = uiState.sessionMessage,
            onBack = onBack,
            onAddressChange = viewModel::onAddressInputChange,
            onNavigateGo = { navigateToInput(uiState.addressInput) },
            onReloadOrStop = {
                if (uiState.isLoadingPage) {
                    webViewRef?.stopLoading()
                } else {
                    webViewRef?.reload()
                }
            },
            onClearSession = ::clearSession,
            onDismissSessionMessage = viewModel::dismissSessionMessage,
        )

        SmartBrowserProgressDivider(
            isLoadingPage = uiState.isLoadingPage,
            pageProgress = uiState.pageProgress,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            uiState.startUrl?.let { startUrl ->
                SmartBrowserWebView(
                    startUrl = startUrl,
                    savedPages = viewModel.savedPages,
                    mainHandler = mainHandler,
                    callbacks = webCallbacks,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.activeToast != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                uiState.activeToast?.let { toast ->
                    SecurityGateBannerCard(
                        report = toast.report,
                        onDismiss = viewModel::dismissToast,
                        autoDismiss = true,
                        onOpenWork = toast.importedWorkId?.let { workId ->
                            {
                                viewModel.dismissToast()
                                onOpenWork(workId)
                            }
                        },
                    )
                }
            }
        }

        siteState?.let { state ->
            ComicSiteBar(
                state = state,
                onAccept = siteViewModel::accept,
                onDecline = siteViewModel::decline,
                onDismiss = siteViewModel::dismiss,
            )
        }

        WebChapterBar(
            state = chapterState,
            onRead = { isStrip -> chapterViewModel.read(isStrip, webViewRef?.settings?.userAgentString) },
            onCancel = chapterViewModel::cancel,
        )

        SmartBrowserBottomBar(
            sites = uiState.searchSites.all,
            canGoBack = uiState.canGoBack,
            canGoForward = uiState.canGoForward,
            onGoBack = { webViewRef?.goBack() },
            onGoForward = { webViewRef?.goForward() },
            onSelectSite = { site -> navigateToInput(viewModel.urlForSite(site)) },
        )
    }
}

/** Looks for comic pages while a site is open, since many only appear after the page has loaded. */
@Composable
private fun WebChapterEffects(
    webView: WebView?,
    ready: Pair<String, Boolean>?,
    onScan: (WebView) -> Unit,
    onReady: (workId: String, isStrip: Boolean) -> Unit,
) {
    LaunchedEffect(webView) {
        while (webView != null) {
            onScan(webView)
            delay(PAGE_SCAN_INTERVAL_MS)
        }
    }
    LaunchedEffect(ready) {
        if (ready != null) onReady(ready.first, ready.second)
    }
}
