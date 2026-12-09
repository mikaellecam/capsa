package app.capsa.feature.reader.book.components

import android.webkit.WebView
import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.buildLiveStyleUpdateJs

internal class PaginatedEpubController {
    private var webView: WebView? = null
    private var gestureListener: EpubTouchGestureListener? = null
    private var onClearSnapshot: (() -> Unit)? = null
    private var latestPreferences: BookReaderPreferences? = null
    private var latestInstalledFont: InstalledFont? = null
    private var latestFontFaceCss: String = ""
    private var latestNightModeWarmth: Float = -1f
    private var latestHudOverview: Boolean = false
    private var styleChangedWhileLoading: Boolean = false
    private var isDocumentLoading: Boolean = false
    private var queuedPageDelta: Int = 0

    fun attach(
        view: WebView,
        touchListener: EpubTouchGestureListener? = null,
        clearSnapshot: (() -> Unit)? = null,
    ) {
        webView = view
        if (touchListener != null) {
            gestureListener = touchListener
        }
        if (clearSnapshot != null) {
            onClearSnapshot = clearSnapshot
        }
    }

    fun detach(view: WebView) {
        if (webView === view) {
            webView = null
            gestureListener = null
            onClearSnapshot = null
        }
    }

    fun resetZoom(animated: Boolean = true) {
        gestureListener?.resetZoom(webView, animated)
    }

    fun setHudOverview(active: Boolean, animated: Boolean = true) {
        val changed = latestHudOverview != active
        latestHudOverview = active
        if (changed) {
            onClearSnapshot?.invoke()
        }
        if (active) {
            gestureListener?.resetZoom(webView, animated = false)
        }
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.setHudOverview($active, $animated);",
            null,
        )
    }

    fun nextPage() {
        if (isDocumentLoading) {
            enqueuePageTurn(1)
            return
        }
        webView?.evaluateJavascript("window.__capsa && window.__capsa.nextPage();", null)
    }

    fun prevPage() {
        if (isDocumentLoading) {
            enqueuePageTurn(-1)
            return
        }
        webView?.evaluateJavascript("window.__capsa && window.__capsa.prevPage();", null)
    }

    fun goToPage(index: Int, animated: Boolean = true) {
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.goToPage($index, $animated);",
            null,
        )
    }

    fun markFreshDocumentLoading() {
        isDocumentLoading = true
        styleChangedWhileLoading = false
    }

    val isLoadingDocument: Boolean
        get() = isDocumentLoading

    val hasQueuedPageTurns: Boolean
        get() = queuedPageDelta != 0

    fun enqueuePageTurn(delta: Int) {
        if (delta == 0) return
        queuedPageDelta = (queuedPageDelta + delta).coerceIn(-MAX_QUEUED_TURNS, MAX_QUEUED_TURNS)
    }

    fun clearQueuedPageTurns() {
        queuedPageDelta = 0
    }

    fun flushQueuedPageTurns() {
        isDocumentLoading = false
        val delta = queuedPageDelta
        queuedPageDelta = 0
        if (delta != 0) {
            webView?.evaluateJavascript(
                "window.__capsa && window.__capsa.advanceBy($delta, true);",
                null,
            )
        }
    }

    fun applyStyle(
        preferences: BookReaderPreferences,
        installedFont: InstalledFont? = null,
        fontFaceCss: String = "",
        nightModeWarmth: Float = 0f,
    ) {
        val unchanged = latestPreferences == preferences &&
            latestInstalledFont?.id == installedFont?.id &&
            latestFontFaceCss == fontFaceCss &&
            latestNightModeWarmth == nightModeWarmth
        latestPreferences = preferences
        latestInstalledFont = installedFont
        latestFontFaceCss = fontFaceCss
        latestNightModeWarmth = nightModeWarmth
        if (unchanged) return
        if (isDocumentLoading) {
            styleChangedWhileLoading = true
        }
        val js = buildLiveStyleUpdateJs(preferences, installedFont, fontFaceCss, nightModeWarmth)
        webView?.evaluateJavascript(js, null)
    }

    fun reapplyLatestStyleIfPresent(view: WebView) {
        val prefs = latestPreferences
        if (prefs != null && (styleChangedWhileLoading || latestNightModeWarmth > 0f)) {
            styleChangedWhileLoading = false
            view.evaluateJavascript(
                buildLiveStyleUpdateJs(
                    preferences = prefs,
                    installedFont = latestInstalledFont,
                    customFontFaceCss = latestFontFaceCss,
                    nightModeWarmth = latestNightModeWarmth.coerceAtLeast(0f),
                ),
                null,
            )
        }
        if (latestHudOverview) {
            view.evaluateJavascript(
                "window.__capsa && window.__capsa.setHudOverview(true, false);",
                null,
            )
        }
    }

    fun clearSelection() {
        webView?.evaluateJavascript("window.__capsa && window.__capsa.clearSelection();", null)
    }

    fun highlightSelection(
        cssClass: String,
        annotationId: String? = null,
        hasNote: Boolean = false,
    ) {
        val safeClass = cssClass.replace("'", "")
        val safeId = annotationId.orEmpty().replace("'", "")
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.highlightSelection('$safeClass', '$safeId', $hasNote);",
            null,
        )
    }

    fun updateAnnotationStyle(
        annotationId: String,
        cssClass: String,
        hasNote: Boolean,
    ) {
        val safeId = annotationId.replace("'", "")
        val safeClass = cssClass.replace("'", "")
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.updateAnnotationStyle('$safeId', '$safeClass', $hasNote);",
            null,
        )
    }

    fun removeAnnotationById(annotationId: String) {
        val safeId = annotationId.replace("'", "")
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.removeAnnotationById('$safeId');",
            null,
        )
    }

    fun removeHighlightSelection() {
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.removeHighlightSelection();",
            null,
        )
    }

    companion object {
        private const val MAX_QUEUED_TURNS = 8
    }
}
