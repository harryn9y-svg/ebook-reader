package com.ann.ebookreader.ui.reader

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.pages.Crop
import com.ann.ebookreader.pages.PageReader
import com.ann.ebookreader.pages.PageReaderState
import com.ann.ebookreader.pages.Strip
import com.ann.ebookreader.settings.FlipSpring
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.TapAction
import com.ann.ebookreader.ui.theme.forms
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** The pages of a PDF or comic, scrolled or turned as [position] says, that two fingers or a double tap enlarge. */
@Composable
fun Pages(
    reader: PageReader,
    state: PageReaderState,
    position: PagePosition,
    zoom: PageZoom,
    settings: ReaderSettings,
    edges: PageEdges,
    next: NextVolume?,
    onCloseNext: () -> Unit,
    onAction: (TapAction) -> Unit,
    /** The same for a tap, which may also be meant for something else. */
    onTap: (TapAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val act by rememberUpdatedState(onTap)
    val taps by rememberUpdatedState(settings.taps.inDirection(position is TurnedPages && settings.rightToLeft))
    // Enlarged, every tap is for the menu: a finger there moves the page.
    val actionAt = { at: Offset, size: IntSize ->
        if (zoom.isZoomed) TapAction.MENU else taps.at(at.x / size.width, at.y / size.height)
    }
    val hold = remember { Hold() }
    val whole = turnWhole(position, settings, edges)
    // Enlarged, a finger often rests on the page.
    Box(
        modifier
            .fillMaxSize()
            .watchHolds(hold, settings.holds, enabled = !zoom.isZoomed, onHold = onAction)
            .keepBottomEdge { at, size -> act(actionAt(at, size)) },
    ) {
        // Beside the pages, where the chapter and the number stand.
        Box(Modifier.fillMaxSize().pointerInput(position, zoom) { detectTapGestures { act(actionAt(it, size)) } })
        Box(
            Modifier
                .fillMaxSize()
                .padding(if (whole) PaddingValues() else edges.padding)
                .clipToBounds()
                .pointerInput(zoom) { with(zoom) { watchFingers() } }
                .pointerInput(position, zoom) {
                    with(zoom) {
                        watchTaps(
                            // Pages turn at once. What scrolls waits, so that a double tap enlarges it everywhere.
                            onTap = { at ->
                                val action = actionAt(at, size)
                                val now = position is TurnedPages && action != TapAction.MENU && action != TapAction.NOTHING
                                if (now) act(action)
                                now
                            },
                            onSingleTap = { act(actionAt(it, size)) },
                        )
                    }
                }
                // Screen readers have no tap of their own to give.
                .semantics {
                    onClick {
                        act(TapAction.MENU)
                        true
                    }
                },
        ) {
            val enlarged = Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            }
            when (position) {
                is ScrolledPages -> Scrolled(reader, state, position, zoom, settings.pageGap, next, onCloseNext, enlarged)
                is TurnedPages -> Turned(reader, state, position, zoom, settings, edges.takeIf { whole }, next, onCloseNext, enlarged)
            }
            ZoomLevel(zoom, Modifier.align(Alignment.BottomCenter))
        }
        HoldRing(hold)
    }
    DisposableEffect(reader, position) {
        // Left in the middle of a scroll.
        onDispose {
            save(reader, position)
            reader.moving.value = false
        }
    }
    LaunchedEffect(reader, position) {
        snapshotFlow { position.moving }.collect { reader.moving.value = it }
    }
    LaunchedEffect(reader, position) {
        snapshotFlow { position.place }.collectLatest {
            delay(300)
            save(reader, position)
        }
    }
}

/** Whether the paper that turns is the whole screen, with the lines and the room around the page. */
fun turnWhole(position: PagePosition, settings: ReaderSettings, edges: PageEdges) = edges.turnsWhole(settings.fullScreen) && position is TurnedPages

