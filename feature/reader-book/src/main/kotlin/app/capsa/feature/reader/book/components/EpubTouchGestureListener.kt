package app.capsa.feature.reader.book.components

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/**
 * Handles horizontal 1:1 page drag, Left/Right tap zones, Center HUD toggle, and two-finger
 * pinch-to-zoom + pan on the paginated EPUB WebView while yielding cleanly to Chromium during
 * native long-press text selection.
 */
internal class EpubTouchGestureListener(
    context: Context,
    private val touchSlop: Float,
    private val isHudVisible: () -> Boolean,
    private val hasActiveSelection: () -> Boolean,
    private val isDocumentLoading: () -> Boolean,
    private val onQueuedPageTurn: (Int) -> Unit,
    private val onToggleHud: () -> Unit,
    private val onZoomChanged: (Float) -> Unit,
    private val longPressTimeoutMs: Long = ViewConfiguration.getLongPressTimeout().toLong(),
) : View.OnTouchListener {

    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var draggingHorizontally = false
    private var draggingVertically = false
    private var gestureDelegatedToSelection = false
    private var webViewGestureCancelled = false
    private var velocityTracker: VelocityTracker? = null

    private var activeWebView: WebView? = null
    private var zoomScale = 1f
    private var panXCss = 0f
    private var panYCss = 0f
    private var lastPanTouchX = 0f
    private var lastPanTouchY = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var pinchingInGesture = false
    private var panningWhileZoomed = false
    private var lastZoomTapUpMs = 0L

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                lastFocusX = detector.focusX
                lastFocusY = detector.focusY
                pinchingInGesture = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val webView = activeWebView ?: return false
                applyPinchScale(webView, detector)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                val webView = activeWebView ?: return
                if (zoomScale < SNAP_RESET_ZOOM_THRESHOLD) {
                    resetZoom(webView, animated = true)
                }
            }
        },
    )

    private val doubleTapSlop = ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()
    private var lastUnzoomedTapUpMs = 0L
    private var lastUnzoomedTapX = 0f
    private var lastUnzoomedTapY = 0f
    private var expectingDoubleTapZoomIn = false
    private var pendingSingleTap: Runnable? = null

    fun resetZoom(webView: WebView?, animated: Boolean = true) {
        cancelPendingSingleTap(webView)
        val wasZoomed = zoomScale > 1.005f || panXCss != 0f || panYCss != 0f
        zoomScale = 1f
        panXCss = 0f
        panYCss = 0f
        pinchingInGesture = false
        panningWhileZoomed = false
        expectingDoubleTapZoomIn = false
        lastUnzoomedTapUpMs = 0L
        if (wasZoomed) {
            webView?.evaluateJavascript("window.__capsa && window.__capsa.setZoom(1, 0, 0, $animated);", null)
            onZoomChanged(1f)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val webView = view as? WebView ?: return false
        activeWebView = webView
        val density = webView.resources.displayMetrics.density.coerceAtLeast(1f)

        scaleDetector.onTouchEvent(event)

        if (event.pointerCount >= 2 || scaleDetector.isInProgress) {
            cancelPendingPageDragAndLongPress(webView, event)
            pinchingInGesture = true
            return true
        }

        if (zoomScale > ZOOM_ACTIVE_THRESHOLD || pinchingInGesture) {
            return handleZoomedTouch(webView, event, density)
        }

        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> handleDown(webView, event)
            MotionEvent.ACTION_MOVE -> handleMove(webView, event, density)
            MotionEvent.ACTION_UP -> handleUp(webView, event, density)
            MotionEvent.ACTION_CANCEL -> handleCancel(webView)
            else -> false
        }
    }

    private fun applyPinchScale(webView: WebView, detector: ScaleGestureDetector) {
        val density = webView.resources.displayMetrics.density.coerceAtLeast(1f)
        val vwCss = (webView.width.coerceAtLeast(1) / density)
        val vhCss = (webView.height.coerceAtLeast(1) / density)
        val prevScale = zoomScale
        val nextScale = (prevScale * detector.scaleFactor).coerceIn(1f, MAX_ZOOM_SCALE)
        val ratio = if (prevScale > 0.01f) nextScale / prevScale else 1f

        val fxCss = (detector.focusX / density) - vwCss / 2f
        val fyCss = (detector.focusY / density) - vhCss / 2f
        val focusDeltaX = (detector.focusX - lastFocusX) / density
        val focusDeltaY = (detector.focusY - lastFocusY) / density
        lastFocusX = detector.focusX
        lastFocusY = detector.focusY

        val rawPanX = fxCss - (fxCss - panXCss) * ratio + focusDeltaX
        val rawPanY = fyCss - (fyCss - panYCss) * ratio + focusDeltaY

        zoomScale = nextScale
        clampAndApplyZoom(webView, rawPanX, rawPanY, vwCss, vhCss)
        onZoomChanged(zoomScale)
    }

    private fun handleZoomedTouch(
        webView: WebView,
        event: MotionEvent,
        density: Float,
    ): Boolean {
        val vwCss = (webView.width.coerceAtLeast(1) / density)
        val vhCss = (webView.height.coerceAtLeast(1) / density)
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastPanTouchX = event.x
                lastPanTouchY = event.y
                panningWhileZoomed = false
                webViewGestureCancelled = false
                cancelWebViewGesture(webView, event)
                true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinchingInGesture) return true
                val moveDx = event.x - lastPanTouchX
                val moveDy = event.y - lastPanTouchY
                lastPanTouchX = event.x
                lastPanTouchY = event.y
                if (!panningWhileZoomed &&
                    (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop)
                ) {
                    panningWhileZoomed = true
                }
                if (panningWhileZoomed && zoomScale > ZOOM_ACTIVE_THRESHOLD) {
                    clampAndApplyZoom(
                        webView = webView,
                        candidatePanX = panXCss + moveDx / density,
                        candidatePanY = panYCss + moveDy / density,
                        vwCss = vwCss,
                        vhCss = vhCss,
                    )
                }
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasPinch = pinchingInGesture
                val wasPan = panningWhileZoomed
                pinchingInGesture = false
                panningWhileZoomed = false
                if (zoomScale < SNAP_RESET_ZOOM_THRESHOLD) {
                    resetZoom(webView, animated = true)
                } else if (!wasPinch && !wasPan && event.actionMasked == MotionEvent.ACTION_UP) {
                    val now = event.eventTime
                    if (now - lastZoomTapUpMs <= DOUBLE_TAP_RESET_WINDOW_MS) {
                        lastZoomTapUpMs = 0L
                        resetZoom(webView, animated = true)
                    } else {
                        lastZoomTapUpMs = now
                    }
                }
                true
            }
            else -> true
        }
    }

    private fun clampAndApplyZoom(
        webView: WebView,
        candidatePanX: Float,
        candidatePanY: Float,
        vwCss: Float,
        vhCss: Float,
        animated: Boolean = false,
    ) {
        val maxPanX = ((vwCss * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
        val maxPanY = ((vhCss * (zoomScale - 1f)) / 2f).coerceAtLeast(0f)
        panXCss = candidatePanX.coerceIn(-maxPanX, maxPanX)
        panYCss = candidatePanY.coerceIn(-maxPanY, maxPanY)
        webView.evaluateJavascript(
            "window.__capsa && window.__capsa.setZoom($zoomScale, $panXCss, $panYCss, $animated);",
            null,
        )
    }

    private fun zoomInAtPoint(webView: WebView, tapX: Float, tapY: Float, density: Float) {
        val vwCss = (webView.width.coerceAtLeast(1) / density)
        val vhCss = (webView.height.coerceAtLeast(1) / density)
        val fxCss = (tapX / density) - vwCss / 2f
        val fyCss = (tapY / density) - vhCss / 2f
        zoomScale = DOUBLE_TAP_ZOOM_SCALE
        lastZoomTapUpMs = 0L
        lastUnzoomedTapUpMs = 0L
        clampAndApplyZoom(
            webView = webView,
            candidatePanX = fxCss * (1f - zoomScale),
            candidatePanY = fyCss * (1f - zoomScale),
            vwCss = vwCss,
            vhCss = vhCss,
            animated = true,
        )
        onZoomChanged(zoomScale)
    }

    private fun cancelPendingSingleTap(webView: WebView?) {
        pendingSingleTap?.let { webView?.removeCallbacks(it) }
        pendingSingleTap = null
    }

    private fun cancelPendingPageDragAndLongPress(webView: WebView, event: MotionEvent) {
        cancelPendingSingleTap(webView)
        expectingDoubleTapZoomIn = false
        cancelWebViewGesture(webView, event)
        releaseVelocityTracker()
        gestureDelegatedToSelection = false
        draggingVertically = false
        if (draggingHorizontally) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.endDrag(0, 0);", null)
            draggingHorizontally = false
        }
    }

    private fun handleDown(webView: WebView, event: MotionEvent): Boolean {
        downX = event.x
        downY = event.y
        downTimeMs = event.eventTime
        draggingHorizontally = false
        draggingVertically = false
        webViewGestureCancelled = false
        gestureDelegatedToSelection = hasActiveSelection()

        val loading = isDocumentLoading()
        val isFastSecondTap = !loading &&
            !isHudVisible() &&
            !gestureDelegatedToSelection &&
            pendingSingleTap != null &&
            (event.eventTime - lastUnzoomedTapUpMs) <= DOUBLE_TAP_ZOOM_WINDOW_MS &&
            abs(event.x - lastUnzoomedTapX) <= doubleTapSlop &&
            abs(event.y - lastUnzoomedTapY) <= doubleTapSlop

        if (isFastSecondTap) {
            cancelPendingSingleTap(webView)
            expectingDoubleTapZoomIn = true
            releaseVelocityTracker()
            // Consume second tap so Chromium never triggers double-tap word selection.
            return true
        }

        // If a previous tap was still waiting and the user tapped elsewhere, fire it immediately.
        pendingSingleTap?.let { pending ->
            cancelPendingSingleTap(webView)
            pending.run()
        }
        expectingDoubleTapZoomIn = false

        if (!loading && !gestureDelegatedToSelection) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.touchStart();", null)
        }

        velocityTracker?.recycle()
        velocityTracker = if (gestureDelegatedToSelection) {
            null
        } else {
            VelocityTracker.obtain().apply { addMovement(event) }
        }
        return false
    }

    private fun handleMove(webView: WebView, event: MotionEvent, density: Float): Boolean {
        if (expectingDoubleTapZoomIn) {
            if (!isWithinTapSlop(event.x - downX, event.y - downY)) {
                expectingDoubleTapZoomIn = false
            }
            return true
        }
        if (gestureDelegatedToSelection || hasActiveSelection()) {
            gestureDelegatedToSelection = true
            return false
        }
        velocityTracker?.addMovement(event)
        val dx = event.x - downX
        val dy = event.y - downY
        if (!draggingHorizontally && !draggingVertically) {
            when {
                isHorizontalDragStart(dx, dy) -> {
                    draggingHorizontally = true
                    // Cancel Chromium's pending long-press so swipes never vibrate or select text.
                    cancelWebViewGesture(webView, event)
                }
                isVerticalDragStart(dx, dy) -> {
                    draggingVertically = true
                    cancelWebViewGesture(webView, event)
                }
            }
        }
        if (draggingHorizontally) {
            if (!isDocumentLoading()) {
                val dxCss = dx / density
                webView.evaluateJavascript("window.__capsa && window.__capsa.drag($dxCss);", null)
            }
            return true
        }
        // Swallow vertical drag so page never scrolls vertically or triggers long-press.
        if (draggingVertically || abs(dy) > touchSlop) {
            cancelWebViewGesture(webView, event)
            return true
        }
        return false
    }

    private fun handleUp(webView: WebView, event: MotionEvent, density: Float): Boolean {
        if (expectingDoubleTapZoomIn) {
            expectingDoubleTapZoomIn = false
            releaseVelocityTracker()
            if (isWithinTapSlop(event.x - downX, event.y - downY)) {
                zoomInAtPoint(webView, event.x, event.y, density)
            }
            return true
        }
        val hadSelection = gestureDelegatedToSelection || hasActiveSelection()
        gestureDelegatedToSelection = false
        if (hadSelection) {
            releaseVelocityTracker()
            return false
        }
        velocityTracker?.addMovement(event)
        velocityTracker?.computeCurrentVelocity(1000)
        val vxCss = (velocityTracker?.xVelocity ?: 0f) / density
        val vyCss = (velocityTracker?.yVelocity ?: 0f) / density
        releaseVelocityTracker()

        val dx = event.x - downX
        val dy = event.y - downY
        val pressDurationMs = event.eventTime - downTimeMs
        val isFastFlick = !draggingHorizontally && !draggingVertically && isFastHorizontalFlick(dx, dy, vxCss)
        val isVerticalSwipe = !draggingHorizontally && (draggingVertically || isFastVerticalFlick(dx, dy, vyCss))
        return when {
            draggingHorizontally || isFastFlick -> finishHorizontalDrag(webView, dx / density, vxCss)
            isVerticalSwipe -> finishVerticalDrag(webView, event, dx, dy, vyCss, density)
            // Native long presses (>= system long-press timeout) belong to Chromium text selection.
            pressDurationMs >= longPressTimeoutMs -> false
            isWithinTapSlop(dx, dy) -> {
                // Cancel Chromium's pending tap/long-press so single taps never select text or buzz.
                cancelWebViewGesture(webView, event)
                notifyTouchEndedWithoutDrag(webView)
                scheduleOrHandleTap(webView, event.x, event.y, event.eventTime, density)
            }
            else -> {
                cancelWebViewGesture(webView, event)
                notifyTouchEndedWithoutDrag(webView)
                true
            }
        }
    }

    private fun scheduleOrHandleTap(
        webView: WebView,
        tapX: Float,
        tapY: Float,
        eventTimeMs: Long,
        density: Float,
    ): Boolean {
        if (webView.hitTestResult.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) return false
        if (isHudVisible()) {
            return handleTap(webView, tapX, tapY, density)
        }
        lastUnzoomedTapUpMs = eventTimeMs
        lastUnzoomedTapX = tapX
        lastUnzoomedTapY = tapY
        cancelPendingSingleTap(webView)
        val task = Runnable {
            pendingSingleTap = null
            handleTap(webView, tapX, tapY, density)
        }
        pendingSingleTap = task
        webView.postDelayed(task, DOUBLE_TAP_ZOOM_WINDOW_MS)
        return true
    }

    private fun finishHorizontalDrag(webView: WebView, dxCss: Float, vxCss: Float): Boolean {
        draggingHorizontally = false
        draggingVertically = false
        if (isDocumentLoading()) {
            val widthCss = webView.width / webView.resources.displayMetrics.density.coerceAtLeast(1f)
            val threshold = widthCss * QUEUED_SWIPE_DISTANCE_RATIO
            if (dxCss < -threshold || vxCss < -QUEUED_SWIPE_VELOCITY_CSS) {
                onQueuedPageTurn(1)
            } else if (dxCss > threshold || vxCss > QUEUED_SWIPE_VELOCITY_CSS) {
                onQueuedPageTurn(-1)
            }
            return true
        }
        webView.evaluateJavascript(
            "window.__capsa && window.__capsa.endDrag($dxCss, $vxCss);",
            null,
        )
        return true
    }

    private fun finishVerticalDrag(
        webView: WebView,
        event: MotionEvent,
        dx: Float,
        dy: Float,
        vyCss: Float,
        density: Float,
    ): Boolean {
        draggingVertically = false
        cancelWebViewGesture(webView, event)
        notifyTouchEndedWithoutDrag(webView)
        val dyCss = dy / density
        val mostlyVertical = abs(dy) > abs(dx) * VERTICAL_COMMIT_BIAS
        val passedThreshold = abs(dyCss) >= VERTICAL_SWIPE_DISTANCE_CSS ||
            abs(vyCss) >= VERTICAL_SWIPE_VELOCITY_CSS
        if (mostlyVertical && passedThreshold) {
            val shouldToggleHud = if (isHudVisible()) dy > 0f else dy < 0f
            if (shouldToggleHud) {
                onToggleHud()
            }
        }
        return true
    }

    private fun notifyTouchEndedWithoutDrag(webView: WebView) {
        if (!isDocumentLoading()) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.touchEndWithoutDrag();", null)
        }
    }

    private fun handleTap(webView: WebView, tapX: Float, tapY: Float, density: Float): Boolean {
        if (webView.hitTestResult.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) return false
        val xCss = tapX / density
        val yCss = tapY / density
        webView.evaluateJavascript(
            "window.__capsa && window.__capsa.inspectNoteAtPoint($xCss, $yCss);",
        ) { result ->
            if (result != "true") {
                performNormalTapAction(webView, tapX)
            }
        }
        return true
    }

    private fun performNormalTapAction(webView: WebView, tapX: Float) {
        val width = webView.width.coerceAtLeast(1).toFloat()
        val xFraction = tapX / width
        when {
            xFraction < LEFT_TAP_ZONE -> {
                if (isDocumentLoading()) {
                    onQueuedPageTurn(-1)
                } else {
                    webView.evaluateJavascript("window.__capsa && window.__capsa.prevPage();", null)
                }
            }
            xFraction > RIGHT_TAP_ZONE -> {
                if (isDocumentLoading()) {
                    onQueuedPageTurn(1)
                } else {
                    webView.evaluateJavascript("window.__capsa && window.__capsa.nextPage();", null)
                }
            }
            else -> onToggleHud()
        }
    }

    private fun handleCancel(webView: WebView): Boolean {
        cancelPendingSingleTap(webView)
        expectingDoubleTapZoomIn = false
        releaseVelocityTracker()
        gestureDelegatedToSelection = false
        webViewGestureCancelled = false
        draggingVertically = false
        if (draggingHorizontally) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.endDrag(0, 0);", null)
            draggingHorizontally = false
        } else {
            notifyTouchEndedWithoutDrag(webView)
        }
        return false
    }

    private fun cancelWebViewGesture(webView: WebView, sourceEvent: MotionEvent) {
        if (webViewGestureCancelled) return
        webViewGestureCancelled = true
        webView.cancelLongPress()
        val cancelEvent = MotionEvent.obtain(sourceEvent).apply {
            action = MotionEvent.ACTION_CANCEL
        }
        try {
            webView.onTouchEvent(cancelEvent)
        } finally {
            cancelEvent.recycle()
        }
    }

    private fun isHorizontalDragStart(dx: Float, dy: Float): Boolean =
        abs(dx) > touchSlop && abs(dx) > abs(dy) * HORIZONTAL_BIAS

    private fun isVerticalDragStart(dx: Float, dy: Float): Boolean =
        abs(dy) > touchSlop && abs(dy) > abs(dx) * VERTICAL_BIAS

    private fun isFastHorizontalFlick(dx: Float, dy: Float, vxCss: Float): Boolean =
        abs(dx) > touchSlop && (abs(dx) >= abs(dy) * FAST_FLICK_BIAS || abs(vxCss) >= FAST_FLICK_VELOCITY_CSS)

    private fun isFastVerticalFlick(dx: Float, dy: Float, vyCss: Float): Boolean =
        abs(dy) > touchSlop &&
            abs(dy) > abs(dx) * VERTICAL_COMMIT_BIAS &&
            abs(vyCss) >= VERTICAL_SWIPE_VELOCITY_CSS

    private fun isWithinTapSlop(dx: Float, dy: Float): Boolean =
        abs(dx) <= touchSlop && abs(dy) <= touchSlop

    private fun releaseVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    companion object {
        private const val HORIZONTAL_BIAS = 0.85f
        private const val VERTICAL_BIAS = 1.15f
        private const val VERTICAL_COMMIT_BIAS = 1.15f
        private const val VERTICAL_SWIPE_DISTANCE_CSS = 32f
        private const val VERTICAL_SWIPE_VELOCITY_CSS = 360f
        private const val FAST_FLICK_BIAS = 0.55f
        private const val FAST_FLICK_VELOCITY_CSS = 420f
        private const val QUEUED_SWIPE_DISTANCE_RATIO = 0.10f
        private const val QUEUED_SWIPE_VELOCITY_CSS = 360f
        private const val LEFT_TAP_ZONE = 0.28f
        private const val RIGHT_TAP_ZONE = 0.72f
        private const val MAX_ZOOM_SCALE = 4.5f
        private const val DOUBLE_TAP_ZOOM_SCALE = 2.4f
        private const val ZOOM_ACTIVE_THRESHOLD = 1.02f
        private const val SNAP_RESET_ZOOM_THRESHOLD = 1.06f
        private const val DOUBLE_TAP_ZOOM_WINDOW_MS = 220L
        private const val DOUBLE_TAP_RESET_WINDOW_MS = 300L
    }
}
