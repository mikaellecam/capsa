package app.capsa.feature.discover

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
import app.capsa.feature.discover.components.SmartBrowserBottomBar
import app.capsa.feature.discover.components.SmartBrowserProgressDivider
import app.capsa.feature.discover.components.SmartBrowserTopChrome
import app.capsa.feature.discover.components.SmartBrowserWebView

@Composable
fun SmartBrowserScreen(
    initialQuery: String,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val viewModel: SmartBrowserViewModel = viewModel(
        factory = SmartBrowserViewModel.factory(initialQuery, repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler(enabled = uiState.canGoBack) {
        webViewRef?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                webChromeClient = null
                destroy()
            }
            webViewRef = null
        }
    }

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