/** The lines around [pages], which count from 1. */
@Composable
fun pageLabels(state: PageReaderState, pages: IntRange, rightToLeft: Boolean, fullScreen: Boolean = false): PageLabels {
    val chapter = state.contents.titleAt(pages.first)
    val title = chapter ?: state.title
    val numbers = pages.map { stringResource(R.string.page_of, it, state.ratios.size) }
    if (numbers.size == 1 && fullScreen) {
        val chapterOnly = chapter?.takeIf { it != state.title }.orEmpty()
        return PageLabels(listOf(state.title, chapterOnly), numbers, splitTitles = true)
    }
    // The title is over the page that is read first.
    val titles = if (numbers.size > 1) listOf(title, "") else listOf(title)
    return if (rightToLeft) PageLabels(titles.reversed(), numbers.reversed()) else PageLabels(titles, numbers)
}

private fun save(reader: PageReader, position: PagePosition) {
    if (!position.ready) return
    val place = position.place
    reader.savePlace(place.index, place.offset, position.atEnd)
}

@Composable
private fun Scrolled(
    reader: PageReader,
    state: PageReaderState,
    position: ScrolledPages,
    zoom: PageZoom,
    gap: Int,
    next: NextVolume?,
    onCloseNext: () -> Unit,
    modifier: Modifier,
) {
    val ratios = state.ratios
    val laidOut = remember(position) { arrayOf(ratios) }
    SideEffect {
        // The page at the top gets another height when its margins go: what is read stays where it is.
        val first = position.list.firstVisibleItemIndex
        val before = laidOut[0].getOrNull(first)
        val now = ratios.getOrNull(first)
        if (before != null && now != null && before != now) {
            position.list.requestScrollToItem(first, (position.list.firstVisibleItemScrollOffset * now / before).roundToInt())
        }
        laidOut[0] = ratios
    }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val sharp = isSharp(zoom)
        LaunchedEffect(position, width) {
            snapshotFlow { position.list.firstVisibleItemIndex }.collect { reader.onPageShown(it, width) }
        }
        LazyColumn(state = position.list, verticalArrangement = Arrangement.spacedBy(gap.dp), modifier = Modifier.fillMaxSize()) {
            items(ratios.size, key = { it }) { page ->
                val drawn = if (sharp) width * 2 else width
                val crop = state.crops.getOrElse(page) { Crop.NONE }
                val shape = Modifier.fillMaxWidth().aspectRatio(1f / ratios[page].coerceIn(0.01f, 100f))
                val strip = reader.strip(ratios[page], width)
                if (strip == null) PageItem(reader, page, drawn, crop, shape) else StripItem(reader, page, drawn, crop, strip, position.list, shape)
            }
            if (next != null) item(key = "next") { NextVolumeBelow(state.title, next, onCloseNext) }
        }
    }
}

