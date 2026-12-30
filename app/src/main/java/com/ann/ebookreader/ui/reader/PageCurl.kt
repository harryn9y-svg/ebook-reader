package com.ann.ebookreader.ui.reader

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Moves smoothly from the first frame and settles gently like paper. */
val FLIP_EASING = CubicBezierEasing(0.25f, 0.25f, 0.25f, 1f)

/**
 * A leaf of paper on its way over, seen from above and bound at its left side: a single page at the edge of the screen,
 * or in an open book at the spine in the middle. It rolls over a cylinder that moves from the right edge to there and
 * comes down on its back. Left of the cylinder it still lies flat, and right of it the next page is seen.
 */
class PageCurl(private val width: Float, private val height: Float, turned: Float, isOpenBook: Boolean) {

    private val length = if (isOpenBook) width / 2 else width

    /** Where the leaf is bound. */
    val bound = width - length

    /** How far the leaf is from lying on the other side: 0 there. */
    val lifted: Float = if (isOpenBook) flattened(turned) else 1f

    /** Of the cylinder. In an open book it grows flat at the spine, while a single page leaves the screen as it is. */
    private val radius = length * ROUND * lifted

    /** Where the leaf leaves the ground, half way down the page. */
    private val start = Offset(width - (if (isOpenBook) length else length + radius) * turned, height / 2)

    /** The lower end is ahead at first and behind later, as under a hand that moves in an arc. */
    private val slope = LEAN * sin(2 * PI.toFloat() * turned)
    private val norm = sqrt(1 + slope * slope)

    /** Across the cylinder. */
    private val across = Offset(1 / norm, slope / norm)

    /** The line at which the leaf leaves the ground, at the top and at the bottom of the page. */
    val top = lineAt(0f)
    val bottom = lineAt(height)

    /** Points on that line, at the outermost edge of the cylinder, and as far on the other side of it. */
    val ground get() = start
    val rim = start + across * radius
    val behind = start - across * radius

    private fun lineAt(y: Float) = start.x - slope * (y - height / 2)

    /** Where a point of the flat leaf is now. */
    fun over(x: Float, y: Float): Offset {
        val along = (x - lineAt(y)) / norm
        val at = Offset(x, y) + across * (rolled(along) - along)
        // Nearer to the eye it looks larger. The eye is above the lower end, where the hand is.
        return Offset(at.x, height + (at.y - height) * (1 + NEARER * raised(along) / length))
    }

    /** How high paper is above the ground that lies [along] behind the line. */
    private fun raised(along: Float): Float = when {
        along <= 0 -> 0f
        along < PI.toFloat() * radius -> radius * (1 - cos(along / radius))
        else -> 2 * radius
    }

    /** How far from the line paper is that lies [along] behind it. */
    private fun rolled(along: Float): Float = when {
        along <= 0 -> along
        along < PI.toFloat() * radius -> radius * sin(along / radius)
        else -> PI.toFloat() * radius - along
    }

    /** What is seen of the front beyond the line, as far as [area] of the leaf goes. It begins [overlap] pixels before the line, or that would be seen. */
    fun front(area: Rect = leaf, overlap: Float = 2f): Mesh =
        mesh(area, FloatArray(FINE + 1) { if (it == 0) -overlap else QUARTER * radius * it / FINE })

    /** What is seen of the back. */
    fun back(area: Rect = leaf): Mesh =
        mesh(area, FloatArray(FINE + 2) { if (it <= FINE) QUARTER * radius * (1 + it.toFloat() / FINE) else 2 * (width + height) })

    val leaf get() = Rect(Offset(bound, 0f), Size(length, height))

    /** A net over the leaf with columns at [distances] behind the line. */
    private fun mesh(area: Rect, distances: FloatArray): Mesh {
        val columns = distances.size
        val places = FloatArray(columns * (ROWS + 1) * 2)
        val paper = FloatArray(places.size)
        var i = 0
        for (row in 0..ROWS) {
            val y = area.top + area.height * row / ROWS
            val line = lineAt(y)
            for (distance in distances) {
                val x = (line + distance * norm).coerceIn(area.left, area.right)
                val place = over(x, y)
                paper[i] = x
                paper[i + 1] = y
                places[i++] = place.x
                places[i++] = place.y
            }
        }
        return Mesh(places, paper, columns, ROWS + 1)
    }

    /** [places] are the points of a net on the screen and [paper] the same ones on the flat leaf, row by row. */
    class Mesh(val places: FloatArray, val paper: FloatArray, val columns: Int, val rows: Int) {

        val isEmpty: Boolean get() = (0 until rows).all { paper[it * columns * 2] >= paper[(it * columns + columns - 1) * 2] }

        fun place(column: Int, row: Int) = ((row * columns + column) * 2).let { Offset(places[it], places[it + 1]) }

        /** Three points for each triangle. The same for every net of this shape, so they are not made anew for each frame. */
        fun triangles(): ShortArray = corners.getOrPut(columns to rows, ::makeTriangles)

        private fun makeTriangles(): ShortArray {
            val all = ShortArray((columns - 1) * (rows - 1) * 6)
            var i = 0
            for (row in 0 until rows - 1) for (column in 0 until columns - 1) {
                val at = row * columns + column
                for (point in intArrayOf(at, at + 1, at + columns, at + 1, at + columns + 1, at + columns)) all[i++] = point.toShort()
            }
            return all
        }

        /** Once around it. */
        fun outline(): List<Offset> =
            (0 until columns).map { place(it, 0) } +
                (1 until rows).map { place(columns - 1, it) } +
                (columns - 2 downTo 0).map { place(it, rows - 1) } +
                (rows - 2 downTo 1).map { place(0, it) }
    }

    private companion object {
        val corners = ConcurrentHashMap<Pair<Int, Int>, ShortArray>()

        /** The radius as a part of the leaf. */
        const val ROUND = 0.23f

        /** Not quite three degrees. */
        const val LEAN = 0.047f
        const val QUARTER = PI.toFloat() / 2
        const val FINE = 14
        const val ROWS = 4

        /** How much larger paper is that is as high above the ground as the leaf is wide. */
        const val NEARER = 0.3f

        fun flattened(turned: Float): Float {
            val part = max(0f, min(1f, (turned - 0.5f) / 0.5f))
            return 1 - part * part * (3 - 2 * part)
        }
    }
}
