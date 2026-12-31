package com.ann.ebookreader.ui.reader

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.R
import com.ann.ebookreader.VolumeKeys
import com.ann.ebookreader.fonts.FontLibrary
import com.ann.ebookreader.pages.Sheets
import com.ann.ebookreader.reader.AutoRun
import com.ann.ebookreader.reader.BookPage
import com.ann.ebookreader.reader.PageTurner
import com.ann.ebookreader.reader.Removals
import com.ann.ebookreader.reader.TextReader
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.settings.TextSettingsSheet
import com.ann.ebookreader.ui.settings.fontOptions
import com.ann.ebookreader.ui.theme.LocalWarmLight
import com.ann.ebookreader.ui.theme.litBy

@Composable
fun TextReaderRoute(
    reader: TextReader,
    settings: ReaderSettings,
    actions: BookSettingsActions,
    fonts: FontLibrary,
    auto: AutoRun,
    keys: VolumeKeys,
    removals: Removals,
    onBack: () -> Unit,
) {
    val state by reader.state.collectAsStateWithLifecycle()
    var shownContents by rememberSaveable { mutableStateOf<ContentsTab?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showGoTo by remember { mutableStateOf(false) }
    var showWarm by remember { mutableStateOf(false) }
    var previewed by remember { mutableIntStateOf(0) }
    val listening = state.speaking || state.preparingSpeech
    val chosen = state.chosen
    BackHandler(auto.phase != AutoRun.Phase.OFF, auto::stop)
    BackHandler(chosen != null, reader::leaveHighlight)
    val paper = MaterialTheme.colorScheme.background
    val window = LocalActivity.current?.window
    val scope = rememberCoroutineScope()
    val edges = pageEdges(settings.fullScreen, fontSize = settings.fontSize)
    val hasBars = state.barsVisible || showGoTo || shownContents != null || showSettings || state.failed
    val pace = settings.autoPace(text = true)
    AutoTurns(auto, pace) { !reader.state.value.atEnd.also { if (!it) reader.turn(true) } }
    VolumeTurns(keys, enabled = settings.volumeKeys && !hasBars && !state.loading && !listening && chosen == null && !auto.isPaused && !showWarm) { louder ->
        if (auto.isRunning) {
            actions.onAutoPace(louder)
            auto.tellPace()
        } else {
            reader.turn(forward = !louder)
        }
    }
    SystemBars(hidden = settings.fullScreen && !hasBars)
    val hold = remember { Hold() }
    val turner = remember(reader, window) { PageTurner(reader, scope, window.takeIf { canCurl }, FLIP_EASING) }
    Box(Modifier.fillMaxSize().background(paper)) {
        when {
            state.failed -> ReaderMessage(stringResource(state.failure))
            state.loading -> ReaderLoading()
            else -> Box(
                Modifier
                    .fillMaxSize()
                    .watchAuto(auto)
                    .watchHolds(hold, settings.holds, onHold = reader::onHold)
                    .keepBottomEdge { at, size -> reader.onTap(at.x / size.width, at.y / size.height) }
                    .flipByHand(turner)
                    // The page takes its own taps. These are beside it.
                    .pointerInput(reader) { detectTapGestures { reader.onTap(it.x / size.width, it.y / size.height) } }
                    .padding(edges.padding)
                    .padding(top = margin(settings.marginTop, edges), bottom = margin(settings.marginBottom, edges)),
            ) {
                BookPage(reader, turner, paper, auto, drifts = auto.isRunning && !pace.isSeconds, speed = with(LocalDensity.current) { (TEXT_SPEED * pace.value).toPx() }, modifier = Modifier.fillMaxSize())
            }
        }
        val isOpen = !state.failed && !state.loading
        val twoPages = settings.pagedText && fitsTwo(settings, edges)
        if (isOpen && twoPages) Spine()
        val labels = if (isOpen) {
            val chapter = state.contents.titleAt(state.rightPage ?: state.page) ?: state.title
            val number = stringResource(R.string.page_of, state.page, state.pageCount)
            if (twoPages) {
                // Pages follow the amount of text, so both may lie in the same one.
                val right = state.rightPage?.takeIf { it != state.page }
                PageLabels(listOf(state.title, chapter), listOf(number, right?.let { stringResource(R.string.page_of, it, state.pageCount) }.orEmpty()))
            } else if (settings.fullScreen) {
                val chapterOnly = state.contents.titleAt(state.page)?.takeIf { it != state.title }.orEmpty()
                PageLabels(listOf(state.title, chapterOnly), listOf(number), splitTitles = true)
            } else {
                PageLabels(listOf(chapter), listOf(number))
            }
        } else {
            null
        }
        // The paper takes the lines along when it is the whole screen, else it turns between them.
        val whole = edges.turnsWhole(settings.fullScreen)
        if (whole) labels?.let { PageLines(edges, it) }
        FlipLayer(turner, edges, paper, labels.takeIf { whole })
        if (!whole) labels?.let { PageLines(edges, it) }
        HoldRing(hold)
        // While the book is read aloud its page takes no touches: they end here. The bars lie above.
        if (listening) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
        if (showWarm) CloseByTouch { showWarm = false }
        if ((state.barsVisible && !showGoTo) || state.failed) {
            ReaderTopBar(state.title, onBack, Modifier.align(Alignment.TopCenter)) {
                if (!state.failed && !state.loading) {
                    BookmarkAction(state.isMarked, reader::toggleBookmark)
                    IconAction(R.drawable.ic_settings, R.string.settings, onClick = { showSettings = true })
                }
            }
        }
        if (showGoTo) PreviewLabel(previewed, Modifier.align(Alignment.TopCenter))
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            state.notice?.let { Notice(it, onShown = reader::onNoticeShown) }
            if (shownContents == null) RemovedNotice(removals)
            // Above the page number.
            val aboveNumber = Modifier.padding(bottom = edges.bottom)
            val showBar = state.barsVisible && !state.failed && !state.loading
            val backPage = state.backPage
            if (backPage != null && !showGoTo && !listening) {
                BackToPage(
                    page = backPage.takeIf { it != state.page },
                    onBack = reader::goBack,
                    onDismiss = reader::dismissBack,
                    modifier = if (showBar || chosen != null || showWarm) Modifier else aboveNumber,
                )
            }
            AutoTip(auto, pace, aboveNumber)
            when {
                showGoTo -> Unit
                showWarm -> WarmBar(settings, actions, onClose = { showWarm = false })
                listening -> ListenBar(
                    preparing = state.preparingSpeech,
                    paused = state.paused,
                    rate = settings.rate,
                    sleep = SleepState(state.sleepTime, state.sleepSeconds, state.sleepOver),
                    actions = ListenActions(
                        onRate = { actions.onChange(settings.copy(rate = it)) },
                        onSkip = reader::skipSentence,
                        onPause = reader::pauseSpeaking,
                        onResume = reader::resumeSpeaking,
                        onStop = reader::stopSpeaking,
                        onSleepTime = reader::setSleepTime,
                    ),
                )
                chosen != null -> HighlightBar(chosen.color, onColor = { reader.recolor(chosen, it) }, onRemove = { reader.removeHighlight(chosen) })
                showBar -> {
                    val hasToc = state.contents.entries.isNotEmpty()
                    ReaderMenu(
                        title = state.contents.titleAt(state.rightPage ?: state.page) ?: state.title,
                        place = stringResource(R.string.place, state.page, state.pageCount),
                        previous = MenuArrow(R.string.tap_previous_chapter) { reader.goToChapter(false) },
                        next = MenuArrow(R.string.tap_next_chapter) { reader.goToChapter(true) },
                        isWide = edges.isWide,
                        progress = if (state.pageCount > 1) (state.page - 1f) / (state.pageCount - 1) else null,
                        pageSlider = if (state.pageCount > 1) PageSlider(state.page, state.pageCount, onGo = reader::goToPage) else null,
                        items = buildList {
                            if (hasToc) add(MenuItem(R.drawable.ic_toc, R.string.toc) { shownContents = ContentsTab.TOC })
                            else add(MenuItem(R.drawable.ic_bookmark, R.string.bookmark_list) { shownContents = ContentsTab.BOOKMARKS })
                            add(MenuItem(R.drawable.ic_search, R.string.find) { shownContents = ContentsTab.FIND })
                            add(MenuItem(R.drawable.ic_listen, R.string.speak, onClick = reader::toggleSpeaking))
                            add(nightItem(settings, actions))
                        },
                        moreItems = buildList {
                            add(warmItem(settings, actions) {
                                reader.hideBars()
                                showWarm = true
                            })
                            add(autoItem(pace.isSeconds, reader::startAuto))
                            add(fullScreenItem(settings, actions))
                            add(MenuItem(R.drawable.ic_go_to, R.string.go_to_page) {
                                previewed = state.page
                                showGoTo = true
                            })
                            if (hasToc) add(MenuItem(R.drawable.ic_bookmark, R.string.bookmark_list) { shownContents = ContentsTab.BOOKMARKS })
                        },
                    )
                }
                auto.isPaused -> AutoBar(pace, auto.isIdle, actions.onAutoPace, auto::resume, auto::stop)
            }
        }
    }

    shownContents?.let { tab ->
        val leave = { shownContents = null }
        ContentsScreen(
            first = tab,
            title = state.title,
            contents = state.contents,
            page = state.page,
            bookmarks = state.bookmarks,
            search = state.search,
            onOpenEntry = {
                leave()
                reader.openToc(it)
            },
            onOpenBookmark = {
                leave()
                reader.openPlace(it.place)
            },
            onRemoveBookmark = removals::removeBookmark,
            onSearch = reader::search,
            onOpenHit = {
                leave()
                reader.openPlace(it.place)
            },
            onBack = leave,
            removals = removals,
            highlights = HighlightList(
                all = state.highlights,
                onOpen = {
                    leave()
                    reader.openHighlight(it)
                },
                onRemove = reader::removeHighlight,
            ),
        )
    }
    if (showGoTo) {
        GoToSheet(
            page = state.page,
            pageCount = state.pageCount,
            onPreview = {
                previewed = it
                reader.previewPage(it)
            },
            onCancel = {
                showGoTo = false
                reader.endPreview()
            },
            onGo = {
                showGoTo = false
                reader.goToPage(it)
            },
        )
    }
    if (showSettings) {
        TextSettingsSheet(
            settings = settings,
            actions = actions,
            fonts = fontOptions(fonts),
            onDismiss = { showSettings = false },
        )
    }
    state.speechProblem?.let {
        SpeechProblemDialog(
            title = stringResource(R.string.voice_missing_title),
            text = stringResource(R.string.voice_missing_text),
            report = it,
            onDismiss = reader::dismissSpeechProblem,
        )
    }
}

