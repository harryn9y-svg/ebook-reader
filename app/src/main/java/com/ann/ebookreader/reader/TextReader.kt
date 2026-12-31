package com.ann.ebookreader.reader

import android.content.Context
import android.os.SystemClock
import android.speech.tts.Voice
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.ann.ebookreader.book.Contents
import com.ann.ebookreader.book.SearchHit
import com.ann.ebookreader.book.SearchState
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.book.TextBook
import com.ann.ebookreader.book.TextBookParser
import com.ann.ebookreader.book.TocEntry
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.progress.ReadingPlaces
import com.ann.ebookreader.fonts.FontFamily
import com.ann.ebookreader.fonts.FontLibrary
import com.ann.ebookreader.settings.BookSettings
import com.ann.ebookreader.settings.PageFont
import com.ann.ebookreader.settings.ReaderFont
import com.ann.ebookreader.settings.TapAction
import com.ann.ebookreader.settings.TextAlign
import com.ann.ebookreader.storage.Saved
import com.ann.ebookreader.translate.GoogleTranslate
import com.ann.ebookreader.translate.TranslationText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class TextReaderState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    /** Says why, when [failed]. */
    @param:StringRes val failure: Int = R.string.error_corrupt,
    val title: String = "",
    val contents: Contents = Contents(),
    val bookmarks: List<Bookmark> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    /** Tells which highlight can be changed right now, see Highlight.key. */
    val chosenKey: String? = null,
    val page: Int = 1,
    /** The page on the right when two are shown and there is text on both. */
    val rightPage: Int? = null,
    val pageCount: Int = 1,
    val barsVisible: Boolean = false,
    /** Reading aloud, also while [paused]. */
    val speaking: Boolean = false,
    val paused: Boolean = false,
    val preparingSpeech: Boolean = false,
    /** Null when reading aloud goes on without end. */
    val sleepTime: SleepTime? = null,
    /** Until the time is over; 0 for the end of the chapter. */
    val sleepSeconds: Int = 0,
    /** The voice fell silent because the time was over. */
    val sleepOver: Boolean = false,
    /** What was tried, when nothing on the phone could read the book aloud. */
    val speechProblem: String? = null,
    /** What was just done, shown for a moment. */
    @param:StringRes val notice: Int? = null,
    val search: SearchState = SearchState(),
    /** The page left by the last jump, while going back to it is offered. */
    val backPage: Int? = null,
    /** The last line of the book is on screen. */
    val atEnd: Boolean = false,
) {
    /** The page being read has a bookmark. */
    val isMarked: Boolean get() = bookmarks.any { it.page == page }

    val chosen: Highlight? get() = highlights.find { it.key == chosenKey }
}

