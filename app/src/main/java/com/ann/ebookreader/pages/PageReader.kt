package com.ann.ebookreader.pages

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.util.LruCache
import com.ann.ebookreader.DeviceMemory
import com.ann.ebookreader.MemoryPressure
import com.ann.ebookreader.book.BookFormat
import com.ann.ebookreader.book.Contents
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.SearchHit
import com.ann.ebookreader.book.SearchState
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.book.TextSearch
import com.ann.ebookreader.book.TocEntry
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.progress.ReadingPlaces
import com.ann.ebookreader.storage.Saved
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Pages of fixed shape: a PDF or a comic. Methods are blocking and called from one thread at a time. */
interface PageSource : Closeable {
    /** Height divided by width of every page, known before any page is drawn so the list never shifts. */
    val ratios: List<Float>

    /** [width] is that of what [crop] leaves of the page. */
    fun render(page: Int, width: Int, crop: Crop = Crop.NONE): Bitmap?

    /** True when [renderPart] can draw this page. */
    fun hasParts(page: Int): Boolean = false

    /** One [part] of a long page. [width] and [crop] are those of the page. */
    fun renderPart(page: Int, width: Int, crop: Crop, strip: Strip, part: Int): Bitmap? = null

    /** The table of contents, its chapters being pages. */
    fun outline(): List<TocEntry> = emptyList()

    /** False when the pages are only pictures as far as this phone can tell. */
    val hasText: Boolean get() = false
    fun text(page: Int): String = ""
}

/** Why a PDF with a password is not open yet. */
enum class PdfLock {
    /** The reader has to type it. */
    ASKS,

    /** The one that was typed is being tried. */
    TRIES,

    /** It was not the right one. */
    WRONG,

    /** This phone can't open such a file at all. */
    STAYS,
}

data class PageReaderState(
    /** Also while a password is asked for. */
    val loading: Boolean = true,
    val failed: Boolean = false,
    /** Null when there is no password in the way. */
    val lock: PdfLock? = null,
    val title: String = "",
    /** Height divided by width of every page as it is shown. */
    val ratios: List<Float> = emptyList(),
    /** The same with the margins, which small pictures of the pages always have. */
    val wholeRatios: List<Float> = emptyList(),
    /** What is cut from each page. Empty while pages are shown with their margins. */
    val crops: List<Crop> = emptyList(),
    /** Every page was looked at, and none has margins. */
    val nothingToCut: Boolean = false,
    val firstPage: Int = 0,
    /** Part of the first page that is above the screen. */
    val firstOffset: Float = 0f,
    val contents: Contents = Contents(),
    val bookmarks: List<Bookmark> = emptyList(),
    /** Null when there is no text to search. */
    val search: SearchState? = null,
) {
    /** With the margins [cuts] left out. [isComplete] when every page was looked at. */
    fun cut(cuts: List<Crop>, isComplete: Boolean): PageReaderState {
        if (cuts.size != wholeRatios.size || cuts.isEmpty()) return uncut()
        return copy(
            ratios = wholeRatios.mapIndexed { page, whole -> cuts[page].ratio(whole) },
            crops = cuts,
            nothingToCut = isComplete && cuts.all { it == Crop.NONE },
        )
    }

    /** The file did not open for want of the right password. [wasTyped] when the reader just gave one. */
    fun locked(takesPassword: Boolean, wasTyped: Boolean) =
        if (takesPassword) copy(lock = if (wasTyped) PdfLock.WRONG else PdfLock.ASKS)
        else copy(loading = false, failed = true, lock = PdfLock.STAYS)

    /** True when a password can be tried. One at a time. */
    val asksPassword get() = lock == PdfLock.ASKS || lock == PdfLock.WRONG

    fun uncut() = copy(ratios = wholeRatios, crops = emptyList(), nothingToCut = false)
}