/** With [edges] each sheet is the whole screen and leaves that room around its pages itself. */
@Composable
private fun Turned(
    reader: PageReader,
    state: PageReaderState,
    position: TurnedPages,
    zoom: PageZoom,
    settings: ReaderSettings,
    edges: PageEdges?,
    next: NextVolume?,
    onCloseNext: () -> Unit,
    modifier: Modifier,
) {
    val sheets = position.sheets
    BoxWithConstraints(modifier) {
        val padding = edges?.padding ?: PaddingValues()
        val room = with(LocalDensity.current) {
            val side = (edges?.sides ?: 0.dp).roundToPx()
            val top = (edges?.top ?: 0.dp).roundToPx()
            val bottom = (edges?.bottom ?: 0.dp).roundToPx()
            IntRect(side, top, (constraints.maxWidth - side).coerceAtLeast(side + 1), (constraints.maxHeight - bottom).coerceAtLeast(top + 1))
        }
        val sharp = isSharp(zoom)
        val pager = position.pager
        val flip = flipMillis(settings)
        val background = MaterialTheme.colorScheme.background
        // The paper on its way over shows the pages of two sheets, bent.
        val printed = remember(position) { mutableStateMapOf<Int, List<Printed>>() }
        val spine = printedSpine(constraints.maxWidth)
        val shades = remember(spine, constraints.maxHeight) { listOf(spine(0f, constraints.maxHeight.toFloat())) }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            flingBehavior = if (flip == 0) {
                PagerDefaults.flingBehavior(pager)
            } else {
                PagerDefaults.flingBehavior(pager, snapAnimationSpec = spring(stiffness = FlipSpring.stiffness(flip), visibilityThreshold = 1f))
            },
            // The next page is ready before it is turned to.
            beyondViewportPageCount = 1,
            pageSpacing = if (flip == 0) settings.pageGap.dp else 0.dp,
            reverseLayout = settings.rightToLeft,
            userScrollEnabled = settings.swipe,
            key = { it },
        ) { sheet ->
            val paper = (if (flip == 0) Modifier else Modifier.flips(pager, sheet, printed, background, { if (sheets.pagesOn(it) > 1) shades else emptyList() }, sheets.two, settings.rightToLeft)).fillMaxSize()
            if (sheet >= sheets.size) {
                if (next != null) {
                    if (sheets.two) {
                        Box(paper.padding(padding).verticalScroll(rememberScrollState()), Alignment.Center) {
                            NextVolumeBelow(state.title, next, onCloseNext, Modifier.widthIn(max = 480.dp))
                        }
                    } else {
                        NextVolumePage(state.title, next, onCloseNext, paper.padding(padding))
                    }
                }
                return@HorizontalPager
            }
            val pages = sheets[sheet].toList().let { if (settings.rightToLeft) it.reversed() else it }
            val sizes = pages.map { settings.ratio.size(room.width / pages.size, room.height, state.ratios[it]) }
            val shown = remember(sheet, pages) { mutableStateListOf<Picture?>().apply { pages.forEach { _ -> add(null) } } }
            val labels = if (edges?.hasLines == true) pageLabels(state, sheets[sheet].let { it.first + 1..it.last + 1 }, settings.rightToLeft, settings.fullScreen) else null
            val lines = if (edges == null || flip == 0) emptyList() else printedLines(edges, labels)
            LaunchedEffect(sheet, sizes, room, shown, lines) {
                snapshotFlow { shown.toList() }.collect { pictures ->
                    var left = room.left + (room.width - sizes.sumOf { it.first }) / 2f
                    printed[sheet] = sizes.zip(pictures).mapNotNull { (size, picture) ->
                        val (width, height) = size
                        val at = Rect(Offset(left, room.top + (room.height - height) / 2f), Size(width.toFloat(), height.toFloat()))
                        left += width
                        picture?.let { Printed(it.image, at) }
                    } + lines
                }
            }
            DisposableEffect(sheet) { onDispose { printed.remove(sheet) } }
            Box(paper, Alignment.Center) {
                Row(Modifier.fillMaxSize().padding(padding), Arrangement.Center, Alignment.CenterVertically) {
                    pages.forEachIndexed { i, page ->
                        val (width, height) = sizes[i]
                        PageItem(
                            reader = reader,
                            page = page,
                            width = if (sharp && sheet == pager.currentPage) width * 2 else width,
                            crop = state.crops.getOrElse(page) { Crop.NONE },
                            modifier = with(LocalDensity.current) { Modifier.size(width.toDp(), height.toDp()) },
                            onShown = { shown[i] = it },
                            // The pages after the next ones are prepared once the paper lies still.
                            untilNeeded = {
                                snapshotFlow { !pager.isScrollInProgress || sheet == pager.currentPage || sheet == pager.targetPage }.first { it }
                            },
                        )
                    }
                }
                if (pages.size > 1) Spine()
                if (edges != null && labels != null) PageLines(edges, labels)
            }
        }
    }
}

