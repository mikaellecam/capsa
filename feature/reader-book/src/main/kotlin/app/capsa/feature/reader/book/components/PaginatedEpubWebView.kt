package app.capsa.feature.reader.book.components

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewConfiguration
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
import app.capsa.feature.reader.book.BookReaderPreloader
import app.capsa.feature.reader.book.ReaderTextSelection
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

@SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
@Composable
internal fun PaginatedEpubWebView(
    html: String,
    canvasColor: Color,
    controller: PaginatedEpubController,
    isHudVisible: Boolean,
    hasActiveSelection: Boolean,
    resourceProvider: (String) -> BookResource?,
    onToggleHud: () -> Unit,
    onPaginationChanged: (page: Int, totalPages: Int, positionInChapter: Double) -> Unit,
    onChangeChapter: (chapterDelta: Int, pageOffset: Int) -> Boolean,
    onLookupWord: (String) -> Unit,
    onSelectionChanged: (ReaderTextSelection?) -> Unit,
    onTapNote: (annotationId: String, topRatio: Float, bottomRatio: Float, centerXRatio: Float) -> Unit,
    onZoomChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resourceProviderRef = remember { AtomicReference(resourceProvider) }
    resourceProviderRef.set(resourceProvider)
    val latestIsHudVisible by rememberUpdatedState(isHudVisible)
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
            val touchListener = EpubTouchGestureListener(
                context = ctx,
                touchSlop = touchSlop,
                isHudVisible = { latestIsHudVisible },
                hasActiveSelection = { latestHasActiveSelection },
                isDocumentLoading = { controller.isLoadingDocument },
                onQueuedPageTurn = { delta -> controller.enqueuePageTurn(delta) },
                onToggleHud = { latestOnToggleHud() },
                onZoomChanged = { scale -> latestOnZoomChanged(scale) },
            )
            val callbacks = EpubWebViewCallbacks(
                resourceProvider = { path -> resourceProviderRef.get()(path) },
                onPaginationChanged = { page, total, position -> latestOnPaginationChanged(page, total, position) },
                onChangeChapter = { delta, offset ->
                    if (latestOnChangeChapter(delta, offset)) {
                        controller.markFreshDocumentLoading()
                    }
                },
                onLookupWord = { word -> latestOnLookupWord(word) },
                onSelectionChanged = { selection -> latestOnSelectionChanged(selection) },
                onTapNote = { id, top, bottom, cx -> latestOnTapNote(id, top, bottom, cx) },
            )
            val prewarmed = BookReaderPreloader.consumePrewarmedWebView(html)
            if (prewarmed != null) {
                adoptPrewarmedContainer(
                    handle = prewarmed,
                    activityContext = ctx,
                    canvasColorInt = canvasColorInt,
                    controller = controller,
                    touchListener = touchListener,
                    callbacks = callbacks,
                )
                lastLoadedHtml = prewarmed.loadedHtml
                prewarmed.container
            } else {
                createFreshContainer(
                    ctx = ctx,
                    canvasColorInt = canvasColorInt,
                    controller = controller,
                    touchListener = touchListener,
                    callbacks = callbacks,
                )
            }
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

private data class EpubWebViewCallbacks(
    val resourceProvider: (String) -> BookResource?,
    val onPaginationChanged: (Int, Int, Double) -> Unit,
    val onChangeChapter: (Int, Int) -> Unit,
    val onLookupWord: (String) -> Unit,
    val onSelectionChanged: (ReaderTextSelection?) -> Unit,
    val onTapNote: (String, Float, Float, Float) -> Unit,
)

@SuppressLint("ClickableViewAccessibility")
private fun adoptPrewarmedContainer(
    handle: PrewarmedWebViewHandle,
    activityContext: android.content.Context,
    canvasColorInt: Int,
    controller: PaginatedEpubController,
    touchListener: EpubTouchGestureListener,
    callbacks: EpubWebViewCallbacks,
) {
    handle.contextWrapper.baseContext = activityContext
    handle.resourceProviderRef.set(callbacks.resourceProvider)
    handle.controllerRef.set(controller)
    val container = handle.container
    val webView = container.webView
    handle.callbacks.apply {
        this.onPaginationChanged = callbacks.onPaginationChanged
        this.onChangeChapter = callbacks.onChangeChapter
        this.onQueuePageTurn = { delta -> controller.enqueuePageTurn(delta) }
        this.onSelectionChanged = callbacks.onSelectionChanged
        this.onTapNote = callbacks.onTapNote
        this.onLookupWord = callbacks.onLookupWord
        this.onFallbackReveal = { controller.flushQueuedPageTurns() }
        this.onPageReady = {
            if (controller.hasQueuedPageTurns) {
                container.releaseSnapshot()
            } else {
                container.revealLiveWebView()
            }
            controller.flushQueuedPageTurns()
        }
    }
    webView.setBackgroundColor(canvasColorInt)
    webView.setOnTouchListener(touchListener)
    controller.attach(webView, touchListener) { container.releaseSnapshot() }
    handle.callbacks.lastPagination?.let { (page, total, position) ->
        webView.post { callbacks.onPaginationChanged(page, total, position) }
    }
}

@SuppressLint("ClickableViewAccessibility", "SetJavaScriptEnabled")
private fun createFreshContainer(
    ctx: android.content.Context,
    canvasColorInt: Int,
    controller: PaginatedEpubController,
    touchListener: EpubTouchGestureListener,
    callbacks: EpubWebViewCallbacks,
): EpubWebViewContainer {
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
            onPaginationChanged = callbacks.onPaginationChanged,
            onChangeChapter = callbacks.onChangeChapter,
            onQueuePageTurn = { delta -> controller.enqueuePageTurn(delta) },
            onSelectionChanged = callbacks.onSelectionChanged,
            onTapNote = callbacks.onTapNote,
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
            controllerProvider = { controller },
            fontManager = fontManager,
            resourceProvider = callbacks.resourceProvider,
            onLookupWord = callbacks.onLookupWord,
        )
        setOnTouchListener(touchListener)
        controller.attach(this, touchListener) { container.releaseSnapshot() }
    }
    return container
}

private fun Color.toAndroidColorInt(): Int = AndroidColor.argb(
    (alpha * 255).roundToInt(),
    (red * 255).roundToInt(),
    (green * 255).roundToInt(),
    (blue * 255).roundToInt(),
)
