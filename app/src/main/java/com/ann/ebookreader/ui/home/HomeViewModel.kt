package com.ann.ebookreader.ui.home

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ann.ebookreader.EbookReaderApp
import com.ann.ebookreader.book.BookAbout
import com.ann.ebookreader.book.BookError
import com.ann.ebookreader.book.BookException
import com.ann.ebookreader.book.LibraryScanner
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.book.TextBookParser
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.library.BookCollection
import com.ann.ebookreader.library.BookNames
import com.ann.ebookreader.library.CollectionStore
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.Progress
import com.ann.ebookreader.library.Shelf
import com.ann.ebookreader.library.ShelfGroup
import com.ann.ebookreader.library.ShelfOrder
import com.ann.ebookreader.library.ShelfTab
import com.ann.ebookreader.library.ShelfView
import com.ann.ebookreader.progress.BookList
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlace
import com.ann.ebookreader.reader.BookLanguage
import com.ann.ebookreader.ui.common.UNDO_TIME
import com.ann.ebookreader.widget.Door
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ImportFailure(val name: String, val error: BookError)

enum class ListMove { OFF_READING, OFF_FINISHED, TO_FINISHED }

/** A book that just left a list, while that can still be undone. [before] is how the lists were, [place] what was forgotten. */
data class MovedBook(val book: StoredBook, val move: ListMove, val before: ReadingLog, val place: ReadingPlace?)

/** A folder that is no longer scanned, while it can still be brought back. */
data class DroppedFolder(val folder: File, val books: Int, val foldersBefore: List<File>)

data class HomeUiState(
    val books: List<StoredBook> = emptyList(),
    val loaded: Boolean = false,
    val importing: Int = 0,
    val failures: List<ImportFailure> = emptyList(),
    /** Books found so far by a running scan. */
    val scanning: Int? = null,
    /** Name of the folder being scanned. */
    val scanningFolder: String = "",
    val scanned: LibraryScanner.Result? = null,
    /** Collections made of folders by the last scan. */
    val newCollections: Int = 0,
    /** Every scan makes collections of the folders. */
    val byFolder: Boolean = true,
    /** Scans take text and Word files too. */
    val withDocuments: Boolean = false,
    val query: String = "",
    val opening: Boolean = false,
    val opened: StoredBook? = null,
    /** Where the opened book begins, null for where it was left. */
    val openedAt: Highlight? = null,
    /** What to show about the opened book before it is read for the first time. */
    val intro: BookAbout? = null,
    /** The opened book is to be read aloud right away. */
    val listen: Boolean = false,
    val collections: List<BookCollection> = emptyList(),
    val progress: Map<String, Progress> = emptyMap(),
    val tab: ShelfTab = ShelfTab.TEXT,
    val view: ShelfView = ShelfView(),
    val folders: List<File> = emptyList(),
    val access: AccessState = AccessState(),
    val dropped: DroppedFolder? = null,
    val moved: MovedBook? = null,
    /** The way from home to the screen being shown, which is the last one. */
    val places: List<HomePlace> = listOf(HomePlace.Home),
) {
    /** The last file a scan looks at may come in after the scan was stopped. */
    fun found(books: Int) = if (scanning == null) this else copy(scanning = books)

    fun collection(name: String, comics: Boolean): BookCollection? = collections.firstOrNull { it.name == name && it.comics == comics }
}

/** What the app may read of the phone. */
data class AccessState(
    /** Null until the reader has chosen. */
    val mode: AccessMode? = null,
    /** Android's switch for all files is on. */
    val isAllAllowed: Boolean = false,
    /** Folders to scan that the app may not read any more. */
    val closed: Set<File> = emptySet(),
    /** The last folder chosen was not one of the phone's own. */
    val isRefused: Boolean = false,
) {
    /** Folders can be chosen in the app itself. */
    val seesAll get() = mode == AccessMode.ALL && isAllAllowed
}

/** The screens around the books. */
sealed interface HomePlace {
    data object Home : HomePlace

    /** [searching] is for a search that began at home, and ends there. */
    data class Library(val searching: Boolean = false) : HomePlace
    data object Settings : HomePlace
    data object Taps : HomePlace
    data object Reading : HomePlace
    data object Finished : HomePlace
    data object Highlights : HomePlace
    data object Backup : HomePlace

