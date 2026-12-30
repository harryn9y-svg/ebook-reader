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
class PageEdges(above: Dp, below: Dp, val sides: Dp, val isWide: Boolean, width: Dp, height: Dp, val hasLines: Boolean = true) {
    val titleTop = above + if (isWide) 4.dp else 0.dp
    val numberBottom = below + if (isWide) 4.dp else 14.dp

    /** Both lines stay out of the page. */
    val top = if (hasLines) titleTop + LINE else above
    val bottom = if (hasLines) numberBottom + LINE else below

    /** The space for the page. */
    val width = width - sides * 2
    val height = height - top - bottom

    /** On a full screen, and with two pages beside each other, the paper that turns is the whole screen: nothing cuts it off at the lines. */
    fun turnsWhole(fullScreen: Boolean) = fullScreen || isWide

    val fitsTwo: Boolean get() = Sheets.fit(width.value, height.value)
    val padding get() = PaddingValues(start = sides, end = sides, top = top, bottom = bottom)

    companion object {
        val LINE = 20.dp
    }
}

/** [bare] leaves the whole screen to the page, also where the camera is, and has no lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun pageEdges(fullScreen: Boolean, bare: Boolean = false): PageEdges {
    val camera = WindowInsets.displayCutout
    val insets = if (fullScreen) camera else WindowInsets.systemBarsIgnoringVisibility.union(camera)
    val direction = LocalLayoutDirection.current
    val screen = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        val isWide = screen.width > screen.height
        if (bare) return PageEdges(0.dp, 0.dp, 0.dp, isWide, screen.width.toDp(), screen.height.toDp(), hasLines = false)
        PageEdges(
            above = insets.getTop(this).toDp(),
            below = insets.getBottom(this).toDp(),
            // Alike on both sides, or the spine of two pages would not be in the middle.
            sides = maxOf(insets.getLeft(this, direction), insets.getRight(this, direction)).toDp(),
            isWide = isWide,
            width = screen.width.toDp(),
            height = screen.height.toDp(),
        )
    }
}

/** What stands above and below the page, from left to right: one of each, or one for each of two pages. */
data class PageLabels(val titles: List<String>, val numbers: List<String>)

@Composable
fun BoxScope.PageLines(edges: PageEdges, labels: PageLabels) {
    Line(labels.titles, Modifier.align(Alignment.TopCenter).padding(start = edges.sides, end = edges.sides, top = edges.titleTop))
    Line(labels.numbers, Modifier.align(Alignment.BottomCenter).padding(start = edges.sides, end = edges.sides, bottom = edges.numberBottom))
}

@Composable
private fun Line(texts: List<String>, modifier: Modifier) {
    Row(modifier.fillMaxWidth().height(PageEdges.LINE), verticalAlignment = Alignment.CenterVertically) {
        for (text in texts) {
            Text(
                text = text,
                modifier = Modifier.weight(1f).padding(horizontal = LINE_MARGIN),
                style = lineStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Smaller and fainter than the book, so that the lines do not ask to be read. */
@Composable
private fun lineStyle() = MaterialTheme.typography.labelSmall.copy(
    fontSize = 10.sp,
    color = LocalPageMuted.current.copy(alpha = 0.6f),
    textAlign = TextAlign.Center,
)

private val LINE_MARGIN = 24.dp

/** The same lines as pictures, for paper that takes them along when it turns. Null [labels] have none. */
@Composable
fun printedLines(edges: PageEdges, labels: PageLabels?): List<Printed> {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = lineStyle()
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    return remember(labels, style, density, screen, edges.sides, edges.titleTop, edges.numberBottom) {
        if (labels == null || screen.width <= 0) return@remember emptyList()
        with(density) {
            val height = PageEdges.LINE.roundToPx()
            listOf(
                labels.titles to edges.titleTop.roundToPx(),
                labels.numbers to screen.height - edges.numberBottom.roundToPx() - height,
            ).map { (texts, top) ->
                val image = linePicture(texts, IntSize(screen.width, height), edges.sides.roundToPx(), measurer, style)
                Printed(image, Rect(Offset(0f, top.toFloat()), Size(image.width.toFloat(), image.height.toFloat())))
            }
        }
    }
}

private fun Density.linePicture(texts: List<String>, size: IntSize, sides: Int, measurer: TextMeasurer, style: TextStyle): ImageBitmap {
    val image = ImageBitmap(size.width, size.height)
    val margin = LINE_MARGIN.roundToPx()
    val each = (size.width - 2 * sides) / texts.size
    val width = (each - 2 * margin).coerceAtLeast(1)
    CanvasDrawScope().draw(this, LayoutDirection.Ltr, Canvas(image), size.toSize()) {
        texts.forEachIndexed { i, text ->
            val line = measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints.fixedWidth(width))
            drawText(line, topLeft = Offset((sides + i * each + margin).toFloat(), ((size.height - line.size.height) / 2f).roundToInt().toFloat()))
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
