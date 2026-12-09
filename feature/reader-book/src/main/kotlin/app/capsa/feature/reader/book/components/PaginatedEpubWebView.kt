package app.capsa.feature.reader.book.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewConfiguration
import android.view.Window
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.model.BookResource
import app.capsa.feature.reader.book.ReaderTextSelection
import java.io.ByteArrayInputStream
import java.io.FileInputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

@SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
@Composable
internal fun PaginatedEpubWebView(
    html: String,
    canvasColor: Color,
    controller: PaginatedEpubController,
    hasActiveSelection: Boolean,
    resourceProvider: (String) -> BookResource?,
    onToggleHud: () -> Unit,
    onPaginationChanged: (Int, Int) -> Unit,
    onChangeChapter: (chapterDelta: Int, pageOffset: Int) -> Boolean,
    onLookupWord: (String) -> Unit,
    onSelectionChanged: (ReaderTextSelection?) -> Unit,
    onTapNote: (annotationId: String, topRatio: Float, bottomRatio: Float, centerXRatio: Float) -> Unit,
    onZoomChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resourceProviderRef = remember { AtomicReference(resourceProvider) }
    resourceProviderRef.set(resourceProvider)
    val latestHasActiveSelection by rememberUpdatedState(hasActiveSelection)
    val latestOnToggleHud by rememberUpdatedState(onToggleHud)
    val latestOnPaginationChanged by rememberUpdatedState(onPaginationChanged)
    val latestOnChangeChapter by rememberUpdatedState(onChangeChapter)
    val latestOnLookupWord by rememberUpdatedState(onLookupWord)
    val latestOnSelectionChanged by rememberUpdatedState(onSelectionChanged)
    val latestOnTapNote by rememberUpdatedState(onTapNote)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)

    val canvasColorInt = remember(canvasColor) { canvasColor.toAndroidColorInt() }
    var lastLoadedHtml by remember { mutableStateOf<String?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
            val container = EpubWebViewContainer(
                context = ctx,
                onFallbackReveal = { controller.flushQueuedPageTurns() },
            )
            val webView = container.webView
            webView.apply {
                setBackgroundColor(canvasColorInt)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                configureSandboxedSettings(settings)

                val bridge = CapsaWebViewBridge(
                    postToUi = { action -> post(action) },
                    onPaginationChanged = { page, total -> latestOnPaginationChanged(page, total) },
                    onChangeChapter = { delta, offset ->
                        if (latestOnChangeChapter(delta, offset)) {
                            controller.markFreshDocumentLoading()
                        }
                    },
                    onQueuePageTurn = { delta -> controller.enqueuePageTurn(delta) },
                    onSelectionChanged = { selection -> latestOnSelectionChanged(selection) },
                    onTapNote = { id, top, bottom, cx -> latestOnTapNote(id, top, bottom, cx) },
                    onPageReady = {
                        if (controller.hasQueuedPageTurns) {
                            container.releaseSnapshot()
                        } else {
                            container.revealLiveWebView()
                        }
                        controller.flushQueuedPageTurns()
                    },
                )
                addJavascriptInterface(bridge, BRIDGE_NAME)
                val fontManager = CapsaFontManager.getInstance(ctx)
                webChromeClient = createReaderWebChromeClient()
                webViewClient = createReaderWebViewClient(
                    controller = controller,
                    fontManager = fontManager,
                    resourceProvider = { path -> resourceProviderRef.get()(path) },
                    onLookupWord = { word -> latestOnLookupWord(word) },
                )
                val touchListener = EpubTouchGestureListener(
                    context = ctx,
                    touchSlop = touchSlop,
                    hasActiveSelection = { latestHasActiveSelection },
                    isDocumentLoading = { controller.isLoadingDocument },
                    onQueuedPageTurn = { delta -> controller.enqueuePageTurn(delta) },
                    onToggleHud = { latestOnToggleHud() },
                    onZoomChanged = { scale -> post { latestOnZoomChanged(scale) } },
                )
                setOnTouchListener(touchListener)
                controller.attach(this, touchListener) { container.releaseSnapshot() }
            }
            container
        },
        update = { container ->
            val webView = container.webView
            webView.setBackgroundColor(canvasColorInt)
            controller.attach(webView)
            if (lastLoadedHtml != html) {
                val isChapterSwap = lastLoadedHtml != null
                lastLoadedHtml = html
                controller.resetZoom(animated = false)
                controller.markFreshDocumentLoading()
                val loadDocument = {
                    webView.scrollTo(0, 0)
                    // Non-null synthetic origin avoids Chromium data: URI truncation at '#' characters.
                    webView.loadDataWithBaseURL(
                        READER_BASE_URL,
                        html,
                        "text/html",
                        "UTF-8",
                        READER_BASE_URL,
                    )
                }
                if (isChapterSwap) {
                    container.freezeCurrentFrameThen(loadDocument)
                } else {
                    loadDocument()
                }
            }
        },
        onRelease = { container ->
            val webView = container.webView
            container.releaseSnapshot()
            controller.detach(webView)
            webView.removeJavascriptInterface(BRIDGE_NAME)
            webView.stopLoading()
            webView.destroy()
        },
    )
}

