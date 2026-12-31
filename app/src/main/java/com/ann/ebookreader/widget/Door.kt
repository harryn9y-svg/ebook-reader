package com.ann.ebookreader.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ann.ebookreader.MainActivity

/** The ways into the app from the home screen of the phone. */
enum class Door {
    /** On with a book, where it was left. */
    READ,

    /** The same, and it is read aloud. */
    LISTEN,
    HOME,
    LIBRARY,
    SEARCH,
    ADD;

    // The phone keeps these: a new name breaks what is on its home screen until the app runs again.
    private val action get() = "com.harryn9y.ebookreader.$name"

    /** The [book] is a part of the address, or Android would take the intents of two books for the same one. */
    fun intent(context: Context, book: String? = null): Intent = Intent(context, MainActivity::class.java)
        .setAction(action)
        .setData(book?.let { Uri.fromParts(SCHEME, it, null) })
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    companion object {
        private const val SCHEME = "book"

        fun of(intent: Intent): Door? = entries.find { it.action == intent.action }

        fun bookOf(intent: Intent): String? = intent.data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart
    }
}
