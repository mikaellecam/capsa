package app.capsa.feature.reader.book.components

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/**
 * Handles horizontal 1:1 page drag, Left/Right tap zones, and Center HUD toggle on the
 * paginated EPUB WebView while yielding completely to Chromium during native text selection
 * so the user can long-press any word and drag start/end handles across full sentences.
 */
internal class EpubTouchGestureListener(
    private val touchSlop: Float,
    private val hasActiveSelection: () -> Boolean,
    private val onToggleHud: () -> Unit,
    private val longPressTimeoutMs: Long = ViewConfiguration.getLongPressTimeout().toLong(),
) : View.OnTouchListener {

    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var draggingHorizontally = false
    private var gestureDelegatedToSelection = false
    private var webViewGestureCancelled = false
    private var velocityTracker: VelocityTracker? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val webView = view as? WebView ?: return false
        val density = webView.resources.displayMetrics.density.coerceAtLeast(1f)
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> handleDown(event)
            MotionEvent.ACTION_MOVE -> handleMove(webView, event, density)
            MotionEvent.ACTION_UP -> handleUp(webView, event, density)
            MotionEvent.ACTION_CANCEL -> handleCancel(webView)
            else -> false
        }
    }

    private fun handleDown(event: MotionEvent): Boolean {
        downX = event.x
        downY = event.y
        downTimeMs = event.eventTime
        draggingHorizontally = false
        webViewGestureCancelled = false
        gestureDelegatedToSelection = hasActiveSelection()
        velocityTracker?.recycle()
        velocityTracker = if (gestureDelegatedToSelection) {
            null
        } else {
            VelocityTracker.obtain().apply { addMovement(event) }
        }
        return false
    }

    private fun handleMove(webView: WebView, event: MotionEvent, density: Float): Boolean {
        if (gestureDelegatedToSelection || hasActiveSelection()) {
            gestureDelegatedToSelection = true
            return false
        }
        velocityTracker?.addMovement(event)
        val dx = event.x - downX
        val dy = event.y - downY
        if (!draggingHorizontally && isHorizontalDragStart(dx, dy)) {
            draggingHorizontally = true
            // Cancel Chromium's pending long-press so swipes never vibrate or select text.
            cancelWebViewGesture(webView, event)
        }
        if (draggingHorizontally) {
            val dxCss = dx / density
            webView.evaluateJavascript("window.__capsa && window.__capsa.drag($dxCss);", null)
            return true
        }
        // Swallow vertical drag so page never scrolls vertically or triggers long-press.
        if (abs(dy) > touchSlop) {
            cancelWebViewGesture(webView, event)
            return true
        }
        return false
    }

    private fun handleUp(webView: WebView, event: MotionEvent, density: Float): Boolean {
        val hadSelection = gestureDelegatedToSelection || hasActiveSelection()
        gestureDelegatedToSelection = false
        if (hadSelection) {
            releaseVelocityTracker()
            return false
        }
        velocityTracker?.addMovement(event)
        velocityTracker?.computeCurrentVelocity(1000)
        val vxCss = (velocityTracker?.xVelocity ?: 0f) / density
        releaseVelocityTracker()

        val dx = event.x - downX
        val dy = event.y - downY
        val pressDurationMs = event.eventTime - downTimeMs
        return when {
            draggingHorizontally -> finishHorizontalDrag(webView, dx / density, vxCss)
            // Native long presses (>= system long-press timeout) belong to Chromium text selection.
            pressDurationMs >= longPressTimeoutMs -> false
            isWithinTapSlop(dx, dy) -> {
                // Cancel Chromium's pending tap/long-press so single taps never select text or buzz.
                cancelWebViewGesture(webView, event)
                handleTap(webView, event.x)
            }
            else -> {
                cancelWebViewGesture(webView, event)
                true
            }
        }
    }

    private fun finishHorizontalDrag(webView: WebView, dxCss: Float, vxCss: Float): Boolean {
        webView.evaluateJavascript(
            "window.__capsa && window.__capsa.endDrag($dxCss, $vxCss);",
            null,
        )
        draggingHorizontally = false
        return true
    }

    private fun handleTap(webView: WebView, tapX: Float): Boolean {
        if (webView.hitTestResult.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) return false
        val width = webView.width.coerceAtLeast(1).toFloat()
        val xFraction = tapX / width
        when {
            xFraction < LEFT_TAP_ZONE -> {
                webView.evaluateJavascript("window.__capsa && window.__capsa.prevPage();", null)
            }
            xFraction > RIGHT_TAP_ZONE -> {
                webView.evaluateJavascript("window.__capsa && window.__capsa.nextPage();", null)
            }
            else -> onToggleHud()
        }
        return true
    }

    private fun handleCancel(webView: WebView): Boolean {
        releaseVelocityTracker()
        gestureDelegatedToSelection = false
        webViewGestureCancelled = false
        if (draggingHorizontally) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.endDrag(0, 0);", null)
            draggingHorizontally = false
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

    private fun isWithinTapSlop(dx: Float, dy: Float): Boolean =
        abs(dx) <= touchSlop && abs(dy) <= touchSlop

    private fun releaseVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    companion object {
        private const val HORIZONTAL_BIAS = 0.85f
        private const val LEFT_TAP_ZONE = 0.28f
        private const val RIGHT_TAP_ZONE = 0.72f
    }
}