/**
 * Wraps [CapsaReaderWebView] with a GPU-composited [PixelCopy] frozen-frame [ImageView] overlay
 * so chapter loads crossfade cleanly from the exact rendered outgoing frame to the laid-out
 * incoming chapter without software-draw scaling jumps or blank flashes.
 */
private class EpubWebViewContainer(
    context: Context,
    private val onFallbackReveal: () -> Unit,
) : FrameLayout(context) {
    val webView: CapsaReaderWebView = CapsaReaderWebView(context)
    private val snapshotOverlay: ImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        visibility = View.GONE
        isClickable = false
        isFocusable = false
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentSnapshot: Bitmap? = null
    private var loadGeneration: Long = 0L
    private val fallbackRevealRunnable = Runnable {
        revealLiveWebView()
        onFallbackReveal()
    }

    init {
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
        addView(
            snapshotOverlay,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    fun freezeCurrentFrameThen(onReadyToLoad: () -> Unit) {
        removeCallbacks(fallbackRevealRunnable)
        val generation = ++loadGeneration
        val window = findActivityWindow(context)
        val hasValidBounds = isAttachedToWindow && width > 0 && height > 0
        if (!hasValidBounds || window == null) {
            onReadyToLoad()
            return
        }
        val w = width
        val h = height
        val location = IntArray(2)
        getLocationInWindow(location)
        val srcRect = Rect(location[0], location[1], location[0] + w, location[1] + h)
        val snapshot = runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        if (snapshot == null) {
            onReadyToLoad()
            return
        }
        runCatching {
            PixelCopy.request(
                window,
                srcRect,
                snapshot,
                { result ->
                    if (generation != loadGeneration || !isAttachedToWindow) {
                        snapshot.recycle()
                        return@request
                    }
                    if (result == PixelCopy.SUCCESS) {
                        showCapturedSnapshot(snapshot)
                    } else {
                        snapshot.recycle()
                    }
                    onReadyToLoad()
                },
                mainHandler,
            )
        }.onFailure {
            snapshot.recycle()
            onReadyToLoad()
        }
    }

    private fun showCapturedSnapshot(snapshot: Bitmap) {
        val previous = currentSnapshot
        currentSnapshot = snapshot
        snapshotOverlay.animate().cancel()
        snapshotOverlay.setImageBitmap(snapshot)
        snapshotOverlay.alpha = 1f
        snapshotOverlay.visibility = View.VISIBLE
        previous?.recycle()
        postDelayed(fallbackRevealRunnable, CHAPTER_REVEAL_FALLBACK_MS)
    }

    fun revealLiveWebView() {
        removeCallbacks(fallbackRevealRunnable)
        if (snapshotOverlay.visibility != View.VISIBLE) return
        postOnAnimation {
            if (snapshotOverlay.visibility != View.VISIBLE) return@postOnAnimation
            snapshotOverlay.animate().cancel()
            snapshotOverlay.animate()
                .alpha(0f)
                .setDuration(CHAPTER_REVEAL_FADE_MS)
                .withEndAction { releaseSnapshot() }
                .start()
        }
    }

    fun releaseSnapshot() {
        loadGeneration++
        removeCallbacks(fallbackRevealRunnable)
        snapshotOverlay.animate().cancel()
        snapshotOverlay.visibility = View.GONE
        snapshotOverlay.setImageDrawable(null)
        currentSnapshot?.recycle()
        currentSnapshot = null
    }
}

private tailrec fun findActivityWindow(context: Context?): Window? = when (context) {
    is Activity -> context.window
    is ContextWrapper -> findActivityWindow(context.baseContext)
    else -> null
}

private const val BRIDGE_NAME = "CapsaBridge"
private const val READER_HOST = "capsa.local"
private const val READER_BASE_URL = "https://capsa.local/"
private const val EPUB_RESOURCE_PREFIX = "/epub-res/"
private const val FONT_RESOURCE_PREFIX = "/capsa-font/"
private const val LOG_TAG = "CapsaEpub"
private const val CHAPTER_REVEAL_FADE_MS = 90L
private const val CHAPTER_REVEAL_FALLBACK_MS = 450L

private fun createReaderWebChromeClient(): WebChromeClient = object : WebChromeClient() {
    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        val level = consoleMessage?.messageLevel()
        if (level == ConsoleMessage.MessageLevel.ERROR) {
            Log.e(LOG_TAG, "${consoleMessage.message()} (line ${consoleMessage.lineNumber()})")
        } else if (level == ConsoleMessage.MessageLevel.WARNING) {
            Log.w(LOG_TAG, "${consoleMessage.message()} (line ${consoleMessage.lineNumber()})")
        }
        return true
    }
}

private class CapsaWebViewBridge(
    private val postToUi: (() -> Unit) -> Unit,
    private val onPaginationChanged: (Int, Int) -> Unit,
    private val onChangeChapter: (Int, Int) -> Unit,
    private val onQueuePageTurn: (Int) -> Unit,
    private val onSelectionChanged: (ReaderTextSelection?) -> Unit,
    private val onTapNote: (String, Float, Float, Float) -> Unit,
    private val onPageReady: () -> Unit,
) {
    @JavascriptInterface
    fun onPageReady() {
        postToUi { onPageReady.invoke() }
    }

    @JavascriptInterface
    fun onPaginationChanged(pageIndex: Int, totalPages: Int) {
        postToUi { onPaginationChanged.invoke(pageIndex, totalPages) }
    }

    @JavascriptInterface
    fun onRequestNextChapter(pageOffset: Int) {
        postToUi { onChangeChapter(1, pageOffset.coerceAtLeast(0)) }
    }

    @JavascriptInterface
    fun onRequestPrevChapter(pagesFromEnd: Int) {
        postToUi { onChangeChapter(-1, pagesFromEnd.coerceAtLeast(0)) }
    }

    @JavascriptInterface
    fun onSkipChapters(chapterDelta: Int, pageOffset: Int) {
        if (chapterDelta != 0) {
            postToUi { onChangeChapter(chapterDelta, pageOffset.coerceAtLeast(0)) }
        }
    }

    @JavascriptInterface
    fun onQueuePageTurn(delta: Int) {
        if (delta != 0) {
            postToUi { onQueuePageTurn(delta) }
        }
    }

    @JavascriptInterface
    fun onSelectionChanged(
        text: String,
        topRatio: Float,
        bottomRatio: Float,
        centerXRatio: Float,
        highlightCssClass: String,
        highlightText: String,
        annotationId: String,
    ) {
        val cleaned = text.trim()
        val selection = if (cleaned.isEmpty()) {
            null
        } else {
            ReaderTextSelection(
                text = cleaned,
                topRatio = topRatio.coerceIn(0f, 1f),
                bottomRatio = bottomRatio.coerceIn(0f, 1f),
                centerXRatio = centerXRatio.coerceIn(0f, 1f),
                activeHighlightCssClass = highlightCssClass.trim().takeIf { it.isNotEmpty() },
                activeHighlightText = highlightText.trim().takeIf { it.isNotEmpty() },
                activeAnnotationId = annotationId.trim().takeIf { it.isNotEmpty() },
            )
        }
        postToUi { onSelectionChanged.invoke(selection) }
    }

    @JavascriptInterface
    fun onTapNote(
        annotationId: String,
        topRatio: Float,
        bottomRatio: Float,
        centerXRatio: Float,
    ) {
        val cleanId = annotationId.trim()
        if (cleanId.isEmpty()) return
        postToUi {
            onTapNote.invoke(
                cleanId,
                topRatio.coerceIn(0f, 1f),
                bottomRatio.coerceIn(0f, 1f),
                centerXRatio.coerceIn(0f, 1f),
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureSandboxedSettings(settings: WebSettings) {
    settings.apply {
        // JS is gated by a per-load cryptographic CSP nonce so zero book scripts can run.
        javaScriptEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        // Explicitly disabled to harden file-origin sandboxing on API 26-29 devices.
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = false
        // Network isolation is strictly enforced by shouldInterceptRequest (blocking all
        // non-data/about schemes) plus CSP `default-src 'none'; img-src data:;`. Keeping
        // blockNetworkLoads/blockNetworkImage false lets Chromium decode inline data: images.
        blockNetworkLoads = false
        blockNetworkImage = false
        domStorageEnabled = false
        cacheMode = WebSettings.LOAD_NO_CACHE
        textZoom = 100
        layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        setSupportZoom(false)
        builtInZoomControls = false
        displayZoomControls = false
        loadsImagesAutomatically = true
    }
}

private fun createReaderWebViewClient(
    controller: PaginatedEpubController,
    fontManager: CapsaFontManager,
    resourceProvider: (String) -> BookResource?,
    onLookupWord: (String) -> Unit,
): WebViewClient = object : WebViewClient() {
    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        if (view != null) {
            controller.reapplyLatestStyleIfPresent(view)
        }
    }

    override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?,
    ): Boolean {
        val uri = request?.url ?: return true
        if (uri.scheme.equals("capsa-dict", ignoreCase = true)) {
            val rawWord = uri.host?.takeIf { it.isNotBlank() }
                ?: uri.schemeSpecificPart?.trimStart('/')
                ?: ""
            val decoded = runCatching {
                URLDecoder.decode(rawWord, StandardCharsets.UTF_8.name())
            }.getOrDefault(rawWord)
            if (decoded.isNotBlank()) onLookupWord(decoded)
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?,
    ): WebResourceResponse? {
        val uri = request?.url ?: return emptyBlockedResponse()
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme == "data" || scheme == "about") return null
        if (scheme == "https" && uri.host.equals(READER_HOST, ignoreCase = true)) {
            val rawPath = uri.encodedPath.orEmpty()
            if (rawPath.startsWith(EPUB_RESOURCE_PREFIX)) {
                val archivePath = decodeResourcePath(rawPath.removePrefix(EPUB_RESOURCE_PREFIX))
                val resource = archivePath?.let(resourceProvider)
                if (resource != null) {
                    val encoding = if (resource.mimeType.startsWith("image/svg")) "utf-8" else null
                    return WebResourceResponse(
                        resource.mimeType,
                        encoding,
                        HTTP_OK,
                        "OK",
                        mapOf(
                            "Cache-Control" to "no-store",
                            "X-Content-Type-Options" to "nosniff",
                        ),
                        ByteArrayInputStream(resource.bytes),
                    )
                }
            } else if (rawPath.startsWith(FONT_RESOURCE_PREFIX)) {
                return serveLocalFontResponse(fontManager, rawPath.removePrefix(FONT_RESOURCE_PREFIX))
            }
        }
        return emptyBlockedResponse()
    }
}

private fun serveLocalFontResponse(
    fontManager: CapsaFontManager,
    encodedRelativePath: String,
): WebResourceResponse {
    val decoded = decodeResourcePath(encodedRelativePath) ?: return emptyBlockedResponse()
    val slashIdx = decoded.indexOf('/')
    if (slashIdx <= 0 || slashIdx >= decoded.lastIndex) return emptyBlockedResponse()
    val fontId = decoded.substring(0, slashIdx)
    val fileName = decoded.substring(slashIdx + 1)
    val fontFile = fontManager.resolveFontFile(fontId, fileName) ?: return emptyBlockedResponse()
    val mimeType = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "otf" -> "font/otf"
        "woff2" -> "font/woff2"
        else -> "font/ttf"
    }
    return WebResourceResponse(
        mimeType,
        null,
        HTTP_OK,
        "OK",
        mapOf(
            "Cache-Control" to "max-age=86400",
            "X-Content-Type-Options" to "nosniff",
        ),
        FileInputStream(fontFile),
    )
}

private const val HTTP_OK = 200

private fun decodeResourcePath(encodedPath: String): String? = runCatching {
    encodedPath.split('/').joinToString("/") { segment ->
        URLDecoder.decode(segment, StandardCharsets.UTF_8.name())
    }
}.getOrNull()?.takeIf { it.isNotBlank() }

private fun emptyBlockedResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

private fun Color.toAndroidColorInt(): Int = AndroidColor.argb(
    (alpha * 255).roundToInt(),
    (red * 255).roundToInt(),
    (green * 255).roundToInt(),
    (blue * 255).roundToInt(),
)
