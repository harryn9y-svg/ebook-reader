package com.ann.ebookreader.widget

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import com.ann.ebookreader.R

/** The menu of a long press on the icon of the app. */
object Shortcuts {

    /** False when Android did not take them, which it may do for an app in the background that asks too often. */
    fun show(context: Context, shortcuts: List<Shortcut>, covers: Map<String, Bitmap>): Boolean {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return true
        return manager.setDynamicShortcuts(
            shortcuts.mapIndexed { rank, shortcut ->
                val name = nameOf(context, shortcut)
                ShortcutInfo.Builder(context, shortcut.door.name)
                    .setShortLabel(name)
                    .setLongLabel(name)
                    .setIcon(iconOf(context, shortcut, covers))
                    .setIntent(shortcut.door.intent(context, shortcut.book))
                    .setRank(rank)
                    .build()
            },
        )
    }

    private fun nameOf(context: Context, shortcut: Shortcut): String = when (shortcut.door) {
        Door.READ -> Shortcut.shorten(context.getString(R.string.shortcut_read, shortcut.title))
        Door.LISTEN -> context.getString(R.string.shortcut_listen)
        Door.SEARCH -> context.getString(R.string.search)
        Door.ADD -> context.getString(R.string.import_books)
        Door.LIBRARY, Door.HOME -> context.getString(R.string.library)
    }

    private fun iconOf(context: Context, shortcut: Shortcut, covers: Map<String, Bitmap>) = when (shortcut.door) {
        Door.READ -> covers[shortcut.book]?.let { Pictures.icon(context, it) } ?: Pictures.icon(context, R.drawable.ic_book)
        Door.LISTEN -> Pictures.icon(context, R.drawable.ic_listen)
        Door.SEARCH -> Pictures.icon(context, R.drawable.ic_search)
        Door.ADD -> Pictures.icon(context, R.drawable.ic_add)
        Door.LIBRARY, Door.HOME -> Pictures.icon(context, R.drawable.ic_book)
    }
}
