package app.capsa.feature.discover.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import app.capsa.core.security.BrowserSecurityGuard
import app.capsa.feature.discover.SmartBrowserWebCallbacks
import app.capsa.feature.discover.isReadingMimeOrDisposition
import java.io.ByteArrayInputStream
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SmartBrowserWebView(
    startUrl: String,
    savedPages: Bundle?,
    mainHandler: Handler,
    callbacks: SmartBrowserWebCallbacks,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        // Until its first page is laid out, a WebView paints over the toolbar around it.
        modifier = modifier.clipToBounds(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                configureHardenedWebSettings(settings)
                webChromeClient = createBrowserChromeClient(callbacks)
                webViewClient = createHardenedWebViewClient(mainHandler, callbacks)
                setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                    handleWebViewDownload(
                        url = url,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimeType = mimetype,
                        callbacks = callbacks,
                    )
                }
                callbacks.onWebViewCreated(this)
                if (savedPages == null || restoreState(savedPages) == null) loadUrl(startUrl)
            }
        },
    )
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureHardenedWebSettings(settings: WebSettings) {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        setSupportMultipleWindows(false)
        javaScriptCanOpenWindowsAutomatically = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        safeBrowsingEnabled = true
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
    }
}

private fun createBrowserChromeClient(
    callbacks: SmartBrowserWebCallbacks,
): WebChromeClient = object : WebChromeClient() {
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        callbacks.onProgressChanged(newProgress)
    }
}

private fun createHardenedWebViewClient(
    mainHandler: Handler,
    callbacks: SmartBrowserWebCallbacks,
): WebViewClient = object : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?,
    ): WebResourceResponse? {
        val reqUrl = request?.url?.toString() ?: return null
        if (BrowserSecurityGuard.isAdOrTrackerUrl(reqUrl)) {
            mainHandler.post { callbacks.onTrackerOrSchemeBlocked() }
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0)),
            )
        }
        return null
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?,
    ): Boolean {
        val targetUrl = request?.url?.toString() ?: return false
        if (BrowserSecurityGuard.isBlockedNavigationUrl(targetUrl)) {
            mainHandler.post { callbacks.onBlockedNavigation(targetUrl) }
            return true
        }

        val scheme = request.url?.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            mainHandler.post { callbacks.onTrackerOrSchemeBlocked() }
            return true
        }

        if (BrowserSecurityGuard.isInterceptableReadingDownload(targetUrl)) {
            val userAgent = view?.settings?.userAgentString
            mainHandler.post {
                callbacks.onInterceptDownload(targetUrl, null, null, userAgent)
            }
            return true
        }
        return false
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        callbacks.onPageStarted(url, view?.canGoBack() == true, view?.canGoForward() == true)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        callbacks.onPageFinished(url, view?.canGoBack() == true, view?.canGoForward() == true)
    }
}

private fun handleWebViewDownload(
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?,
    callbacks: SmartBrowserWebCallbacks,
) {
    if (BrowserSecurityGuard.isBlockedNavigationUrl(url)) {
        callbacks.onBlockedNavigation(url)
        return
    }

    val isReadingDownload = BrowserSecurityGuard.isInterceptableReadingDownload(url) ||
        isReadingMimeOrDisposition(contentDisposition, mimeType)
    if (isReadingDownload) {
        callbacks.onInterceptDownload(url, contentDisposition, mimeType, userAgent)
    } else {
        callbacks.onUnsupportedDownload(url, contentDisposition, mimeType)
    }
}