class PageReader(
    private val book: StoredBook,
    private val places: ReadingPlaces,
    private val bookmarks: Saved<List<Bookmark>>,
    private val memory: DeviceMemory,
    private var cropped: Boolean,
) {

    /** Pictures only, unlike a PDF. */
    val isComic: Boolean = book.format != BookFormat.PDF

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PageReaderState(title = book.title))
    val state: StateFlow<PageReaderState> = _state.asStateFlow()

    private val lock = Mutex()
    private var source: PageSource? = null

    @Volatile
    private var closed = false

    /** [part] is null for the whole page. */
    private data class Drawn(val page: Int, val width: Int, val crop: Crop, val strip: Strip? = null, val part: Int? = null)

    private val cache = object : LruCache<Drawn, Bitmap>(memory.pageCacheBytes) {
        override fun sizeOf(key: Drawn, value: Bitmap) = value.allocationByteCount
    }

    private val thumbnails = object : LruCache<Int, Bitmap>(THUMBNAIL_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap) = value.allocationByteCount
    }

    /** Changes with the file of the book. */
    private val version by lazy { Phone.find(book.source).let { "${it?.size ?: 0} ${it?.modified ?: 0}" } }
    private val savedMargins by lazy { SavedRatios(File(book.dir, "margins"), "$version 2") }

    /** The margins of each page, null for one that was not looked at yet. Changed on the main thread only. */
    private var margins: List<Crop?> = emptyList()

    /** What to cut by them. Not called crops: inside of the state that name is what is on screen. */
    private var found: List<Crop> = emptyList()
    private var looking: Job? = null

    /** The page being read. */
    private var near = 0

    /** Pages are on the move. What can wait does, as a cheap phone needs all it has for the motion. */
    val moving = MutableStateFlow(false)
    private var ahead: Job? = null

    private fun openSource(password: String?): PageSource {
        val saved = SavedRatios(File(book.dir, "ratios"), version)
        val known = saved.read()
        val opened = if (book.format == BookFormat.PDF) {
            PdfPages(book.source, known, memory.mostPixels, password)
        } else {
            book.openFiles().let { ComicPages(it, book.pageNames(it), known) }
        }
        if (opened.ratios !== known) saved.write(opened.ratios)
        return opened
    }

    /** What is on screen stays there: the screen holds on to it by itself. */
    private val release = {
        cache.evictAll()
        thumbnails.evictAll()
    }

    init {
        MemoryPressure.add(release)
        scope.launch {
            bookmarks.value.collect { all -> _state.update { it.copy(bookmarks = Bookmarks.of(all, book.id)) } }
        }
        scope.launch { open(typed = null) }
    }

    /** Tries [password] on a PDF that asks for one. */
    fun unlock(password: String) {
        if (!_state.value.asksPassword) return
        _state.update { it.copy(lock = PdfLock.TRIES) }
        scope.launch { open(password) }
    }

    /** [typed] is null at first, when only a password from before is known, if any. */
    private suspend fun open(typed: String?) {
        val password = typed ?: PdfPasswords[book.id]
        val result = withContext(Dispatchers.IO) {
            // With the lock, so that a close during this waits and then finds the source.
            lock.withLock {
                if (closed) return@withLock null
                runCatching {
                    openSource(password).also { opened ->
                        source = opened
                        val saved = savedMargins.read()?.takeIf { it.size == 4 * opened.ratios.size }
                        margins = saved?.chunked(4) { (left, top, right, bottom) -> Crop(left, top, right, bottom).takeUnless { left.isNaN() } }
                            ?: opened.ratios.map { null }
                        found = Crops.of(margins, opened.ratios, text = book.format == BookFormat.PDF)
                    }
                }
            }
        } ?: return
        val opened = result.getOrElse { error ->
            if (error is PdfLockedException) {
                if (typed == null) PdfPasswords.forget(book.id)
                _state.update { it.locked(PdfPages.takesPassword, wasTyped = typed != null) }
            } else {
                _state.update { it.copy(loading = false, failed = true, lock = null) }
            }
            return
        }
        if (typed != null) PdfPasswords[book.id] = typed
        val last = (opened.ratios.size - 1).coerceAtLeast(0)
        val place = places[book.id]
        near = place.page.coerceIn(0, last)
        _state.update {
            it.copy(
                loading = false,
                lock = null,
                ratios = opened.ratios,
                wholeRatios = opened.ratios,
                firstPage = place.page.coerceIn(0, last),
                firstOffset = if (place.page <= last) place.offset.coerceIn(0f, 1f) else 0f,
            ).shown()
        }
        findMargins()
        lookInside(opened)
    }

    /** Leaves out the white margins, or shows them again. */
    fun setCropped(on: Boolean) {
        if (on == cropped) return
        cropped = on
        _state.update { it.shown() }
        findMargins()
    }

    private fun PageReaderState.shown() = if (cropped) cut(found, isComplete = null !in margins) else uncut()

    /** Looks at every page once in the life of a book, the one being read first. Until then a page is shown whole. */
    private fun findMargins() {
        val whole = _state.value.wholeRatios
        if (!cropped || null !in margins || whole.isEmpty() || looking?.isActive == true) return
        val text = book.format == BookFormat.PDF
        looking = scope.launch {
            var shownAt = SystemClock.elapsedRealtime()
            val first = if (Crops.areAlike(whole, text)) Crops.samples(whole.size).toMutableList() else mutableListOf()
            while (cropped) {
                // Forward from there, as an archive is read fastest.
                val page = first.removeFirstOrNull()
                    ?: (near until margins.size).firstOrNull { margins[it] == null }
                    ?: margins.indexOf(null).takeIf { it >= 0 }
                    ?: break
                if (margins[page] != null) continue
                moving.first { !it }
                val startedAt = SystemClock.elapsedRealtime()
                val margin = withContext(Dispatchers.IO) { lock.withLock { source?.let { marginsOf(it, page) } } } ?: break
                margins = margins.toMutableList().also { it[page] = margin }
                val now = SystemClock.elapsedRealtime()
                if (page - near in -1..2 || now - shownAt > 500 || null !in margins) {
                    shownAt = now
                    val seen = margins
                    found = withContext(Dispatchers.Default) { Crops.of(seen, whole, text) }
                    _state.update { it.shown() }
                }
                // Nobody waits for the pages further on: half of the time is left to the phone.
                if (first.isEmpty() && page - near !in 0..2) delay((SystemClock.elapsedRealtime() - startedAt).coerceAtMost(500))
            }
            launch(Dispatchers.IO) { saveMargins() }
        }
    }

    private fun saveMargins() = savedMargins.write(
        margins.flatMap { it?.run { listOf(left, top, right, bottom) } ?: List(4) { Float.NaN } },
    )

    /** None when the page can't be drawn. */
    private fun marginsOf(source: PageSource, page: Int): Crop = try {
        val picture = source.render(page, LOOK_WIDTH)
        // What is on the GPU can't be looked at.
        val readable = if (picture?.config == Bitmap.Config.ARGB_8888) picture else picture?.copy(Bitmap.Config.ARGB_8888, false)
        if (readable == null) Crop.NONE else {
            val pixels = IntArray(readable.width * readable.height)
            readable.getPixels(pixels, 0, readable.width, 0, 0, readable.width, readable.height)
            for (i in pixels.indices) pixels[i] = light(pixels[i])
            Margins.find(pixels, readable.width, readable.height).also {
                picture?.recycle()
                readable.recycle()
            }
        }
    } catch (_: Exception) {
        Crop.NONE
    } catch (_: OutOfMemoryError) {
        cache.evictAll()
        Crop.NONE
    }

    /** From 0 to 255, on white paper. */
    private fun light(color: Int): Int {
        val light = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
        val alpha = Color.alpha(color)
        return if (alpha == 255) light else (light * alpha + 255 * (255 - alpha)) / 255
    }

    /** What the first page does not have to wait for. */
    private suspend fun lookInside(source: PageSource) {
        val toc = withContext(Dispatchers.IO) { source.outline() }
        _state.update { it.copy(contents = Contents(toc, toc.map { entry -> entry.chapter + 1 })) }
        if (!source.hasText) return
        // Scanned books have no text at all, so a few pages tell.
        val count = source.ratios.size
        val samples = (0 until count step (count / 8).coerceAtLeast(1)).take(9)
        if (samples.any { text(it).isNotBlank() }) _state.update { it.copy(search = it.search ?: SearchState()) }
    }

    private suspend fun text(page: Int): String = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                source?.text(page).orEmpty()
            } catch (_: Exception) {
                ""
            } catch (_: OutOfMemoryError) {
                ""
            }
        }
    }

    private var searching: Job? = null

    /** Pages are still drawn between the pages that are searched. */
    fun search(query: String) {
        searching?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(search = SearchState()) }
            return
        }
        _state.update { it.copy(search = SearchState(query, searching = true)) }
        searching = scope.launch {
            val hits = ArrayList<SearchHit>()
            for (page in _state.value.ratios.indices) {
                val text = text(page)
                val found = withContext(Dispatchers.Default) {
                    TextSearch.find(text, query).map { TextSearch.hit(text, it, page + 1, page.toString()) }
                }
                if (found.isEmpty()) continue
                hits += found
                val more = hits.size > TextSearch.MOST
                _state.update { it.copy(search = SearchState(query, searching = !more, hits.take(TextSearch.MOST), more)) }
                if (more) return@launch
            }
            _state.update { it.copy(search = it.search?.copy(searching = false)) }
        }
    }

    /** [page] counts from 0. */
    fun toggleBookmark(page: Int) = bookmarks.change {
        Bookmarks.toggle(it, Bookmark(book.id, page.toString(), page + 1, createdAt = System.currentTimeMillis()))
    }

    fun removeBookmark(bookmark: Bookmark) = bookmarks.change { it - bookmark }

    fun cached(page: Int, width: Int, crop: Crop): Bitmap? = cache.get(Drawn(page, width, crop))

    suspend fun load(page: Int, width: Int, crop: Crop): Bitmap? = load(Drawn(page, width, crop)) { it.render(page, width, crop) }

    /** How to show a page of this shape in parts, null when it is not too large for the memory as a whole. */
    fun strip(ratio: Float, width: Int): Strip? = if (isComic) Strip.of(ratio, width, cache.maxSize() / 2) else null

    /** Null when that was not found out yet, see [findParts]. */
    fun knownParts(page: Int): Boolean? = parts[page]

    private val parts = ConcurrentHashMap<Int, Boolean>()

    suspend fun findParts(page: Int): Boolean = parts[page] ?: withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                source?.hasParts(page)?.also { parts[page] = it } ?: false
            } catch (_: Exception) {
                false
            } catch (_: OutOfMemoryError) {
                false
            }
        }
    }

    fun cachedPart(page: Int, width: Int, crop: Crop, strip: Strip, part: Int): Bitmap? = cache.get(Drawn(page, width, crop, strip, part))

    /** Null when it can't be drawn. If that is not for want of memory, [knownParts] says from then on that the page has none. */
    suspend fun loadPart(page: Int, width: Int, crop: Crop, strip: Strip, part: Int): Bitmap? =
        load(Drawn(page, width, crop, strip, part)) { source ->
            val bitmap = try {
                source.renderPart(page, width, crop, strip, part)
            } catch (_: Exception) {
                null
            }
            bitmap.also { if (it == null) parts[page] = false }
        }

    private suspend fun load(key: Drawn, render: (PageSource) -> Bitmap?): Bitmap? = withContext(Dispatchers.IO) {
        lock.withLock {
            cache.get(key) ?: try {
                // One that is too large would only drive out all the others and then itself.
                source?.let(render)?.also { if (it.allocationByteCount <= cache.maxSize()) cache.put(key, it) }
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                cache.evictAll()
                null
            }
        }
    }

    /** A small picture of [page]. The wait lets pages that only rush past the slider be skipped. */
    suspend fun thumbnail(page: Int): Bitmap? = thumbnails.get(page) ?: withContext(Dispatchers.IO) {
        delay(60)
        lock.withLock {
            try {
                source?.render(page, THUMBNAIL_WIDTH)?.also { thumbnails.put(page, it) }
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }

    fun onPageShown(page: Int, width: Int) {
        // Bitmaps are not recycled by hand: the list may still draw one that just left the cache.
        near = page
        // Pages that only rushed past would keep the one on screen waiting.
        ahead?.cancel()
        ahead = scope.launch {
            val now = _state.value
            val ratio = now.ratios.getOrNull(page + 2) ?: return@launch
            // Long strips would not be kept until they are needed, while the page on screen waits for them.
            if (4f * width * width * ratio <= cache.maxSize() / 2) load(page + 2, width, now.crops.getOrElse(page + 2) { Crop.NONE })
        }
    }

    /** [page] counts from 0, [offset] is the part of it above the screen. */
    fun savePlace(page: Int, offset: Float, atEnd: Boolean) {
        near = page
        val count = _state.value.ratios.size
        if (count > 0) {
            places.savePage(book.id, page, offset, if (atEnd) 1f else page.toFloat() / count, _state.value.contents.titleAt(page + 1))
        }
    }

    fun close() {
        closed = true
        val isLooking = looking?.isActive == true
        scope.cancel()
        MemoryPressure.remove(release)
        release()
        // Waits for a page being drawn; closing a PDF during that would crash natively.
        CoroutineScope(Dispatchers.IO).launch {
            lock.withLock {
                source?.close()
                source = null
            }
            // The rest is looked at the next time.
            if (isLooking) saveMargins()
        }
    }

    private companion object {
        const val THUMBNAIL_BYTES = 8 * 1024 * 1024
        const val THUMBNAIL_WIDTH = 240

        /** Enough to see small letters in the margin. */
        const val LOOK_WIDTH = 300
    }
}
