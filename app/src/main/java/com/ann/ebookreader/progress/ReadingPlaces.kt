package com.ann.ebookreader.progress

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Where one book was left. [text] is a place made by reader.js, [page] and [offset] belong to PDFs and comics. */
data class ReadingPlace(
    val text: String? = null,
    /** From 0. */
    val page: Int = 0,
    /** Part of the page above the top edge of the screen. */
    val offset: Float = 0f,
    /** Between 0 and 1, null when not known yet. */
    val progress: Float? = null,
    /** Milliseconds since 1970, 0 when not known. */
    val readAt: Long = 0,
    /** Title of the chapter it is in. */
    val chapter: String? = null,
)

/** Remembers the place in every book, by the id of the book. */
class ReadingPlaces(context: Context) {

    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)

    operator fun get(book: String) = ReadingPlace(
        text = prefs.getString("place-$book", null),
        page = prefs.getInt("page-$book", 0),
        offset = prefs.getFloat("offset-$book", 0f),
        progress = if (prefs.contains("progress-$book")) prefs.getFloat("progress-$book", 0f) else null,
        readAt = prefs.getLong("read-$book", 0),
        chapter = prefs.getString("chapter-$book", null),
    )

    fun saveText(book: String, place: String, progress: Float, chapter: String?) = prefs.edit {
        putString("place-$book", place)
        putFloat("progress-$book", progress)
        putLong("read-$book", System.currentTimeMillis())
        putString("chapter-$book", chapter)
    }

    fun savePage(book: String, page: Int, offset: Float, progress: Float, chapter: String?) = prefs.edit {
        putInt("page-$book", page)
        putFloat("offset-$book", offset)
        putFloat("progress-$book", progress)
        putLong("read-$book", System.currentTimeMillis())
        putString("chapter-$book", chapter)
    }

    /** Still at its beginning, and not introduced yet. */
    fun isNew(book: String): Boolean = !prefs.getBoolean("started-$book", false) && prefs.getFloat("progress-$book", 0f) < 0.01f

    /** Its introduction was seen. */
    fun start(book: String) = prefs.edit { putBoolean("started-$book", true) }

    fun all(): Map<String, ReadingPlace> = prefs.all.keys
        .mapNotNull { key -> KEYS.firstOrNull(key::startsWith)?.let(key::removePrefix) }
        .distinct()
        .associateWith(::get)

    /** Takes over the places that are newer than what is known here. Returns how many. */
    fun merge(places: Map<String, ReadingPlace>): Int {
        val known = all()
        val newer = places.filter { (book, place) -> known[book].let { it == null || it.readAt < place.readAt } }
        prefs.edit { for ((book, place) in newer) put(book, place) }
        return newer.size
    }

    fun set(book: String, place: ReadingPlace) = prefs.edit { put(book, place) }

    /** The book opens at its beginning, as if it had never been read. */
    fun forget(book: String) = prefs.edit { for (key in ALL_KEYS) remove(key + book) }

    private fun SharedPreferences.Editor.put(book: String, place: ReadingPlace) {
        place.text?.let { putString("place-$book", it) }
        putInt("page-$book", place.page)
        putFloat("offset-$book", place.offset)
        place.progress?.let { putFloat("progress-$book", it) }
        putLong("read-$book", place.readAt)
        putString("chapter-$book", place.chapter)
    }

    private companion object {
        val KEYS = listOf("place-", "page-")
        val ALL_KEYS = KEYS + listOf("offset-", "progress-", "read-", "chapter-", "started-")
    }
}
