package app.capsa.feature.reader.book.components

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/**
 * Handles horizontal 1:1 page drag, Left/Right tap zones, Center HUD toggle,
 * and long-press word lookup directly on the paginated EPUB WebView.
 */
internal class EpubTouchGestureListener(
    private val touchSlop: Float,
    private val onToggleHud: () -> Unit,
) : View.OnTouchListener {

    private val longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()
    private var downX = 0f
    private var downY = 0f
    private var draggingHorizontally = false
    private var longPressTriggered = false
    private var velocityTracker: VelocityTracker? = null
    private var pendingLongPress: Runnable? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val webView = view as? WebView ?: return false
        val density = webView.resources.displayMetrics.density.coerceAtLeast(1f)
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> handleDown(webView, event, density)
            MotionEvent.ACTION_MOVE -> handleMove(webView, event, density)
            MotionEvent.ACTION_UP -> handleUp(webView, event, density)
            MotionEvent.ACTION_CANCEL -> handleCancel(webView)
            else -> false
        }
    }

    private fun handleDown(webView: WebView, event: MotionEvent, density: Float): Boolean {
        downX = event.x
        downY = event.y
        draggingHorizontally = false
        longPressTriggered = false
        velocityTracker?.recycle()
        velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
        scheduleLongPress(webView, event.x / density, event.y / density)
        return false
    }

    private fun handleMove(webView: WebView, event: MotionEvent, density: Float): Boolean {
        velocityTracker?.addMovement(event)
        val dx = event.x - downX
        val dy = event.y - downY
        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
            cancelPendingLongPress(webView)
        }
        if (longPressTriggered) return true
        if (!draggingHorizontally && isHorizontalDragStart(dx, dy)) {
            draggingHorizontally = true
        }
        if (draggingHorizontally) {
            val dxCss = dx / density
            webView.evaluateJavascript("window.__capsa && window.__capsa.drag($dxCss);", null)
            return true
        }
        // Swallow vertical drag so page never scrolls vertically.
        return abs(dy) > touchSlop
    }

    private fun handleUp(webView: WebView, event: MotionEvent, density: Float): Boolean {
        cancelPendingLongPress(webView)
        velocityTracker?.addMovement(event)
        velocityTracker?.computeCurrentVelocity(1000)
        val vxCss = (velocityTracker?.xVelocity ?: 0f) / density
        releaseVelocityTracker()

        if (longPressTriggered) {
            longPressTriggered = false
            return true
        }
        val dx = event.x - downX
        val dy = event.y - downY
        return when {
            draggingHorizontally -> finishHorizontalDrag(webView, dx / density, vxCss)
            isWithinTapSlop(dx, dy) -> handleTap(webView, event.x)
            else -> true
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
        cancelPendingLongPress(webView)
        releaseVelocityTracker()
        longPressTriggered = false
        if (draggingHorizontally) {
            webView.evaluateJavascript("window.__capsa && window.__capsa.endDrag(0, 0);", null)
            draggingHorizontally = false
        }
        return false
    }

    private fun scheduleLongPress(webView: WebView, xCss: Float, yCss: Float) {
        cancelPendingLongPress(webView)
        val runnable = Runnable {
            longPressTriggered = true
            webView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            webView.evaluateJavascript(
                "window.__capsa && window.__capsa.wordAtPoint($xCss, $yCss);",
                null,
            )
        }
        pendingLongPress = runnable
        webView.postDelayed(runnable, longPressTimeoutMs)
    }

    private fun cancelPendingLongPress(webView: WebView) {
        pendingLongPress?.let { webView.removeCallbacks(it) }
        pendingLongPress = null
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
