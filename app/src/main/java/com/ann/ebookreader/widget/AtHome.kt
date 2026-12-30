package com.ann.ebookreader.widget

import android.app.AlarmManager
import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import com.ann.ebookreader.AppData
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.BookNames
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.reader.NowSpeaking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Keeps the widgets and the shortcuts on the home screen of the phone up to date. Nothing runs for them in the
 * background: they change when the reader leaves the app, when the voice stops, and when a new day begins.
 */
class AtHome(private val app: Application, private val data: AppData, private val scope: CoroutineScope) {

    private val lock = Mutex()
    private var onWidgets: ReadingNow? = null
    private var onIcon: List<Shortcut>? = null

    init {
        // With the screen off the book goes on without the app being left again.
        scope.launch {
            NowSpeaking.speech.map { it?.playing == true }.distinctUntilChanged().drop(1).collect { if (!it) update() }
        }
    }

    /** [anew] is for widgets that were just added or got another size: they are drawn even if nothing was read. */
    fun update(anew: Boolean = false): Job = scope.launch(Dispatchers.IO) {
        lock.withLock {
            try {
                show(anew)
            } catch (e: Exception) {
                // What a launcher makes of it must never stop the reading.
                Log.w("AtHome", e)
            }
        }
    }

    private suspend fun show(anew: Boolean) {
        val books = BookNames.apply(data.books.list(), data.names.get())
        val now = ReadingNow.of(books, books.associate { it.id to data.places[it.id] }, data.log.get(), LocalDate.now())
        val shortcuts = Shortcut.of(now)
        val hasWidgets = BookWidget.isUsed(app)
        if (hasWidgets && now.streak > 0) wakeAtMidnight()
        val newWidgets = hasWidgets && (anew || now != onWidgets)
        val newShortcuts = shortcuts != onIcon
        if (!newWidgets && !newShortcuts) return

        val shown = if (newWidgets) now.books else now.books.take(1)
        val covers = coversOf(shown.mapNotNull { book -> books.find { it.id == book.id } })
        if (newWidgets) {
            BookWidget.show(app, now, covers)
            onWidgets = now
        }
        if (newShortcuts && Shortcuts.show(app, shortcuts, covers)) onIcon = shortcuts
    }

    private suspend fun coversOf(books: List<StoredBook>): Map<String, Bitmap> {
        val covers = Covers()
        try {
            return books.associate { it.id to Pictures.cover(app, it, covers.load(it)) }
        } finally {
            covers.release()
            covers.close()
        }
    }

    /** A day without reading ends the days in a row. The phone is not woken: it is enough when it is used next. */
    private fun wakeAtMidnight() {
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        app.getSystemService(AlarmManager::class.java)
            .setWindow(AlarmManager.RTC, midnight, MIDNIGHT_WINDOW, BookWidget.newDay(app))
    }

    private companion object {
        const val MIDNIGHT_WINDOW = 15 * 60_000L
    }
}