/** State and logic of one open text book. The page itself is drawn by reader.js. */
class TextReader(
    private val context: Context,
    private val book: StoredBook,
    private val settings: BookSettings,
    private val places: ReadingPlaces,
    private val bookmarks: Saved<List<Bookmark>>,
    private val highlights: Saved<List<Highlight>>,
    private val fonts: FontLibrary,
    /** For phones with little memory: fewer chapters around the screen are kept. */
    val light: Boolean = false,
    /** Opens there instead of where the book was left. */
    private val startAt: Highlight? = null,
    private val auto: AutoRun,
    private val removals: Removals,
) : Speaker.Listener, SpeechControl {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(TextReaderState(title = book.title))
    val state: StateFlow<TextReaderState> = _state.asStateFlow()

    private val scripts = Channel<String>(Channel.UNLIMITED)

    private val turning = Channel<Boolean>(Channel.UNLIMITED)

    /** Pages to turn, forward or back. */
    val turns: Flow<Boolean> = turning.receiveAsFlow()

    /** How long a page takes to turn over, 0 when it changes at once. */
    val flipMillis: Int get() = settings.settings.value.let { if (it.pagedText) it.flipText.millis else 0 }

    val swipes: Boolean get() = settings.settings.value.swipe

    /** JavaScript for the page to run, in order. */
    val commands: Flow<String> = scripts.receiveAsFlow()

    @Volatile
    var server: BookServer? = null
        private set

    private var text: TextBook? = null
    private var pages = TextPages(emptyList())
    private var speaker: Speaker? = null
    private var chapter = 0
    private var closed = false

    init {
        scope.launch {
            var before = settings.settings.value
            // Also when the font in use is removed or comes back.
            combine(settings.settings, fonts.state.map { it.added }.distinctUntilChanged()) { now, _ -> now }.collect { now ->
                val fontBefore = family
                family = fonts.find(now.font)
                if (now.rate != before.rate) {
                    speaker?.setRate(now.rate / 100f)
                }
                // The first value reaches the page together with the book.
                // The page does not show these.
                val shown = now.copy(
                    rate = before.rate,
                    fullScreen = before.fullScreen,
                    warm = before.warm,
                    warmth = before.warmth,
                    autoSpeedText = before.autoSpeedText,
                    autoSecondsText = before.autoSecondsText,
                )
                if (shown != before || family != fontBefore) run("Reader.settings(${settingsJson()})")
                before = now
            }
        }
        scope.launch {
            bookmarks.value.collect { all -> _state.update { it.copy(bookmarks = Bookmarks.of(all, book.id)) } }
        }
        scope.launch {
            highlights.value.map { Highlights.of(it, book.id) }.distinctUntilChanged().collect { its ->
                _state.update { it.copy(highlights = its) }
                run("Reader.highlights(${highlightsJson(its)})")
            }
        }
        scope.launch {
            val opened = withContext(Dispatchers.IO) {
                runCatching {
                    val files = book.openFiles()
                    runCatching { TextBookParser.parse(files) }.onFailure { files.close() }.getOrThrow()
                }.getOrNull()
            }
            when {
                opened == null -> _state.update { it.copy(loading = false, failed = true) }
                closed -> opened.files.close()
                else -> {
                    text = opened
                    pages = TextPages(opened.chapters.map { it.size.coerceAtLeast(1) })
                    family = fonts.find(settings.settings.value.font)
                    server = BookServer(context.assets, opened, { family }, ::startJson)
                    val left = places[book.id]
                    if (startAt != null && left.text != null) offerBack(left.text, pages.pageAt(left.progress ?: 0f), startAt.page)
                    _state.update { it.copy(contents = contentsOf(opened), pageCount = pages.count, loading = false) }
                }
            }
        }
    }

    private fun contentsOf(opened: TextBook) = Contents(opened.toc, opened.toc.map { pages.pageIn(it.chapter, 0.0) })

    /** The font of the settings when it is not one of ReaderFont. Null when it is gone: the book shows its own. */
    @Volatile
    private var family: FontFamily? = null

    private fun pageFont(): PageFont = family?.let(PageFont::of)
        ?: ReaderFont.entries.find { it.name == settings.settings.value.font }?.let(PageFont::of)
        ?: PageFont.BOOK

    @Volatile
    private var started = false

    private fun startJson(): JSONObject {
        // A page that is lost and made again goes on where it was.
        val place = if (startAt != null && !started) placeOf(startAt) else places[book.id].text
        started = true
        return JSONObject()
            .put("settings", settingsJson())
            .put("highlights", highlightsJson(_state.value.highlights))
            .put("place", place?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject.NULL)
    }

    private fun settingsJson(): JSONObject = settings.settings.value.let {
        val font = pageFont()
        JSONObject()
            .put("bg", it.colors.background)
            .put("fg", it.colors.text)
            .put("link", it.colors.link)
            .put("dark", it.colors.dark)
            .put("size", "${it.fontSize}px")
            .put("line", "${it.lineHeight / 100f}")
            .put("left", "${it.marginSides}px")
            .put("right", "${it.marginSides}px")
            .put("weight", "${it.cssWeight(font)}")
            .put("bold", "${it.cssWeight(font) + 300}")
            .put("font", font.family.takeIf { font.loaded } ?: JSONObject.NULL)
            .put("faces", font.faces)
            .put("css", it.css(font))
            .put("aligned", it.align != TextAlign.BOOK)
            .put("paged", it.pagedText)
            .put("swipe", it.swipe)
    }

    // ---- From the screen ----

    fun openToc(entry: TocEntry) = jump(JSONObject().put("c", entry.chapter).put("id", entry.fragment))

    /** The way back is offered once the page is there, see [onJumped]. */
    private fun jump(place: JSONObject) {
        stopSpeaking()
        run("Reader.jump($place)")
    }

    // The place being read, kept while another page is only being looked at.
    private var readingPlace: String? = null
    private var previewing = false

    // The place left by the last jump.
    private var backPlace: String? = null

    private fun placeOf(page: Int): String {
        val place = pages.place(page)
        return JSONObject().put("c", place.chapter).put("e", -1).put("f", place.fraction).toString()
    }

    /** [place] comes from a bookmark or a search. */
    fun openPlace(place: String) = jump(JSONObject(place))

    /** Adds a bookmark at the place on screen, or removes the one this page has. */
    fun toggleBookmark() = run("Reader.bookmark()")

    // ---- Highlights ----

    private var color: HighlightColor
        get() = prefs.getString(COLOR, null).let { name -> HighlightColor.entries.find { it.name == name } } ?: HighlightColor.PINK
        set(value) = prefs.edit { putString(COLOR, value.name) }

    private fun highlightsJson(list: List<Highlight>) = JSONArray(
        list.map { JSONObject().put("id", it.key).put("c", it.chapter).put("t", it.start).put("n", it.length).put("color", it.color.css) },
    )

    private fun placeOf(highlight: Highlight) = JSONObject().put("c", highlight.chapter).put("t", highlight.start).toString()

    /** Marks the selected text in the color used last, which can be changed right after. [marking] is what reader.js made of it. */
    fun highlight(marking: String) {
        val found = runCatching { JSONObject(marking) }.getOrNull() ?: return
        if (!found.has("t")) {
            _state.update { it.copy(notice = R.string.highlight_unsupported) }
            return
        }
        val chapter = found.getInt("c")
        val page = pages.pageIn(chapter, found.getDouble("f"))
        val new = Highlight(
            book = book.id,
            chapter = chapter,
            start = found.getInt("t"),
            length = found.getInt("n"),
            color = color,
            text = found.getString("text"),
            page = page,
            title = _state.value.contents.titleAt(page),
            createdAt = System.currentTimeMillis(),
        )
        removals.forget()
        highlights.change { Highlights.put(it, new) }
        chooseHighlight(new.key)
    }

    fun chooseHighlight(key: String) = _state.update { it.copy(chosenKey = key, barsVisible = false) }

    fun hideBars() = _state.update { it.copy(barsVisible = false) }

    fun leaveHighlight() = _state.update { it.copy(chosenKey = null) }

    fun recolor(highlight: Highlight, color: HighlightColor) {
        this.color = color
        highlights.change { Highlights.recolor(it, highlight.key, color) }
    }

    fun removeHighlight(highlight: Highlight) {
        // Its bar would come back with it.
        leaveHighlight()
        removals.removeHighlight(highlight)
    }

    fun openHighlight(highlight: Highlight) = openPlace(placeOf(highlight))

    private fun offerBack(place: String, from: Int, to: Int) {
        backPlace = place
        jumpedTo = to
        _state.update { it.copy(page = to, backPage = from.takeIf { from != to }) }
    }

    private var searches = 0

    fun search(query: String) {
        _state.update { it.copy(search = SearchState(query, searching = query.isNotBlank())) }
        run("Reader.search(${++searches}, ${JSONObject.quote(query)})")
    }

    /** Shows [page] without leaving the current place: [goToPage] or [endPreview] follows. */
    fun previewPage(page: Int) {
        if (!previewing) {
            stopSpeaking()
            previewing = true
            readingPlace = places[book.id].text ?: placeOf(_state.value.page)
        }
        run("Reader.go(${placeOf(page)})")
    }

    fun endPreview() {
        if (!previewing) return
        previewing = false
        run("Reader.go($readingPlace)")
    }

    fun goToPage(page: Int) {
        stopSpeaking()
        val from = _state.value.page
        offerBack(readingPlace.takeIf { previewing } ?: places[book.id].text ?: placeOf(from), from, page)
        previewing = false
        run("Reader.go(${placeOf(page)})")
    }

    private var jumpedTo = 0

    fun goBack() {
        val place = backPlace ?: return
        stopSpeaking()
        dismissBack()
        run("Reader.go($place)")
    }

    fun dismissBack() = _state.update { it.copy(backPage = null) }

    private fun run(script: String) {
        scripts.trySend(script)
    }

    private var lostAt = 0L

    /**
     * The system killed the page's process to free memory. True to create the page again at the same
     * place; a page that is lost again at once would go on like that forever.
     */
    fun onPageLost(): Boolean {
        stopSpeaking()
        val now = SystemClock.elapsedRealtime()
        val again = lostAt == 0L || now - lostAt > LOST_AGAIN
        lostAt = now
        if (!again) fail(R.string.error_memory)
        return again
    }

    fun onPageUnsupported() {
        if (!closed) fail(R.string.error_webview)
    }

    private fun fail(@StringRes why: Int) = _state.update { it.copy(failed = true, failure = why) }

    // ---- From the page ----

    fun turn(forward: Boolean) {
        leaveHighlight()
        turning.trySend(forward)
    }

    /** [x] and [y] are parts of the page's width and height. */
    fun onTap(x: Float, y: Float) {
        when {
            _state.value.chosen != null -> leaveHighlight()
            // A tap beside the menu only closes that.
            !_state.value.barsVisible && auto.tap() -> Unit
            else -> act(settings.settings.value.taps.at(x, y))
        }
    }

    /** A finger stayed on the page for long, which may have selected a word there. */
    fun onHold(action: TapAction) {
        run("Reader.unselect()")
        if (_state.value.chosen != null) leaveHighlight()
        act(action)
    }

    private fun act(action: TapAction) {
        when (action) {
            TapAction.MENU -> _state.update { it.copy(barsVisible = !it.barsVisible) }
            TapAction.NEXT_PAGE -> turn(true)
            TapAction.PREVIOUS_PAGE -> turn(false)
            TapAction.NEXT_CHAPTER -> goToChapter(true)
            TapAction.PREVIOUS_CHAPTER -> goToChapter(false)
            TapAction.BOOKMARK -> {
                tellBookmark = true
                toggleBookmark()
            }
            TapAction.FULL_SCREEN -> settings.toggleFullScreen()
            TapAction.NOTHING -> Unit
        }
    }

    // A tap marks the page without the bars, where the mark would be seen.
    private var tellBookmark = false

    fun goToChapter(forward: Boolean) {
        stopSpeaking()
        run("Reader.chapter($forward)")
    }

    /** [right] is the progress at the right one of two pages, below 0 when there is none. */
    fun onPlace(place: String, progress: Float, right: Float) {
        if (previewing) return
        // Never let an unloaded initial report (e = -1 at progress 0) wipe out an existing saved reading position.
        val existing = places[book.id]
        if (progress <= 0f && existing.text != null && (existing.progress ?: 0f) > 0f && "\"e\":-1" in place) return
        val page = pages.pageAt(progress)
        // The end of the book cannot reach the top of the screen.
        val rightPage = if (right < 0) null else pages.pageAt(right)
        val fraction = if (maxOf(page, rightPage ?: 0) == pages.count) 1f else progress
        places.saveText(book.id, place, fraction, _state.value.contents.titleAt(page))
        _state.update {
            it.copy(
                page = page,
                rightPage = rightPage,
                atEnd = maxOf(progress, right) >= 1f,
                backPage = it.backPage.takeIf { PageJump.offersBack(jumpedTo, page) },
                // Its bar would stay behind when a finger turns the page.
                chosenKey = it.chosenKey.takeIf { _ -> it.page == page },
            )
        }
    }

    /**
     * The page went to another place, by a link in the text too, and [onPlace] was told already.
     * [left] is the place before, [progress] into the book. The page number may be the same.
     */
    fun onJumped(left: String, progress: Float) {
        backPlace = left
        jumpedTo = _state.value.page
        _state.update { it.copy(backPage = pages.pageAt(progress)) }
    }

    fun onBookmark(place: String, text: String) {
        if (tellBookmark) {
            tellBookmark = false
            _state.update { it.copy(notice = if (it.isMarked) R.string.bookmark_removed else R.string.bookmark_added) }
        }
        bookmarks.change { Bookmarks.toggle(it, Bookmark(book.id, place, _state.value.page, text, System.currentTimeMillis())) }
    }

    fun onFound(search: Int, json: String) {
        if (search != searches) return
        val list = JSONArray(json)
        val found = List(list.length()) { i ->
            val hit = list.getJSONObject(i)
            SearchHit(
                page = pages.pageIn(hit.getInt("chapter"), hit.getDouble("f")),
                place = hit.getJSONObject("place").toString(),
                before = hit.getString("before"),
                match = hit.getString("match"),
                after = hit.getString("after"),
            )
        }
        _state.update { it.copy(search = it.search.copy(hits = it.search.hits + found)) }
    }

    fun onSearched(search: Int, more: Boolean) {
        if (search == searches) _state.update { it.copy(search = it.search.copy(searching = false, more = more)) }
    }

    fun onSentences(chapter: Int, from: Int, json: String, starts: String) {
        if (!_state.value.speaking) return
        if (chapter < 0) {
            stopSpeaking()
            return
        }
        val list = JSONArray(json)
        chapterStarts = JSONArray(starts).let { all -> List(all.length(), all::getInt) }
        // A book without a table of contents has a chapter in every file.
        val isNew = chapter > this.chapter && from == 0 && (0 in chapterStarts || text?.toc.isNullOrEmpty())
        this.chapter = chapter
        if (isNew && timer.time == SleepTime.CHAPTER) fallAsleep()
        if (_state.value.paused) run("Reader.mark($from)")
        speaker?.speak(List(list.length()) { list.getString(it) }, from)
    }

    // ---- Translating ----

    /** Opens Google Translate over [screen] with the [selected] text. */
    fun translate(screen: Context, selected: String) {
        val text = TranslationText.prepare(selected) ?: return
        scope.launch {
            val language = BookLanguage.ofWords(text, language() ?: Locale.ENGLISH).language
            val opened = GoogleTranslate.open(screen, text, TranslationText.target(language))
            if (!opened) _state.update { it.copy(notice = R.string.no_translator) }
        }
    }

    fun onNoticeShown() = _state.update { it.copy(notice = null) }

    // ---- Going on by itself ----

    /** From the menu. */
    fun startAuto() {
        if (_state.value.speaking || _state.value.preparingSpeech) stopSpeaking()
        _state.update { it.copy(barsVisible = false, chosenKey = null) }
        auto.start()
    }

    /** The page tells its place less often while it scrolls by itself. */
    fun setDrifting(on: Boolean) = run("Reader.drifting($on)")

    // ---- Reading aloud ----

    /** From outside the app: begins or goes on as soon as the book is there, and never stops the voice. */
    suspend fun listen() {
        if (state.first { !it.loading }.failed) return
        val now = _state.value
        if (now.paused) resumeSpeaking() else if (!now.speaking && !now.preparingSpeech) toggleSpeaking()
    }

    fun toggleSpeaking() {
        val now = _state.value
        if (now.speaking || now.preparingSpeech) {
            stopSpeaking()
            return
        }
        auto.stop()
        val ready = speaker
        // No tap on the page could hide the bars while it is being read.
        _state.update { it.copy(preparingSpeech = true, barsVisible = false, chosenKey = null) }
        if (ready != null) {
            onReady()
            return
        }
        scope.launch {
            val language = language() ?: return@launch
            // Stopped or closed while the language was being found.
            if (closed || !_state.value.preparingSpeech || speaker != null) return@launch
            speaker = Speaker(context, language, this@TextReader).apply {
                start(prefs.getString(voiceKey(language), null), settings.settings.value.rate / 100f)
            }
        }
    }

    fun pauseSpeaking() {
        if (!_state.value.speaking || _state.value.paused) return
        speaker?.pause()
        _state.update { it.copy(paused = true) }
        announce()
        count()
    }

    fun resumeSpeaking() {
        if (!_state.value.paused) return
        _state.update { it.copy(paused = false, sleepOver = false) }
        speaker?.resume()
        announce()
        count()
    }

    fun skipSentence(by: Int) {
        if (_state.value.speaking) speaker?.skip(by)
    }

    // ---- Falling asleep to it ----

    private val timer = SleepTimer(SystemClock::elapsedRealtime)
    private var counting: Job? = null

    /** Sentences of the file being read with which a chapter begins. */
    private var chapterStarts: List<Int> = emptyList()

    /** Applies to this listening only. */
    fun setSleepTime(time: SleepTime?) {
        timer.set(time)
        _state.update { it.copy(sleepTime = time, sleepSeconds = timer.secondsLeft, sleepOver = false) }
        count()
    }

    /** The timer runs, and the time left is shown, only while the voice is heard. */
    private fun count() {
        val heard = _state.value.speaking && !_state.value.paused
        timer.run(heard)
        counting?.cancel()
        if (!heard || timer.secondsLeft == 0) return
        counting = scope.launch {
            while (!timer.isOver) {
                _state.update { it.copy(sleepSeconds = timer.secondsLeft) }
                delay(1000)
            }
            _state.update { it.copy(sleepSeconds = 0) }
        }
    }

    override fun isEnough(index: Int) = timer.isOver || (timer.time == SleepTime.CHAPTER && index + 1 in chapterStarts)

    override fun onEnough() = fallAsleep()

    private fun fallAsleep() {
        pauseSpeaking()
        setSleepTime(null)
        _state.update { it.copy(sleepOver = true) }
    }

    // From the notification and the buttons of headphones.
    override fun play() = resumeSpeaking()
    override fun pause() = pauseSpeaking()
    override fun skip(by: Int) = skipSentence(by)
    override fun stop() = stopSpeaking()

    /** Tells the service that keeps the voice going while the screen is off. */
    private fun announce() {
        val now = _state.value
        NowSpeaking.set(context, if (now.speaking) Speech(now.title, playing = !now.paused, control = this) else null)
    }

    fun stopSpeaking() {
        speaker?.stop()
        // Still looking for a voice: start over next time.
        if (_state.value.preparingSpeech) closeSpeaker()
        _state.update { it.copy(speaking = false, paused = false, preparingSpeech = false) }
        setSleepTime(null)
        announce()
        run("Reader.stopSpeaking()")
    }

    private var foundLanguage: Locale? = null

    /** Found from the text of the book, when first needed. */
    private suspend fun language(): Locale? = foundLanguage
        ?: withContext(Dispatchers.IO) { text?.let { runCatching { BookLanguage.of(it) }.getOrNull() } }.also { foundLanguage = it }

    private fun closeSpeaker() {
        speaker?.close()
        speaker = null
    }

    fun dismissSpeechProblem() = _state.update { it.copy(speechProblem = null) }

    override fun onReady() {
        if (!_state.value.preparingSpeech) return
        _state.update { it.copy(speaking = true, preparingSpeech = false) }
        announce()
        count()
        run("Reader.speak(0, true)")
    }

    override fun onVoices(voices: List<Voice>, chosen: Voice) = Unit

    override fun onSentence(index: Int) = run("Reader.mark($index)")

    override fun onWord(index: Int, start: Int, end: Int) = run("Reader.markWord($index, $start, $end)")

    override fun onFinished() {
        if (!_state.value.speaking) return
        if (timer.isOver) fallAsleep()
        run("Reader.speak(${chapter + 1}, false)")
    }

    override fun onUnavailable(report: String) {
        closeSpeaker()
        _state.update { it.copy(preparingSpeech = false, speaking = false, paused = false, speechProblem = report) }
        setSleepTime(null)
        announce()
        run("Reader.stopSpeaking()")
    }

    fun close() {
        closed = true
        closeSpeaker()
        _state.update { it.copy(speaking = false, paused = false) }
        announce()
        server = null
        scope.cancel()
        text?.files?.close()
    }

    companion object {
        private const val LOST_AGAIN = 20_000L
        private const val COLOR = "highlightColor"

        /** Where the chosen voice of a language is kept. */
        fun voiceKey(language: Locale) = "voice-${language.language}"
    }
}
