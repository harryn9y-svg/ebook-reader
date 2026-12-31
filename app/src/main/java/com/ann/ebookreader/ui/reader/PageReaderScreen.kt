package com.ann.ebookreader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.R
import com.ann.ebookreader.VolumeKeys
import com.ann.ebookreader.pages.Crop
import com.ann.ebookreader.pages.PageReader
import com.ann.ebookreader.pages.PageReaderState
import com.ann.ebookreader.pages.PdfLock
import com.ann.ebookreader.pages.Sheets
import com.ann.ebookreader.reader.AutoRun
import com.ann.ebookreader.reader.PageJump
import com.ann.ebookreader.reader.Removals
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.TapAction
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.settings.PageSettingsSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun PageReaderRoute(reader: PageReader, settings: ReaderSettings, actions: BookSettingsActions, auto: AutoRun, keys: VolumeKeys, removals: Removals, next: NextVolume?, onBack: () -> Unit) {
    BackHandler(auto.phase != AutoRun.Phase.OFF, auto::stop)
    LaunchedEffect(reader, settings.crop) { reader.setCropped(settings.crop) }
    val state by reader.state.collectAsStateWithLifecycle()
    var barsVisible by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var shownContents by rememberSaveable { mutableStateOf<ContentsTab?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    // Told once, to those who just asked for it.
    var toldNothingToCut by remember { mutableStateOf(settings.crop) }
    LaunchedEffect(state.nothingToCut, showSettings) {
        if (state.nothingToCut && !showSettings && !toldNothingToCut) {
            toldNothingToCut = true
            notice = R.string.nothing_to_cut
        }
    }
    var showGoTo by remember { mutableStateOf(false) }
    var showWarm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val paged = settings.pagedComic
    val edges = pageEdges(settings.fullScreen, bare = settings.fullScreen && reader.isComic, fontSize = settings.fontSize)
    val hasBars = barsVisible || showGoTo || shownContents != null || showSettings || state.failed || state.lock != null
    SystemBars(hidden = settings.fullScreen && !hasBars)
    val pageWidth = with(LocalDensity.current) { edges.width.toPx() }
    // From the whole pages: cutting the margins must not change which ones lie beside each other.
    val sheets = remember(state.wholeRatios, paged, edges.fitsTwo) { Sheets(state.wholeRatios, two = paged && edges.fitsTwo) }
    // The place moves along when the way of reading changes.
    val before = remember(state.loading) { arrayOfNulls<PagePosition>(1) }
    val hasNext by rememberUpdatedState(next != null)
    var nextClosed by remember { mutableStateOf(false) }
    val position = remember(state.loading, paged, sheets) {
        val (index, offset) = before[0]?.takeIf { it.ready }?.place ?: PagePlace(state.firstPage, state.firstOffset)
        val new = if (paged) {
            TurnedPages(PagerState(sheets.of(index)) { sheets.size + if (hasNext) 1 else 0 }, sheets, index)
        } else {
            val height = pageWidth * (state.ratios.getOrNull(index) ?: 0f)
            ScrolledPages(LazyListState(index, (offset * height).toInt())) { reader.state.value.ratios }
        }
        new.also { before[0] = it }
    }
    // Changes far less often than the scroll position it is made from.
    val page by remember(position) { derivedStateOf { position.page } }
    val pages by remember(position) { derivedStateOf { position.pages } }
    val zoom = remember(position) { PageZoom(scope) { (position as? ScrolledPages)?.list?.dispatchRawDelta(it) ?: 0f } }
    val go = { place: PagePlace ->
        scope.launch {
            zoom.reset()
            position.go(place)
        }
    }
    val step = { forward: Boolean ->
        scope.launch {
            zoom.reset()
            position.step(forward, flipMillis(settings))
        }
    }
    val pace = settings.autoPace(text = false)
    AutoTurns(auto, pace) {
        val pager = (position as? TurnedPages)?.pager
        if (pager == null || pager.currentPage >= pager.pageCount - 1) return@AutoTurns false
        position.turn(true, flipMillis(settings))
        // The offer of the next volume waits for an answer.
        pager.currentPage < sheets.size
    }
    val speed by rememberUpdatedState(with(LocalDensity.current) { ((if (reader.isComic) COMIC_SPEED else PDF_SPEED) * pace.value).toPx() })
    LaunchedEffect(position, auto.isRunning) {
        val list = (position as? ScrolledPages)?.list
        if (list == null || !auto.isRunning) return@LaunchedEffect
        auto.drift({ speed }, isBusy = { list.isScrollInProgress }) { pixels ->
            list.canScrollForward.also { if (it) list.dispatchRawDelta(pixels.toFloat()) }
        }
    }
    VolumeTurns(keys, enabled = settings.volumeKeys && !hasBars && !state.loading && !auto.isPaused && !showWarm) { louder ->
        if (auto.isRunning) {
            actions.onAutoPace(louder)
            auto.tellPace()
        } else {
            scope.launch {
                zoom.reset()
                position.turn(!louder, flipMillis(settings))
            }
        }
    }
    // Where a visit to another page began, and where the last jump came from.
    var reading by remember { mutableStateOf<Visit?>(null) }
    var back by remember { mutableStateOf<Visit?>(null) }
    val jump = { page: Int ->
        val from = Visit(position.page, position.place)
        val isShown = page in position.pages
        scope.launch {
            go(PagePlace(page - 1)).join()
            back = from.takeIf { !isShown }
        }
    }
    val pageCount = state.ratios.size
    val failed = state.failed || (!state.loading && pageCount == 0)
    val isOpen = !failed && !state.loading
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val onAction: (TapAction) -> Unit = { action ->
            val chapter = when (action) {
                TapAction.NEXT_CHAPTER -> state.contents.nextStart(position.pages.last)
                TapAction.PREVIOUS_CHAPTER -> state.contents.previousStart(position.pages.first)
                else -> null
            }
            when (action) {
                TapAction.MENU -> barsVisible = !barsVisible
                TapAction.NEXT_PAGE, TapAction.PREVIOUS_PAGE -> scope.launch { position.turn(action == TapAction.NEXT_PAGE, flipMillis(settings)) }
                TapAction.BOOKMARK -> {
                    notice = if (state.bookmarks.any { it.page in position.pages }) R.string.bookmark_removed else R.string.bookmark_added
                    toggleBookmark(reader, state, position)
                }
                TapAction.FULL_SCREEN -> actions.onFullScreen()
                else -> if (chapter != null) go(PagePlace(chapter - 1))
            }
        }
        when {
            failed -> ReaderMessage(stringResource(if (state.lock == PdfLock.STAYS) R.string.error_password else R.string.error_corrupt))
            state.lock != null -> PasswordDialog(state.lock!!, onOpen = reader::unlock, onLeave = onBack)
            state.loading -> ReaderLoading()
            else -> Pages(reader, state, position, zoom, settings, edges, next.takeIf { paged || !nextClosed }, onCloseNext = {
                if (paged) scope.launch { position.turn(false, flipMillis(settings)) } else nextClosed = true
            }, onAction = onAction, onTap = { if (barsVisible || !auto.tap()) onAction(it) }, modifier = Modifier.watchAuto(auto))
        }
        // Not beside the page that offers the next volume, and not where the pages bring their own.
        if (isOpen && edges.hasLines && !turnWhole(position, settings, edges) && !(position is TurnedPages && position.pager.currentPage >= sheets.size)) {
            PageLines(edges, pageLabels(state, pages, settings.rightToLeft, settings.fullScreen))
        }
        if (showWarm) CloseByTouch { showWarm = false }
        if ((barsVisible && !showGoTo) || failed) {
            ReaderTopBar(state.title, onBack, Modifier.align(Alignment.TopCenter)) {
                if (isOpen) {
                    BookmarkAction(state.bookmarks.any { it.page in pages }, onClick = { toggleBookmark(reader, state, position) })
                    IconAction(R.drawable.ic_settings, R.string.settings, onClick = { showSettings = true })
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            notice?.let { Notice(it, onShown = { notice = null }) }
            if (shownContents == null) RemovedNotice(removals)
            val from = back
            if (from != null && !showGoTo) {
                LaunchedEffect(from) {
                    val target = position.page
                    snapshotFlow { position.page }.first { !PageJump.offersBack(target, it) }
                    // The next jump may be what led away from there.
                    if (back === from) back = null
                }
                BackToPage(
                    page = from.page,
                    onBack = {
                        back = null
                        go(from.place)
                    },
                    onDismiss = { back = null },
                    modifier = if (barsVisible || showWarm) Modifier else Modifier.padding(bottom = maxOf(edges.bottom, 24.dp)),
                )
            }
            AutoTip(auto, pace, Modifier.padding(bottom = maxOf(edges.bottom, 24.dp)))
            if (showWarm) WarmBar(settings, actions, onClose = { showWarm = false })
            if (auto.isPaused && !showWarm && !barsVisible && !showGoTo && isOpen) AutoBar(pace, auto.isIdle, actions.onAutoPace, auto::resume, auto::stop)
            if (barsVisible && !showGoTo && isOpen) {
                val back = MenuArrow(R.string.tap_previous_page, enabled = pages.first > 1) { step(false) }
                val on = MenuArrow(R.string.tap_next_page, enabled = pages.last < pageCount || (paged && next != null)) { step(true) }
                val fromRight = paged && settings.rightToLeft
                val hasToc = state.contents.entries.isNotEmpty()
                val hasSearch = state.search != null
                ReaderMenu(
                    title = if (pages.first < pages.last) stringResource(R.string.place_two, pages.first, pages.last, pageCount)
                    else stringResource(R.string.place, page.coerceIn(1, pageCount), pageCount),
                    place = null,
                    previous = if (fromRight) on else back,
                    next = if (fromRight) back else on,
                    isWide = edges.isWide,
                    progress = if (pageCount > 1) (page.coerceIn(1, pageCount) - 1f) / (pageCount - 1) else null,
                    pageSlider = if (pageCount > 1) PageSlider(page.coerceIn(1, pageCount), pageCount, fromRight = fromRight, onGo = { jump(it) }) else null,
                    items = buildList {
                        if (hasToc) add(MenuItem(R.drawable.ic_toc, R.string.toc) { shownContents = ContentsTab.TOC })
                        else add(MenuItem(R.drawable.ic_bookmark, R.string.bookmark_list) { shownContents = ContentsTab.BOOKMARKS })
                        if (hasSearch) add(MenuItem(R.drawable.ic_search, R.string.find) { shownContents = ContentsTab.FIND })
                        else if (paged) {
                            add(MenuItem(R.drawable.ic_right_to_left, R.string.right_to_left, isOn = settings.rightToLeft) {
                                actions.onChange(settings.copy(rightToLeft = !settings.rightToLeft))
                            })
                        }
                        add(nightItem(settings, actions))
                    },
                    moreItems = buildList {
                        add(warmItem(settings, actions) {
                            barsVisible = false
                            showWarm = true
                        })
                        add(autoItem(paged) {
                            barsVisible = false
                            auto.start()
                        })
                        add(fullScreenItem(settings, actions))
                        add(MenuItem(R.drawable.ic_go_to, R.string.go_to_page) {
                            val now = position.page.coerceIn(1, pageCount)
                            reading = Visit(now, position.place)
                            barsVisible = false
                            showGoTo = true
                        })
                        if (hasToc) add(MenuItem(R.drawable.ic_bookmark, R.string.bookmark_list) { shownContents = ContentsTab.BOOKMARKS })
                        if (hasSearch && paged) {
                            add(MenuItem(R.drawable.ic_right_to_left, R.string.right_to_left, isOn = settings.rightToLeft) {
                                actions.onChange(settings.copy(rightToLeft = !settings.rightToLeft))
                            })
                        }
                    },
                )
            }
        }
    }
    if (showSettings && pageCount > 0) {
        PageSettingsSheet(
            settings = settings,
            actions = actions,
            onDismiss = { showSettings = false },
        )
    }
    val thumbnails = remember(reader, state.wholeRatios) { Thumbnails(state.wholeRatios, reader::thumbnail) { page, width -> reader.load(page, width, Crop.NONE) } }
    shownContents?.takeIf { state.lock == null }?.let { tab ->
        val leave = { shownContents = null }
        ContentsScreen(
            first = tab,
            title = state.title,
            contents = state.contents,
            page = page,
            bookmarks = state.bookmarks,
            search = state.search,
            onOpenEntry = {
                leave()
                jump(it.chapter + 1)
            },
            onOpenBookmark = {
                leave()
                jump(it.page)
            },
            onRemoveBookmark = removals::removeBookmark,
            onSearch = reader::search,
            onOpenHit = {
                leave()
                jump(it.page)
            },
            onBack = leave,
            removals = removals,
            thumbnails = thumbnails,
        )
    }
    val start = reading
    if (showGoTo && start != null) {
        PagePicker(
            page = start.page,
            thumbnails = thumbnails,
            fromRight = settings.pagedComic && settings.rightToLeft,
            onCancel = { showGoTo = false },
            onGo = { target ->
                scope.launch {
                    position.go(PagePlace(target - 1))
                    reader.savePlace(target - 1, 0f, position.atEnd)
                    back = start.takeIf { it.page != target }
                    showGoTo = false
                }
            },
        )
    }
}

/** Of each step, per second. Pictures are taken in faster than text, and the text of a PDF is small. */
private val COMIC_SPEED = 12.dp
private val PDF_SPEED = 3.dp

/** Removes the bookmark of either page on screen, or marks the one being read. */
private fun toggleBookmark(reader: PageReader, state: PageReaderState, position: PagePosition) {
    val marked = state.bookmarks.filter { it.page in position.pages }
    if (marked.isEmpty()) reader.toggleBookmark(position.page - 1) else marked.forEach(reader::removeBookmark)
}

/** [page] is what the reader is told, from 1. */
private class Visit(val page: Int, val place: PagePlace)