/** The pager still slides its pages, which is what a finger moves; here they stay where they are and turn like paper. */
private fun Modifier.flips(pager: PagerState, page: Int, printed: Map<Int, List<Printed>>, paper: Color, shade: (Int) -> List<Printed>, isOpenBook: Boolean, rightToLeft: Boolean): Modifier {
    // How far this page is turned over, or below 0 how far the one before it still has to go.
    fun turned() = pager.currentPage - page + pager.currentPageOffsetFraction
    return this
        .graphicsLayer {
            val turned = turned()
            // The others stay beside the screen, where they get no touches.
            if (abs(turned) < 1) {
                // Whole pixels, or the picture would tremble.
                translationX = (size.width * if (rightToLeft) -turned else turned).roundToInt().toFloat()
            }
        }
        .drawWithContent {
            val turned = turned()
            val content: DrawScope.() -> Unit = { this@drawWithContent.drawContent() }
            when {
                turned == 0f -> drawContent()
                // Beside the screen.
                abs(turned) >= 1 -> Unit
                turned > 0 -> drawFlat(PageCurl(size.width, size.height, turned, isOpenBook), rightToLeft, content)
                else -> {
                    val curl = PageCurl(size.width, size.height, 1 + turned, isOpenBook)
                    drawUncovered(curl, rightToLeft, content)
                    // Drawn by the later page, which lies over the one before.
                    drawLeaf(
                        curl = curl,
                        paper = paper,
                        front = Side(printed[page - 1].orEmpty(), shade(page - 1)),
                        nextLeft = if (isOpenBook) Side(printed[page].orEmpty(), shade(page)) else null,
                        mirrored = rightToLeft,
                    )
                }
            }
        }
}

/** 0 when pages change without paper: also when the phone's settings switch animations off. */
fun flipMillis(settings: ReaderSettings): Int = if (canCurl && ValueAnimator.areAnimatorsEnabled()) settings.flipComic.millis else 0

/** Enlarged pages are drawn again with more detail, once the fingers rest. */
@Composable
private fun isSharp(zoom: PageZoom): Boolean {
    var sharp by remember(zoom) { mutableStateOf(false) }
    LaunchedEffect(zoom) {
        snapshotFlow { (zoom.scale > 1.3f) to zoom.changing }.collectLatest { (enlarged, changing) ->
            if (!enlarged) {
                sharp = false
            } else if (!changing) {
                delay(150)
                sharp = true
            }
        }
    }
    return sharp
}

@Composable
private fun PageItem(
    reader: PageReader,
    page: Int,
    width: Int,
    crop: Crop,
    modifier: Modifier,
    onShown: (Picture?) -> Unit = {},
    untilNeeded: suspend () -> Unit = {},
) {
    // The picture for another width or with its margins stays until the new one is ready.
    val picture by produceState(reader.cached(page, width, crop)?.let { Picture(it, crop) }, page, width, crop) {
        val bitmap = reader.cached(page, width, crop) ?: run {
            untilNeeded()
            reader.load(page, width, crop)
        }
        if (bitmap != null) value = Picture(bitmap, crop)
    }
    val tell by rememberUpdatedState(onShown)
    LaunchedEffect(picture) { tell(picture) }
    // One that comes late appears softly instead of flashing up.
    val hasPicture = picture != null
    val seen = remember { Animatable(if (hasPicture) 1f else 0f) }
    LaunchedEffect(hasPicture) { if (hasPicture) seen.animateTo(1f, tween(APPEARING)) }
    val empty = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(modifier) {
        if (seen.value < 1) drawRect(empty)
        val shown = picture ?: return@Canvas
        // The space has the new shape already: of the picture before only the part that belongs there is shown.
        val cut = crop.within(shown.crop) ?: Crop.NONE
        val image = shown.image
        drawImage(
            image = image,
            srcOffset = IntOffset((image.width * cut.left).roundToInt(), (image.height * cut.top).roundToInt()),
            srcSize = IntSize((image.width * cut.width).roundToInt().coerceAtLeast(1), (image.height * cut.height).roundToInt().coerceAtLeast(1)),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            alpha = seen.value,
        )
    }
}

