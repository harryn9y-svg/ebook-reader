package com.ann.ebookreader.pages

/**
 * The passwords that opened a PDF, by the id of its book, so that coming back to one does not ask again. They are
 * kept nowhere else and end with the app. Used on the main thread only.
 */
object PdfPasswords {
    private val known = HashMap<String, String>()

    operator fun get(book: String): String? = known[book]

    operator fun set(book: String, password: String) {
        known[book] = password
    }

    /** It opens the book no more: another version of the file lies there now. */
    fun forget(book: String) {
        known -= book
    }
}

/** The PDF has a password, and it was not given or is not the right one. Not for a file that may not be read. */
class PdfLockedException(cause: Throwable) : Exception(cause)
