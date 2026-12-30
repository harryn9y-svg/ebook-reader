package com.ann.ebookreader.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.settings.AppLook
import kotlin.math.roundToInt

/** The shapes of a look, as [Accents] are its colors. */
class Forms(
    val card: Shape,
    /** The numbers of books. */
    val tile: Shape,
    /** What comes up from the lower edge. */
    val sheet: Shape,
    /** The menu at the right edge. */
    val side: Shape,
    val button: Shape,
    /** Something to write in on the block, and the bar that leads back into a book. */
    val field: Shape,
    val goOn: Shape,
    /** One of a few words, where the chosen one is filled. */
    val chip: Shape,
    val segment: Shape,
    val segments: Shape,
    /** Small round things. */
    val dot: Shape,
    val cover: Shape,
    val label: Shape,
    /** Lists of numbers and other menus. */
    val menu: Shape,
    val bar: Shape,
    val barHeight: Dp,
    /** How thick outlines are. */
    val line: Dp,
    /** Free at the top of a sheet for the cuts of its edge, and below a header. */
    val cut: Dp = 0.dp,
) {
    companion object {
        fun of(look: AppLook): Forms = when (look) {
            AppLook.SOFT -> SOFT
            AppLook.LAMP -> LAMP
            AppLook.WOOD -> WOOD
        }
    }
}

private fun top(corner: Dp) = RoundedCornerShape(topStart = corner, topEnd = corner)
private fun start(corner: Dp) = RoundedCornerShape(topStart = corner, bottomStart = corner)

private val SOFT = Forms(
    card = RoundedCornerShape(24.dp),
    tile = RoundedCornerShape(26.dp),
    sheet = top(32.dp),
    side = start(32.dp),
    button = RoundedCornerShape(24.dp),
    field = RoundedCornerShape(24.dp),
    goOn = RoundedCornerShape(28.dp),
    chip = RoundedCornerShape(22.dp),
    segment = RoundedCornerShape(18.dp),
    segments = RoundedCornerShape(22.dp),
    dot = CircleShape,
    cover = RoundedCornerShape(12.dp),
    label = RoundedCornerShape(12.dp),
    menu = RoundedCornerShape(20.dp),
    bar = CircleShape,
    barHeight = 8.dp,
    line = 1.dp,
)

private val LAMP = Forms(
    card = RoundedCornerShape(10.dp),
    tile = RectangleShape,
    sheet = top(20.dp),
    side = start(20.dp),
    button = RoundedCornerShape(10.dp),
    field = RoundedCornerShape(10.dp),
    goOn = RoundedCornerShape(10.dp),
    chip = RoundedCornerShape(8.dp),
    segment = RoundedCornerShape(6.dp),
    segments = RoundedCornerShape(9.dp),
    dot = CircleShape,
    cover = RoundedCornerShape(4.dp),
    label = RoundedCornerShape(4.dp),
    menu = RoundedCornerShape(10.dp),
    bar = CircleShape,
    barHeight = 3.dp,
    line = 1.dp,
)

private val WOOD = Forms(
    card = RectangleShape,
    tile = RectangleShape,
    sheet = CutTop,
    side = RectangleShape,
    button = RectangleShape,
    field = RectangleShape,
    goOn = RectangleShape,
    chip = RectangleShape,
    segment = RectangleShape,
    segments = RectangleShape,
    dot = RectangleShape,
    cover = RoundedCornerShape(3.dp),
    label = RectangleShape,
    menu = RectangleShape,
    bar = RectangleShape,
    barHeight = 11.dp,
    line = 2.5.dp,
    cut = 11.dp,
)

internal val LocalForms = staticCompositionLocalOf { WOOD }

val forms: Forms
    @Composable @ReadOnlyComposable
    get() = LocalForms.current

/** What stands out with an outline in the looks that draw them, and without one in the others. */
val outline: BorderStroke?
    @Composable @ReadOnlyComposable
    get() = if (accents.look == AppLook.WOOD) BorderStroke(forms.line, accents.line) else null

private val CUT_WIDTH = 26.dp
private val CUT_HEIGHT = 11.dp

/** Round cuts side by side from the left to the right end at [y], [height] high. The path goes on from where it is. */
private fun Path.cuts(width: Float, y: Float, height: Float, cut: Float) {
    val count = (width / cut).roundToInt().coerceAtLeast(1)
    val each = width / count
    for (i in 0 until count) {
        val oval = Rect(i * each, y - height, (i + 1) * each, y + height)
        arcTo(oval, 180f, 180f, forceMoveTo = false)
    }
}

/** A sheet whose upper edge is cut into arches. */
private object CutTop : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        Outline.Generic(
            Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, CUT_HEIGHT.toPx())
                cuts(size.width, CUT_HEIGHT.toPx(), CUT_HEIGHT.toPx(), CUT_WIDTH.toPx())
                lineTo(size.width, size.height)
                close()
            },
        )
    }
}

/** The line along the upper edge of a sheet, in the looks that have one. Goes on what fills the sheet. */
@Composable
fun Modifier.sheetEdge(): Modifier {
    if (accents.look != AppLook.WOOD) return this
    val color = accents.line
    val line = forms.line
    return drawWithContent {
        drawContent()
        val half = line.toPx() / 2
        val path = Path().apply {
            moveTo(0f, CUT_HEIGHT.toPx())
            cuts(size.width, CUT_HEIGHT.toPx(), CUT_HEIGHT.toPx() - half, CUT_WIDTH.toPx())
        }
        drawPath(path, color, style = Stroke(line.toPx()))
    }
}

/** The colored top of a screen. In the wood look its lower edge hangs over what comes below, by [Forms.cut]. */
@Composable
fun Modifier.block(edge: Boolean = true, light: Boolean = false): Modifier {
    val colors = accents
    val line = forms.line
    return when (colors.look) {
        AppLook.SOFT -> this
        AppLook.LAMP -> background(colors.block).clipToBounds().drawBehind {
            if (light) colors.light?.let { (outer, inner) -> drawLight(outer, inner) }
            if (edge && colors.dark) drawRect(colors.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
        }
        AppLook.WOOD -> drawBehind {
            drawRect(colors.block)
            if (edge) drawHanging(colors.block, colors.line, line)
        }
    }
}

/** A lamp above the upper edge at the left. */
private fun DrawScope.drawLight(outer: Color, inner: Color) {
    fun cone(vararg points: Pair<Int, Int>) = Path().apply {
        points.forEachIndexed { i, (x, y) ->
            // The lower corners are at any depth.
            val px = x.dp.toPx()
            val py = y / 340f * maxOf(size.height, 340.dp.toPx())
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    drawPath(cone(84 to 0, -70 to 340, 300 to 340, 136 to 0), outer)
    drawPath(cone(96 to 0, 10 to 340, 222 to 340, 124 to 0), inner)
}

private fun DrawScope.drawHanging(fill: Color, ink: Color, line: Dp) {
    val height = CUT_HEIGHT.toPx()
    val count = (size.width / CUT_WIDTH.toPx()).roundToInt().coerceAtLeast(1)
    val each = size.width / count
    // Covers the hairline that rounding could leave between the block and its edge.
    val top = size.height - 1f
    for (i in 0 until count) {
        val oval = Rect(i * each, top - height, (i + 1) * each, top + height)
        val arch = Path().apply { arcTo(oval, 180f, -180f, forceMoveTo = true) }
        drawPath(arch, fill)
        drawPath(arch, ink, style = Stroke(line.toPx()))
    }
}
