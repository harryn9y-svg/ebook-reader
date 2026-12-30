package com.ann.ebookreader.reader

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.WebView
import com.ann.ebookreader.R
import org.json.JSONTokener

/** Puts "Tô màu" and "Dịch" first in the menu that Android shows over selected text. */
@SuppressLint("ViewConstructor")
class SelectableWebView(
    context: Context,
    private val onTranslate: (selected: String) -> Unit,
    /** Gets what Reader.marking() found. */
    private val onHighlight: (marking: String) -> Unit,
) : WebView(context) {

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(if (type == ActionMode.TYPE_FLOATING) WithOwnItems(callback) else callback, type)

    private fun read(mode: ActionMode, script: String, use: (String) -> Unit) = evaluateJavascript(script) { result ->
        val answer = runCatching { JSONTokener(result).nextValue() }.getOrNull() as? String
        // Closing the menu drops the selection, so only after reading it.
        mode.finish()
        if (answer != null) use(answer)
    }

    private inner class WithOwnItems(private val base: ActionMode.Callback) : ActionMode.Callback2() {

        override fun onCreateActionMode(mode: ActionMode, menu: Menu) = base.onCreateActionMode(mode, menu).also { if (it) add(menu) }

        // The WebView may fill the menu again each time.
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            val changed = base.onPrepareActionMode(mode, menu)
            return add(menu) || changed
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            when (item.itemId) {
                TRANSLATE -> read(mode, "Reader.selection()", onTranslate)
                HIGHLIGHT -> read(mode, "JSON.stringify(Reader.marking())", onHighlight)
                else -> return base.onActionItemClicked(mode, item)
            }
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) = base.onDestroyActionMode(mode)

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (base is ActionMode.Callback2) base.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
        }

        private fun add(menu: Menu): Boolean {
            if (menu.findItem(TRANSLATE) != null) return false
            for (item in listOf(HIGHLIGHT, TRANSLATE)) menu.add(Menu.NONE, item, 0, item).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            return true
        }
    }

    private companion object {
        /** The names are also the numbers of the items: the WebView does not use them for its own. */
        val TRANSLATE = R.string.translate
        val HIGHLIGHT = R.string.highlight
    }
}
