package app.capsa.feature.reader.book.components

import android.webkit.WebView
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.buildLiveStyleUpdateJs

internal class PaginatedEpubController {
    private var webView: WebView? = null
    private var latestPreferences: BookReaderPreferences? = null

    fun attach(view: WebView) {
        webView = view
    }

    fun detach(view: WebView) {
        if (webView === view) webView = null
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

    fun applyStyle(preferences: BookReaderPreferences) {
        latestPreferences = preferences
        val js = buildLiveStyleUpdateJs(preferences)
        webView?.evaluateJavascript(js, null)
    }

    fun reapplyLatestStyleIfPresent(view: WebView) {
        val prefs = latestPreferences ?: return
        view.evaluateJavascript(buildLiveStyleUpdateJs(prefs), null)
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
}