/** A long page, of which only the parts near the screen are in memory. */
@Composable
private fun StripItem(reader: PageReader, page: Int, width: Int, crop: Crop, strip: Strip, list: LazyListState, modifier: Modifier) {
    var hasParts by remember(page) { mutableStateOf(reader.knownParts(page)) }
    LaunchedEffect(page) { hasParts = reader.findParts(page) }
    if (hasParts == false) {
        PageItem(reader, page, width, crop, modifier)
        return
    }
    val near by remember(page, strip, list) { derivedStateOf { partsNear(list, page, strip) } }
    val shown = remember(page) { mutableStateMapOf<Int, Part>() }
    LaunchedEffect(page, width, crop, strip, hasParts) {
        if (hasParts != true) return@LaunchedEffect
        snapshotFlow { near }.collectLatest { range ->
            for (part in range) {
                val now = shown[part]
                if (now != null && now.width == width && now.crop == crop && now.strip == strip) continue
                val bitmap = reader.cachedPart(page, width, crop, strip, part) ?: reader.loadPart(page, width, crop, strip, part)
                if (bitmap == null) {
                    // Then it is shown as a whole.
                    hasParts = reader.knownParts(page)
                    continue
                }
                shown[part] = Part(bitmap.asImageBitmap(), width, crop, strip, part)
            }
            // Those of another shape or crop stay until all of the new ones are there.
            shown.keys.filter { it !in range }.forEach(shown::remove)
        }
    }
    val empty = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(modifier.clipToBounds()) {
        drawRect(empty)
        for (part in shown.values) {
            // From the place in the whole page to the one in what is shown of it now.
            fun x(at: Float) = ((at - crop.left) / crop.width * size.width).roundToInt()
            fun y(i: Int) = (((part.crop.top + part.crop.height * i / part.strip.count) - crop.top) / crop.height * size.height).roundToInt()
            val from = IntOffset(x(part.crop.left), y(part.index))
            val to = IntOffset(x(1 - part.crop.right), y(part.index + 1))
            drawImage(part.image, dstOffset = from, dstSize = IntSize((to.x - from.x).coerceAtLeast(1), (to.y - from.y).coerceAtLeast(1)))
        }
    }
}

private class Part(val image: ImageBitmap, val width: Int, val crop: Crop, val strip: Strip, val index: Int)

/** The parts on screen and a little around it, more of it below, where the reading goes. */
private fun partsNear(list: LazyListState, page: Int, strip: Strip): IntRange {
    val info = list.layoutInfo
    val height = info.viewportEndOffset - info.viewportStartOffset
    val item = info.visibleItemsInfo.firstOrNull { it.index == page }
    val near = item?.let { strip.between(info.viewportStartOffset - height * 0.25f - it.offset, info.viewportEndOffset + height * 0.75f - it.offset, it.size.toFloat()) }
    // Prepared by the list before it comes on screen.
    return near ?: if (page < list.firstVisibleItemIndex) strip.count - 1..strip.count - 1 else 0..0
}

/** A page drawn without [crop]. */
private class Picture(bitmap: Bitmap, val crop: Crop) {
    val image = bitmap.asImageBitmap()
}

private const val APPEARING = 140

/** Shown while the scale changes and a moment longer. */
@Composable
private fun ZoomLevel(zoom: PageZoom, modifier: Modifier) {
    var visible by remember(zoom) { mutableStateOf(false) }
    LaunchedEffect(zoom) {
        snapshotFlow { zoom.changing }.collectLatest { changing ->
            if (changing) {
                visible = true
            } else {
                delay(800)
                visible = false
            }
        }
    }
    if (!visible) return
    val scheme = MaterialTheme.colorScheme
    Text(
        text = stringResource(R.string.zoom, "%.1f".format(Locale.ROOT, zoom.scale).removeSuffix(".0")),
        modifier = modifier
            .padding(bottom = 28.dp)
            .background(scheme.onSurface, forms.button)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        color = scheme.surface,
        fontSize = 14.sp,
    )
}
