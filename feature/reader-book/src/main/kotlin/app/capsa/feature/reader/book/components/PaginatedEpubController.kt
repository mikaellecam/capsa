package app.capsa.feature.reader.book.components

import android.webkit.WebView
import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.buildLiveStyleUpdateJs

internal class PaginatedEpubController {
    private var webView: WebView? = null
    private var gestureListener: EpubTouchGestureListener? = null
    private var latestPreferences: BookReaderPreferences? = null
    private var latestInstalledFont: InstalledFont? = null
    private var latestFontFaceCss: String = ""

    fun attach(view: WebView, touchListener: EpubTouchGestureListener? = null) {
        webView = view
        if (touchListener != null) {
            gestureListener = touchListener
        }
    }

    fun detach(view: WebView) {
        if (webView === view) {
            webView = null
            gestureListener = null
        }
    }

    fun resetZoom(animated: Boolean = true) {
        gestureListener?.resetZoom(webView, animated)
    }

    fun nextPage() {
        webView?.evaluateJavascript("window.__capsa && window.__capsa.nextPage();", null)
    }

    fun prevPage() {
        webView?.evaluateJavascript("window.__capsa && window.__capsa.prevPage();", null)
    }

    fun goToPage(index: Int, animated: Boolean = true) {
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.goToPage($index, $animated);",
            null,
        )
    }

    fun applyStyle(
        preferences: BookReaderPreferences,
        installedFont: InstalledFont? = null,
        fontFaceCss: String = "",
    ) {
        latestPreferences = preferences
        latestInstalledFont = installedFont
        latestFontFaceCss = fontFaceCss
        val js = buildLiveStyleUpdateJs(preferences, installedFont, fontFaceCss)
        webView?.evaluateJavascript(js, null)
    }

    fun reapplyLatestStyleIfPresent(view: WebView) {
        val prefs = latestPreferences ?: return
        view.evaluateJavascript(
            buildLiveStyleUpdateJs(prefs, latestInstalledFont, latestFontFaceCss),
            null,
        )
    }

    fun clearSelection() {
        webView?.evaluateJavascript("window.__capsa && window.__capsa.clearSelection();", null)
    }

    fun highlightSelection(cssClass: String) {
        val safeClass = cssClass.replace("'", "")
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.highlightSelection('$safeClass');",
            null,
        )
    }

    fun removeHighlightSelection() {
        webView?.evaluateJavascript(
            "window.__capsa && window.__capsa.removeHighlightSelection();",
            null,
        )
    }
}