/** On its side the phone is too low for more. */
private fun margin(wanted: Int, edges: PageEdges): Dp = if (edges.isWide) minOf(wanted, 12).dp else wanted.dp

/** What reader.js decides from the size of its page. */
private fun fitsTwo(settings: ReaderSettings, edges: PageEdges) =
    Sheets.fit(edges.width.value, (edges.height - margin(settings.marginTop, edges) - margin(settings.marginBottom, edges)).value)

@Composable
internal fun ReaderMessage(text: String) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Text(text, Modifier.padding(32.dp), color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
internal fun ReaderLoading() {
    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(strokeWidth = 1.5.dp) }
}

@Composable
internal fun SpeechProblemDialog(title: String, text: String, report: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.litBy(LocalWarmLight.current),
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                Text(report, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                // The voice list of Google's engine, its store page when missing, or the phone's own speech settings.
                listOf(
                    Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(GOOGLE_SPEECH),
                    Intent(Intent.ACTION_VIEW, "market://details?id=$GOOGLE_SPEECH".toUri()),
                    Intent("com.android.settings.TTS_SETTINGS"),
                ).any { runCatching { context.startActivity(it) }.isSuccess }
            }) { Text(stringResource(R.string.install_voice)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Of each step, per second: the fourth takes a little more than a second for a line of the usual size. */
private val TEXT_SPEED = 6.dp

private const val GOOGLE_SPEECH = "com.google.android.tts"
