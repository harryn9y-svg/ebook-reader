package com.ann.ebookreader.ui.reader

import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ann.ebookreader.pages.Sheets
import com.ann.ebookreader.ui.theme.LocalPageMuted
import kotlin.math.roundToInt

/**
 * The room around the page: the bars of the phone, its camera, and a line above and below for the chapter and
 * the page number. The same whether the menu is open or not, so the page stays as it is.
 */
class PageEdges(
    above: Dp,
    below: Dp,
    val sides: Dp,
    val isWide: Boolean,
    width: Dp,
    height: Dp,
    val hasLines: Boolean = true,
    val labelSp: Int = DEFAULT_LABEL_SP,
) {
    val lineHeight: Dp = (labelSp + 8).coerceAtLeast(20).dp
    val titleTop = above + if (isWide) 4.dp else 0.dp
    val numberBottom = below + if (isWide) 4.dp else 14.dp

    /** Both lines stay out of the page. */
    val top = if (hasLines) titleTop + lineHeight else above
    val bottom = if (hasLines) numberBottom + lineHeight else below

    /** The space for the page. */
    val width = width - sides * 2
    val height = height - top - bottom

    /** On a full screen, and with two pages beside each other, the paper that turns is the whole screen: nothing cuts it off at the lines. */
    fun turnsWhole(fullScreen: Boolean) = fullScreen || isWide

    val fitsTwo: Boolean get() = Sheets.fit(width.value, height.value)
    val padding get() = PaddingValues(start = sides, end = sides, top = top, bottom = bottom)

    companion object {
        const val DEFAULT_LABEL_SP = 10
    }
}

/** [bare] leaves the whole screen to the page, also where the camera is, and has no lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun pageEdges(fullScreen: Boolean, bare: Boolean = false, fontSize: Int = 12): PageEdges {
    val cutout = WindowInsets.displayCutout
    val insets = WindowInsets.systemBarsIgnoringVisibility.union(cutout)
    val direction = LocalLayoutDirection.current
    val screen = LocalWindowInfo.current.containerSize
    val labelSp = (fontSize - 3).coerceIn(10, 22)
    val lineHeight = (labelSp + 8).coerceAtLeast(20).dp
    return with(LocalDensity.current) {
        val isWide = screen.width > screen.height
        if (bare) return PageEdges(0.dp, 0.dp, 0.dp, isWide, screen.width.toDp(), screen.height.toDp(), hasLines = false, labelSp = labelSp)
        val cutoutTop = cutout.getTop(this).toDp()
        // Place the title row horizontally centered with the camera hole.
        val fullTop = ((cutoutTop - lineHeight) / 2 + 9.dp).coerceAtLeast(13.dp)
        PageEdges(
            above = if (fullScreen) fullTop else insets.getTop(this).toDp(),
            below = if (fullScreen) 0.dp else insets.getBottom(this).toDp(),
            // Alike on both sides, or the spine of two pages would not be in the middle.
            sides = if (fullScreen) 0.dp else maxOf(insets.getLeft(this, direction), insets.getRight(this, direction)).toDp(),
            isWide = isWide,
            width = screen.width.toDp(),
            height = screen.height.toDp(),
            labelSp = labelSp,
        )
    }
}

/** What stands above and below the page, from left to right: one of each, or one for each of two pages. */
data class PageLabels(val titles: List<String>, val numbers: List<String>, val splitTitles: Boolean = false)

@Composable
fun BoxScope.PageLines(edges: PageEdges, labels: PageLabels) {
    Line(labels.titles, edges, Modifier.align(Alignment.TopCenter).padding(start = edges.sides, end = edges.sides, top = edges.titleTop), split = labels.splitTitles)
    Line(labels.numbers, edges, Modifier.align(Alignment.BottomCenter).padding(start = edges.sides, end = edges.sides, bottom = edges.numberBottom))
}