    /** [choosing] starts with the choice of a folder. */
    data class AddBooks(val choosing: Boolean = false) : HomePlace

    /** The choice between single folders and the whole phone. */
    data object Access : HomePlace
    data class Collection(val name: String, val comics: Boolean) : HomePlace

    /** The text books of one author. */
    data class Author(val name: String) : HomePlace

    /** Changes the collection called [name], or makes a new one, with [book] chosen from the start. */
    data class EditCollection(val name: String?, val comics: Boolean, val book: String? = null) : HomePlace
}

class HomeViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {

    val data = (application as EbookReaderApp).data
    val settings get() = data.settings
    private val access = (application as EbookReaderApp).access
    private val store get() = data.books
    private val scanner = LibraryScanner(store)

    /** The books with the names their files have. */
    @Volatile
    private var stored: List<StoredBook> = emptyList()
    val covers = Covers()
    private val collections get() = data.collections
    private val prefs = application.getSharedPreferences("library", Context.MODE_PRIVATE)
    private var scanJob: Job? = null
    private var undoTimeJob: Job? = null
    private var moveUndoJob: Job? = null
    private var openJob: Job? = null

    /** The book that was open when Android closed the app, until it is open again or the reader wants something else. */
    private var reopening: String? = saved[OPENED]

    /** One change of the library at a time. */
    private val libraryLock = Mutex()
    private val collectionLock get() = data.collectionLock
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        _uiState.update {
            it.copy(
                tab = saved("tab", ShelfTab.entries, ShelfTab.TEXT),
                view = ShelfView(
                    // The order by author became a way to group the books.
                    group = saved("group", ShelfGroup.entries, if (prefs.getString("order", null) == "AUTHOR") ShelfGroup.AUTHOR else ShelfGroup.COLLECTION),
                    order = saved("order", ShelfOrder.entries, ShelfOrder.RECENT),
                    asList = prefs.getBoolean("asList", false),
                ),
                byFolder = prefs.getBoolean("byFolder", true),
                withDocuments = prefs.getBoolean("withDocuments", false),
                folders = data.folders.folders.value,
            )
        }
        // Given here, or brought by a backup.
        viewModelScope.launch { data.names.value.collect { showBooks(stored) } }
        viewModelScope.launch {
            data.restored.collect {
                _uiState.update { it.copy(folders = data.folders.folders.value) }
                refreshAccess()
                reload()
            }
        }
        // Left over when the app was closed before the time to undo was over.
        viewModelScope.launch { forgetDropped() }
        // Android closed the app in the background: come back to the open book.
        if (reopening != null) {
            viewModelScope.launch {
                reload()
                _uiState.value.books.firstOrNull { it.id == reopening }?.let { launchOpen(it.title) { it } }
            }
        }
    }

    private fun <T : Enum<T>> saved(key: String, all: List<T>, default: T): T =
        prefs.getString(key, null).let { name -> all.firstOrNull { it.name == name } } ?: default

    fun showTab(tab: ShelfTab) {
        prefs.edit { putString("tab", tab.name) }
        _uiState.update { it.copy(tab = tab) }
    }

    /** New books may all be on the other shelf. */
    private fun showTabWithBooks() = _uiState.value.let { showTab(Shelf.tabWithBooks(it.books, it.tab)) }

    /** Everything but the state is remembered: books must not seem to be gone the next day. */
    fun setView(view: ShelfView) {
        prefs.edit {
            putString("group", view.group.name)
            putString("order", view.order.name)
            putBoolean("asList", view.asList)
        }
        _uiState.update { it.copy(view = view) }
    }

    /** Counts from the next scan on. */
    fun setByFolder(byFolder: Boolean) {
        prefs.edit { putBoolean("byFolder", byFolder) }
        _uiState.update { it.copy(byFolder = byFolder) }
    }

    /** Counts from the next scan on. */
    fun setWithDocuments(withDocuments: Boolean) {
        prefs.edit { putBoolean("withDocuments", withDocuments) }
        _uiState.update { it.copy(withDocuments = withDocuments) }
    }

    fun goTo(place: HomePlace) = _uiState.update {
        // What the last scan found is no news any more.
        it.copy(places = it.places + place, scanned = if (place is HomePlace.AddBooks) null else it.scanned)
    }

    fun goBack() = _uiState.update { it.copy(places = it.places.dropLast(1).ifEmpty { listOf(HomePlace.Home) }) }

    /** Back from there leads home. */
    fun showLibrary(tab: ShelfTab = _uiState.value.tab) {
        showTab(tab)
        _uiState.update { it.copy(places = listOf(HomePlace.Home, HomePlace.Library()), query = "", view = it.view.copy(state = null)) }
    }

    /** Ends on the shelf that holds the collection. */
    fun saveCollection(old: String?, new: BookCollection) {
        showLibrary(if (new.comics) ShelfTab.COMICS else ShelfTab.TEXT)
        changeCollections { put(old, new) }
    }

    fun removeCollection(collection: BookCollection) = changeCollections { remove(collection) }

    fun takeOut(book: StoredBook) = changeCollections { takeOut(book.id) }

    private fun changeCollections(change: CollectionStore.() -> List<BookCollection>) {
        viewModelScope.launch {
            val now = withContext(Dispatchers.IO) { collectionLock.withLock { collections.change() } }
            _uiState.update { it.copy(collections = now) }
        }
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        showLibrary()
        _uiState.update { it.copy(importing = it.importing + uris.size, failures = emptyList(), scanned = null) }
        viewModelScope.launch {
            for (uri in uris) {
                val failure = withContext(Dispatchers.IO) {
                    val name = runCatching { displayName(uri) }.getOrDefault("?")
                    try {
                        add(uri)
                        null
                    } catch (e: BookException) {
                        ImportFailure(name, e.error)
                    } catch (_: Exception) {
                        ImportFailure(name, BookError.CORRUPT)
                    } catch (_: OutOfMemoryError) {
                        ImportFailure(name, BookError.UNSUPPORTED)
                    }
                }
                reload()
                _uiState.update { it.copy(importing = it.importing - 1, failures = it.failures + listOfNotNull(failure)) }
            }
            showTabWithBooks()
        }
    }

    /** Read where it lies on the phone. Copied only when it is not there, as in a cloud, or may not be read. */
    private suspend fun add(uri: Uri): StoredBook = libraryLock.withLock {
        val file = access.fileOf(uri)
        if (file != null) {
            store.addAt(file)
        } else {
            store.add(displayName(uri)) { getApplication<Application>().contentResolver.openInputStream(uri) }
        }
    }

    private fun displayName(uri: Uri): String =
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment.orEmpty()

    private fun saveFolders(folders: List<File>) {
        data.folders.set(folders)
        _uiState.update { it.copy(folders = folders) }
    }

    /** Scans [folder] now and with every later scan. Books that were removed from the app by hand come back with it. */
    fun addFolder(folder: File) {
        val folders = _uiState.value.folders
        // A folder brings those inside it along, unless the app may not read it any more.
        val isIncluded = folders.any { it == folder || folder.startsWith(it) && !Phone.isClosed(it) }
        if (!isIncluded) saveFolders(folders.filterNot { it.startsWith(folder) } + folder)
        if (_uiState.value.dropped != null) {
            endUndoTime()
            viewModelScope.launch { forgetDropped() }
        }
        refreshAccess()
        scan(listOf(folder), withRemoved = true)
    }

    /** The books found there leave the library. The files stay on the phone. */
    fun dropFolder(folder: File) {
        val before = _uiState.value.folders
        val after = before - folder
        endUndoTime()
        _uiState.update { it.copy(scanned = null) }
        // A scan of this folder ends by itself, see scan.
        saveFolders(after)
        viewModelScope.launch {
            val books = withContext(Dispatchers.IO) {
                libraryLock.withLock { scanner.drop(folder, kept = _uiState.value.folders) }
            }
            reload()
            // The folders were changed again while this waited for a scan.
            if (_uiState.value.folders != after) return@launch
            undoTimeJob = launch {
                _uiState.update { it.copy(dropped = DroppedFolder(folder, books, before)) }
                delay(UNDO_TIME)
                _uiState.update { it.copy(dropped = null) }
                forgetDropped()
            }
        }
    }

    fun undoDrop() {
        val dropped = _uiState.value.dropped ?: return
        endUndoTime()
        saveFolders(dropped.foldersBefore)
        refreshAccess()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { libraryLock.withLock { store.putBack() } }
            reload()
        }
    }

    private fun endUndoTime() {
        undoTimeJob?.cancel()
        _uiState.update { it.copy(dropped = null) }
    }

    private suspend fun forgetDropped() = withContext(Dispatchers.IO) {
        libraryLock.withLock {
            store.forgetSetAside()
            access.keepOnly(_uiState.value.folders, store.list().mapNotNullTo(HashSet()) { it.file })
        }
    }

    /** Also after coming back from Android's settings. */
    fun refreshAccess() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                access.refresh()
                val now = AccessState(access.mode, PhoneFiles.isAllowed(getApplication()), _uiState.value.folders.filterTo(HashSet(), Phone::isClosed))
                _uiState.update { it.copy(access = now) }
            }
        }
    }

    /** [tree] was chosen in Android's own picker. */
    fun addChosenFolder(tree: Uri) {
        val folder = access.take(tree)
        if (folder == null) {
            _uiState.update { it.copy(access = it.access.copy(isRefused = true)) }
            return
        }
        access.mode = AccessMode.FOLDERS
        showAddBooks(HomePlace.AddBooks())
        addFolder(folder)
    }

    /** Android's switch for all files is on. */
    fun useAllFiles() {
        access.mode = AccessMode.ALL
        _uiState.update { it.copy(access = AccessState(AccessMode.ALL, isAllAllowed = true)) }
        showAddBooks(HomePlace.AddBooks(choosing = _uiState.value.folders.isEmpty()))
    }

    fun forgetRefusal() = _uiState.update { it.copy(access = it.access.copy(isRefused = false)) }

    fun startOfChoice(folder: File?): Uri? = access.startOf(folder)

    private fun showAddBooks(place: HomePlace.AddBooks) = _uiState.update { state ->
        val before = state.places.takeWhile { it !is HomePlace.AddBooks && it != HomePlace.Access }
        state.copy(places = before + place, scanned = null)
    }

    fun scanAgain() = scan(_uiState.value.folders)

    private fun scan(folders: List<File>, withRemoved: Boolean = false) {
        if (scanJob?.isActive == true || folders.isEmpty()) return
        _uiState.update { it.copy(scanning = 0, scanningFolder = folders.first().name, scanned = null) }
        scanJob = viewModelScope.launch {
            var shownAt = 0L
            var listedAt = SystemClock.elapsedRealtime()
            var total = LibraryScanner.Result(0, 0, 0)
            withContext(Dispatchers.IO) {
                libraryLock.withLock {
                    for (folder in folders) {
                        _uiState.update { it.copy(scanningFolder = folder.name) }
                        val before = total
                        // Dropped from the list while it was waiting or being scanned.
                        val isWanted = { _uiState.value.folders.any(folder::startsWith) }
                        if (!isWanted()) continue
                        runCatching {
                            scanner.scan(folder, _uiState.value.withDocuments, withRemoved, isActive = { isActive && isWanted() }) { found ->
                                val now = SystemClock.elapsedRealtime()
                                if (now - shownAt > 200) {
                                    shownAt = now
                                    _uiState.update { it.found(before.added + found) }
                                }
                                // Listing takes longer the more books there are, so books come on screen in batches.
                                if (now - listedAt > 1500) {
                                    showBooks(store.list())
                                    listedAt = SystemClock.elapsedRealtime()
                                }
                            }
                        }.getOrNull()?.let {
                            total = LibraryScanner.Result(before.added + it.added, before.skipped + it.skipped, before.removed + it.removed)
                        }
                    }
                }
            }
            val grouped = if (_uiState.value.byFolder) withContext(Dispatchers.IO) { followFolders() } else 0
            _uiState.update { it.copy(scanning = null, scanned = total, newCollections = grouped) }
            // Files may have been replaced.
            covers.release()
            reload()
            showTabWithBooks()
        }
    }

    private suspend fun followFolders(): Int {
        val books = store.list()
        // Everything lands in these, so they say nothing about the books.
        val plain = PhoneFiles.roots(getApplication()).flatMap { listOf(File(it, "Download"), File(it, "Documents")) }.toSet()
        return collectionLock.withLock {
            runCatching { collections.follow(books, _uiState.value.folders, plain) }.getOrDefault(0)
        }
    }

    /** What was found until now stays in the library. */
    fun stopScan() {
        scanJob?.cancel()
        _uiState.update { it.copy(scanning = null) }
        viewModelScope.launch { reload() }
    }

    /** Reads the library again, as after a book was read. */
    fun refresh() {
        viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        val (books, groups, progress) = withContext(Dispatchers.IO) {
            // Found out here once, or the library would do it while it comes on screen.
            val books = store.list().onEach { it.plainTitle }
            Triple(books, collections.list(), progressOf(books))
        }
        // Waits until they are read, so that no book shows its old name first.
        data.names.get()
        withContext(Dispatchers.Default) { showBooks(books) }
        _uiState.update { it.copy(collections = groups, progress = progress, loaded = true) }
    }

    private fun showBooks(books: List<StoredBook>) {
        stored = books
        _uiState.update { it.copy(books = BookNames.apply(books, data.names.value.value)) }
    }

    /** [book] with the names in its file. */
    fun withOwnName(book: StoredBook): StoredBook = stored.firstOrNull { it.id == book.id } ?: book

    fun rename(book: StoredBook, title: String, author: String) {
        val original = withOwnName(book)
        data.names.change { BookNames.rename(it, original, title, author) }
    }

    private fun progressOf(books: List<StoredBook>): Map<String, Progress> = books.mapNotNull { book ->
        Progress.of(data.places[book.id])?.let { book.id to it }
    }.toMap()

    /** The book stays in the library. One that was being read keeps its place, a finished one begins anew. */
    fun takeOff(list: BookList, book: StoredBook): Unit = when (list) {
        BookList.READING -> move(book, ListMove.OFF_READING) { takeOff(list, book.id, it) }
        BookList.FINISHED -> {
            val place = data.places[book.id]
            move(book, ListMove.OFF_FINISHED, place) { takeOff(list, book.id, it) }
            data.places.forget(book.id)
            showProgress(book)
        }
    }

    /** From today on; the days before keep their ticks. */
    fun setGoal(minutes: Int) = data.log.change { it.withGoal(LocalDate.now().toEpochDay(), minutes) }

    fun finish(book: StoredBook): Unit = move(book, ListMove.TO_FINISHED) { finish(LocalDate.now().toEpochDay(), book.id, it) }

    /** [change] gets the time the book was last read. */
    private fun move(book: StoredBook, move: ListMove, place: ReadingPlace? = null, change: ReadingLog.(Long) -> ReadingLog) {
        val readAt = _uiState.value.progress[book.id]?.openedAt ?: 0
        val moved = MovedBook(book, move, data.log.value.value, place)
        data.log.change { it.change(readAt) }
        moveUndoJob?.cancel()
        moveUndoJob = viewModelScope.launch {
            _uiState.update { it.copy(moved = moved) }
            delay(UNDO_TIME)
            _uiState.update { it.copy(moved = null) }
        }
    }

    fun undoMove() {
        val moved = _uiState.value.moved ?: return
        moveUndoJob?.cancel()
        _uiState.update { it.copy(moved = null) }
        if (moved.place != null) {
            data.places.set(moved.book.id, moved.place)
            showProgress(moved.book)
        }
        data.log.change { it.withListsOf(moved.before, moved.book.id) }
    }

    private fun showProgress(book: StoredBook) =
        _uiState.update { it.copy(progress = it.progress - book.id + progressOf(listOf(book))) }

    fun search(query: String) = _uiState.update { it.copy(query = query) }

    fun remove(book: StoredBook) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                libraryLock.withLock { store.removeByHand(book) }
                collectionLock.withLock { collections.forget(book.id) }
                settings.forget(book.id)
            }
            reload()
        }
    }

    fun open(book: StoredBook) = open(book.title) { book }

    /** Comes in through a widget or a shortcut, whatever is on screen. */
    fun enter(door: Door, book: String?) {
        stopReopening()
        when (door) {
            Door.READ -> openById(book, listen = false)
            Door.LISTEN -> openById(book, listen = true)
            Door.HOME -> leaveFor()
            Door.LIBRARY -> {
                closeBook()
                showLibrary()
            }
            Door.SEARCH -> leaveFor(HomePlace.Library(searching = true))
            Door.ADD -> leaveFor(HomePlace.AddBooks())
        }
    }

    /** From an open book too. Back from there leads home. */
    private fun leaveFor(vararg places: HomePlace) {
        closeBook()
        _uiState.update { it.copy(places = listOf(HomePlace.Home) + places, query = "", scanned = null) }
    }

    private fun openById(id: String?, listen: Boolean) {
        if (_uiState.value.opened?.let { it.id == id } == true) {
            if (listen) _uiState.update { it.copy(listen = true) }
            return
        }
        viewModelScope.launch {
            val book = _uiState.value.books.firstOrNull { it.id == id }
                ?: withContext(Dispatchers.IO) { store.list().firstOrNull { it.id == id } }?.let { BookNames.apply(it, data.names.get()) }
            // It left the library after the home screen of the phone was last told.
            if (book == null) leaveFor() else open(book.title, listen = listen) { book }
        }
    }

    fun onListening() = _uiState.update { it.copy(listen = false) }

    fun openAt(highlight: Highlight) {
        val book = _uiState.value.books.firstOrNull { it.id == highlight.book } ?: return
        open(book.title, at = highlight) { book }
    }

    /** The next volume begins anew when it was read before. */
    fun openNext(book: StoredBook) = open(book.title, anew = _uiState.value.progress[book.id]?.isFinished == true) { book }

    /** Opens a file handed over by another app. It joins the library like any other book. */
    fun openFile(uri: Uri) = open(uri.lastPathSegment.orEmpty().substringAfterLast('/')) { add(uri) }

    private fun open(title: String, anew: Boolean = false, at: Highlight? = null, listen: Boolean = false, find: suspend () -> StoredBook) {
        stopReopening()
        if (!_uiState.value.opening) launchOpen(title, anew, at, listen, find)
    }

    /** What the reader asks for goes before the book that would come back by itself, however far that is. */
    private fun stopReopening() {
        if (reopening == null) return
        reopening = null
        // Nothing else can be opening until now.
        openJob?.cancel()
        _uiState.update { it.copy(opening = false) }
    }

    private fun launchOpen(title: String, anew: Boolean = false, at: Highlight? = null, listen: Boolean = false, find: suspend () -> StoredBook) {
        val stopped = openJob?.takeIf { it.isCancelled }
        _uiState.update { it.copy(opening = true, scanned = null) }
        openJob = viewModelScope.launch {
            // It may still be unpacking the very same book.
            stopped?.join()
            var error: BookError? = null
            // The library on screen knows the book as it is now.
            var isListed = false
            val ready = withContext(Dispatchers.IO) {
                try {
                    val found = find()
                    val prepared = store.prepare(found)
                    isListed = prepared === found && _uiState.value.books.any { it === found }
                    BookNames.apply(prepared, data.names.get()).also {
                        if (anew) data.places.savePage(it.id, page = 0, offset = 0f, progress = 0f, chapter = null)
                    }
                } catch (e: BookException) {
                    error = e.error
                    null
                } catch (_: Exception) {
                    error = BookError.CORRUPT
                    null
                } catch (_: OutOfMemoryError) {
                    error = BookError.UNSUPPORTED
                    null
                }
            }
            val isNew = ready != null && at == null && !ready.hasPages && data.places.isNew(ready.id)
            _uiState.update {
                it.copy(opening = false, opened = ready, openedAt = at, intro = if (isNew) BookAbout() else null, listen = listen, failures = listOfNotNull(error?.let { e -> ImportFailure(title, e) }))
            }
            reopening = null
            saved[OPENED] = ready?.id
            if (ready != null) {
                if (isNew) launch { tellAbout(ready) } else covers.release()
                // Going through a large library would take from the phone what the book needs to open.
                if (!isListed) reload()
            }
        }
    }

    /** The introduction is on screen already, and gets its details when they have been read. */
    private suspend fun tellAbout(book: StoredBook) {
        val about = withContext(Dispatchers.IO) {
            try {
                book.openFiles().use { files ->
                    val content = TextBookParser.parse(files)
                    content.about.copy(language = BookLanguage.known(content))
                }
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        } ?: return
        _uiState.update { if (it.opened?.id == book.id && it.intro != null) it.copy(intro = about) else it }
    }

    /** From the introduction to the book itself. */
    fun startReading() {
        _uiState.value.opened?.let { data.places.start(it.id) }
        covers.release()
        _uiState.update { it.copy(intro = null) }
    }

    override fun onCleared() = covers.close()

    fun closeBook() {
        saved[OPENED] = null
        _uiState.update { it.copy(opened = null, intro = null, listen = false) }
    }

    fun clearFailures() = _uiState.update { it.copy(failures = emptyList()) }

    private companion object {
        const val OPENED = "opened"
    }
}
