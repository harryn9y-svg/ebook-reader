package com.ann.ebookreader.ui.reader

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance

/** A picture on the paper: what [cut] leaves of [image] fills [at] on the screen while the page lies flat. */
class Printed(
    val image: ImageBitmap,
    val at: Rect,
    val cut: Rect = Rect(Offset.Zero, Size(image.width.toFloat(), image.height.toFloat())),
    /** Changes the colors of the picture. */
    val filter: ColorFilter? = null,
) {
    /** Built once when the picture is ready, not on the first frame of the curl. */
    val paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        shader = ImageShader(image)
        colorFilter = filter?.asAndroidColorFilter()
    }
}

/** One side of the leaf. [veil] hides what is printed there: 1 for blank paper. The [shade] at the spine stays, or it would flash up when the leaf lies down. */
class Side(val printed: List<Printed>, val shade: List<Printed> = emptyList(), val veil: Float = 0f)

/** What still lies flat of the page before, or the two of them, through [page]. [mirrored] for books read from right to left. */
fun DrawScope.drawFlat(curl: PageCurl, mirrored: Boolean = false, page: DrawScope.() -> Unit) = mirror(mirrored) {
    clipPath(polygon(listOf(Offset.Zero, Offset(curl.top, 0f), Offset(curl.bottom, size.height), Offset(0f, size.height)))) {
        mirror(mirrored, page)
    }
}

/** What is uncovered of the page after, through [page]. The leaf comes over it. */
fun DrawScope.drawUncovered(curl: PageCurl, mirrored: Boolean = false, page: DrawScope.() -> Unit) = mirror(mirrored) {
    val right = size.width
    clipPath(polygon(listOf(Offset(curl.top, 0f), Offset(right, 0f), Offset(right, size.height), Offset(curl.bottom, size.height)))) {
        mirror(mirrored, page)
    }
}

/**
 * The part of the leaf that has left the ground, on [paper]. On its back is [nextLeft], the left page after it in an open
 * book. A single page is thin enough to show its front from behind: null.
 */
fun DrawScope.drawLeaf(curl: PageCurl, paper: Color, front: Side, nextLeft: Side?, mirrored: Boolean = false) = mirror(mirrored) {
    // From the picture to the flat leaf: x goes to origin + way * x.
    val way = if (mirrored) -1f else 1f
    val origin = if (mirrored) size.width else 0f
    val isDark = paper.luminance() < 0.3f

    // Not as far as the pictures on it, whose edge would show the paper.
    val risen = curl.front(overlap = -1f)
    if (!risen.isEmpty) {
        val shape = polygon(risen.outline())
        drawPath(shape, paper)
        side(curl, front, shape, paper, origin, way) { front(it) }
        drawPath(shape, Brush.linearGradient(listOf(shade(0f, isDark), shade(0.1f, isDark)), curl.ground, curl.rim))
    }
    val turned = curl.back()
    if (!turned.isEmpty) {
        val side = nextLeft ?: front
        val shape = polygon(turned.outline())
        drawPath(shape, paper)
        if (nextLeft == null) {
            side(curl, side, shape, paper, origin, way) { back(it) }
            drawPath(shape, paper, alpha = THICKNESS)
        } else {
            side(curl, side, shape, paper, 2 * curl.bound - origin, -way) { back(it) }
        }
        drawPath(shape, Brush.linearGradient(listOf(shade(0.25f * curl.lifted, isDark), shade(0.2f * curl.lifted, isDark)), curl.rim, curl.behind))
    }
}

private fun DrawScope.side(curl: PageCurl, side: Side, shape: Path, paper: Color, origin: Float, way: Float, mesh: PageCurl.(Rect) -> PageCurl.Mesh) {
    if (side.veil < 1) printed(curl, side.printed, origin, way, mesh)
    if (side.veil > 0) drawPath(shape, paper, alpha = side.veil)
    printed(curl, side.shade, origin, way, mesh)
}

private fun DrawScope.printed(curl: PageCurl, pictures: List<Printed>, origin: Float, way: Float, mesh: PageCurl.(Rect) -> PageCurl.Mesh) {
    for (picture in pictures) {
        val at = picture.at
        val ends = listOf(origin + way * at.left, origin + way * at.right)
        val area = Rect(ends.min(), at.top, ends.max(), at.bottom).intersect(curl.leaf)
        if (area.width <= 0 || area.height <= 0) continue
        val net = curl.mesh(area)
        if (net.isEmpty) continue
        val cut = picture.cut
        val points = FloatArray(net.paper.size) {
            if (it % 2 == 0) cut.left + ((net.paper[it] - origin) / way - at.left) / at.width * cut.width
            else cut.top + (net.paper[it] - at.top) / at.height * cut.height
        }
        drawIntoCanvas { it.drawMesh(net.places, points, net.triangles(), picture.paint) }
    }
}

private fun polygon(points: List<Offset>) = Path().apply {
    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

private fun DrawScope.mirror(mirrored: Boolean, draw: DrawScope.() -> Unit) = if (mirrored) scale(-1f, 1f, block = draw) else draw()

/** How much paper hides of what is printed on its other side. */
private const val THICKNESS = 0.3f

/** On dark paper a shade would not be seen, so there the leaf becomes lighter. */
private fun shade(alpha: Float, isDark: Boolean) = if (isDark) Color(0xFF8C8C8C).copy(alpha = alpha * 1.3f) else Color.Black.copy(alpha = alpha)