@Composable
private fun Line(texts: List<String>, edges: PageEdges, modifier: Modifier, split: Boolean = false) {
    val style = lineStyle(edges)
    Row(modifier.fillMaxWidth().height(edges.lineHeight), verticalAlignment = Alignment.CenterVertically) {
        texts.forEachIndexed { i, text ->
            val splitPair = split && texts.size == 2
            val padding = when {
                splitPair && i == 0 -> Modifier.padding(start = SPLIT_EDGE, end = CAMERA_GAP)
                splitPair && i == 1 -> Modifier.padding(start = CAMERA_GAP, end = SPLIT_EDGE)
                else -> Modifier.padding(horizontal = LINE_MARGIN)
            }
            val align = when {
                splitPair && i == 0 -> TextAlign.Start
                splitPair && i == 1 -> TextAlign.End
                else -> TextAlign.Center
            }
            Text(
                text = text,
                modifier = Modifier.weight(1f).then(padding),
                style = style.copy(textAlign = align),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Slightly smaller and fainter than the book, so that the lines do not distract while reading. */
@Composable
private fun lineStyle(edges: PageEdges) = MaterialTheme.typography.labelSmall.copy(
    fontSize = edges.labelSp.sp,
    lineHeight = (edges.labelSp + 4).sp,
    color = LocalPageMuted.current.copy(alpha = 0.5f),
    textAlign = TextAlign.Center,
)

private val LINE_MARGIN = 28.dp
private val SPLIT_EDGE = 28.dp
private val CAMERA_GAP = 24.dp

/** The same lines as pictures, for paper that takes them along when it turns. Null [labels] have none. */
@Composable
fun printedLines(edges: PageEdges, labels: PageLabels?): List<Printed> {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = lineStyle(edges)
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    return remember(labels, style, density, screen, edges.sides, edges.titleTop, edges.numberBottom, edges.lineHeight) {
        if (labels == null || screen.width <= 0) return@remember emptyList()
        with(density) {
            val height = edges.lineHeight.roundToPx()
            listOf(
                Triple(labels.titles, edges.titleTop.roundToPx(), labels.splitTitles),
                Triple(labels.numbers, screen.height - edges.numberBottom.roundToPx() - height, false),
            ).map { (texts, top, split) ->
                val image = linePicture(texts, IntSize(screen.width, height), edges.sides.roundToPx(), measurer, style, split)
                Printed(image, Rect(Offset(0f, top.toFloat()), Size(image.width.toFloat(), image.height.toFloat())))
            }
        }
    }
}

private fun Density.linePicture(texts: List<String>, size: IntSize, sides: Int, measurer: TextMeasurer, style: TextStyle, split: Boolean = false): ImageBitmap {
    val image = ImageBitmap(size.width, size.height)
    val margin = LINE_MARGIN.roundToPx()
    val splitEdge = SPLIT_EDGE.roundToPx()
    val cameraGap = CAMERA_GAP.roundToPx()
    val each = (size.width - 2 * sides) / texts.size
    val splitPair = split && texts.size == 2
    CanvasDrawScope().draw(this, LayoutDirection.Ltr, Canvas(image), size.toSize()) {
        texts.forEachIndexed { i, text ->
            val startPad = if (splitPair) (if (i == 0) splitEdge else cameraGap) else margin
            val endPad = if (splitPair) (if (i == 0) cameraGap else splitEdge) else margin
            val width = (each - startPad - endPad).coerceAtLeast(1)
            val align = when {
                splitPair && i == 0 -> TextAlign.Start
                splitPair && i == 1 -> TextAlign.End
                else -> TextAlign.Center
            }
            val line = measurer.measure(text, style.copy(textAlign = align), TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints.fixedWidth(width))
            drawText(line, topLeft = Offset((sides + i * each + startPad).toFloat(), ((size.height - line.size.height) / 2f).roundToInt().toFloat()))
        }
    }
    return image
}

/** Where two pages meet, the paper bends into a shade. */
@Composable
fun BoxScope.Spine() {
    Box(Modifier.align(Alignment.Center).fillMaxHeight().width(SPINE * 2)) {
        Canvas(Modifier.matchParentSize()) { drawRect(BEND) }
    }
}

/** The same over a picture of the pages. */
fun DrawScope.drawSpine(alpha: Float = 1f) {
    val left = center.x - SPINE.toPx()
    val width = SPINE.toPx() * 2
    // A brush without ends would stretch over all that is drawn on, not over this part of it.
    drawRect(Brush.horizontalGradient(*BENT, startX = left, endX = left + width), Offset(left, 0f), Size(width, size.height), alpha = alpha)
}

/** The same as a picture for paper that turns, which can be as high as needed. [width] is that of the open book. */
@Composable
fun printedSpine(width: Int): (top: Float, bottom: Float) -> Printed {
    val density = LocalDensity.current
    return remember(width, density) {
        val image = ImageBitmap((with(density) { SPINE.toPx() } * 2).roundToInt().coerceAtLeast(1), 1)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), 1f)) { drawSpine() }
        val left = (width - image.width) / 2f
        { top, bottom -> Printed(image, Rect(left, top, left + image.width, bottom)) }
    }
}

private val SPINE = 34.dp
private val BENT = arrayOf(0f to Color(0x00141008), 0.5f to Color(0x21141008), 1f to Color(0x00141008))
private val BEND = Brush.horizontalGradient(*BENT)

/** Takes the status bar and the navigation bar off the screen while [hidden]. A swipe from the edge shows them for a moment. */
@Composable
fun SystemBars(hidden: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, hidden) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (hidden) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (hidden) controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** The app stays upright, only an open book turns with the phone, as far as the phone's own setting lets it. */
@Composable
fun TurnsWithPhone() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
        onDispose { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
}

/** A book found by searching would open below the keyboard, which then takes the touches meant for the page. */
@Composable
fun NoKeyboard() {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window) { WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime()) }
}
