package app.capsa.feature.reader.book.components

import android.content.Context
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.WebView

/**
 * Custom [WebView] subclass for paginated EPUB reading that keeps Chromium's native text
 * selection highlight, teardrop drag handles, and magnifier active while suppressing the
 * default Android floating Copy/Share toolbar so Capsa's reader selection menu renders cleanly.
 */
internal class CapsaReaderWebView(context: Context) : WebView(context) {

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        if (callback == null) return null
        return super.startActionMode(SuppressSystemMenuCallback2(callback), type)
    }

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? {
        if (callback == null) return null
        return super.startActionMode(SuppressSystemMenuCallback(callback))
    }

    private class SuppressSystemMenuCallback(
        private val delegate: ActionMode.Callback,
    ) : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            delegate.onCreateActionMode(mode, menu)
            menu.clear()
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.clear()
            return false
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

        override fun onDestroyActionMode(mode: ActionMode) {
            delegate.onDestroyActionMode(mode)
        }
    }

    private class SuppressSystemMenuCallback2(
        private val delegate: ActionMode.Callback,
    ) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            delegate.onCreateActionMode(mode, menu)
            menu.clear()
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.clear()
            return false
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false

        override fun onDestroyActionMode(mode: ActionMode) {
            delegate.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect?) {
            if (delegate is ActionMode.Callback2) {
                delegate.onGetContentRect(mode, view, outRect)
            } else {
                outRect?.set(0, 0, 0, 0)
            }
        }
    }
}
