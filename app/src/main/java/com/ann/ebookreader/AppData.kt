package com.ann.ebookreader

import android.app.Application
import android.content.ComponentCallbacks2
import com.ann.ebookreader.backup.Backup
import com.ann.ebookreader.backup.Backups
import com.ann.ebookreader.book.BookStore
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.fonts.FontLibrary
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.library.BookName
import com.ann.ebookreader.library.BookNames
import com.ann.ebookreader.library.CollectionStore
import com.ann.ebookreader.library.ScannedFolders
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlaces
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.SettingsStore
import com.ann.ebookreader.storage.Saved
import com.ann.ebookreader.storage.TableFile
import com.ann.ebookreader.ui.home.PhoneAccess
import com.ann.ebookreader.widget.AtHome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

class EbookReaderApp : Application() {
    val data by lazy { AppData(this) }
    val access = PhoneAccess(this)
    val atHome by lazy { AtHome(this, data, data.scope) }

    override fun onCreate() {
        super.onCreate()
        Phone.chosen = access
    }

    @Suppress("DEPRECATION") // Older versions of Android still tell when memory runs out.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level < ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) return
        MemoryPressure.release()
        // Pictures are only gone when they are collected. An app that takes little is the last one Android closes.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) data.collectGarbage()
    }
}

/** What the reader made with the app. Lives as long as the process: a screen that closes never cuts a write short. */
class AppData(app: Application) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dir = app.filesDir

    val memory = DeviceMemory(app)

    fun collectGarbage() {
        scope.launch(Dispatchers.Default) { Runtime.getRuntime().gc() }
    }

    val books = BookStore(File(dir, "books"))
    val settings = SettingsStore(app)
    val places = ReadingPlaces(app)
    val bookmarks = saved<List<Bookmark>>("bookmarks.tsv", emptyList(), Bookmarks::rows, Bookmarks::of)
    val highlights = saved<List<Highlight>>("highlights.tsv", emptyList(), Highlights::rows, Highlights::of)
    val log = saved("reading.tsv", ReadingLog().withFirstGoal(today()), ReadingLog::rows) { ReadingLog.of(it).withFirstGoal(today()) }
    val names = saved<Map<String, BookName>>("names.tsv", emptyMap(), BookNames::rows, BookNames::of)

    val folders = ScannedFolders(app)

    /** Use it with [collectionLock], from a background thread. */
    val collections = CollectionStore(File(dir, "collections"))
    val collectionLock = Mutex()

    private val _restored = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** A backup was brought back, so what is on screen may be out of date. */
    val restored: SharedFlow<Unit> = _restored.asSharedFlow()

    private fun today() = LocalDate.now().toEpochDay()

    private fun <T> saved(name: String, empty: T, encode: (T) -> List<List<String>>, decode: (List<List<String>>) -> T) =
        Saved(empty, TableFile(File(dir, name), encode, decode), scope)

    val fonts = FontLibrary(app, scope)
    val backups = Backups(app, this, scope)

    init {
        // Left by earlier versions: the words of their dictionary, and the language packs of its translator, about 30 MB each.
        scope.launch(Dispatchers.IO) {
            for (name in listOf("dictionary.tsv", "dictionary.tsv.tmp", "cards.tsv", "cards.tsv.tmp")) File(dir, name).delete()
            app.noBackupFilesDir.listFiles { file -> file.name.startsWith("com.google.mlkit") }?.forEach(File::deleteRecursively)
            books.forgetUnfinished()
        }
    }

    suspend fun backup() = Backup(
        bookmarks = bookmarks.get(),
        places = places.all(),
        log = log.get(),
        names = names.get(),
        highlights = highlights.get(),
        settings = settings.settings.value.toMap(),
        collections = withContext(Dispatchers.IO) { collectionLock.withLock { collections.read() } },
        folders = folders.folders.value.map { it.path },
        bookSettings = settings.ofBooks(),
    )

    data class Restored(val bookmarks: Int, val highlights: Int, val books: Int)

    /** Adds what is in [backup] and not here yet. Nothing that is here is lost. */
    suspend fun restore(backup: Backup): Restored {
        val marks = bookmarks.get()
        val texts = highlights.get()
        bookmarks.change { Bookmarks.merge(it, backup.bookmarks) }
        highlights.change { Highlights.merge(it, backup.highlights) }
        log.change { it.merge(backup.log) }
        names.change { backup.names + it }
        // Settings that were already chosen here win.
        if (settings.settings.value == ReaderSettings()) settings.set(ReaderSettings.of(backup.settings))
        settings.addBooks(backup.bookSettings)
        folders.add(backup.folders.map(::File))
        withContext(Dispatchers.IO) { collectionLock.withLock { collections.merge(backup.collections) } }
        val added = Restored(
            bookmarks = Bookmarks.merge(marks, backup.bookmarks).size - marks.size,
            highlights = Highlights.merge(texts, backup.highlights).size - texts.size,
            books = places.merge(backup.places),
        )
        _restored.tryEmit(Unit)
        return added
    }
}
