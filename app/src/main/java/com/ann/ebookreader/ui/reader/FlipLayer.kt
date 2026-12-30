package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.reader.PageTurner
import com.ann.ebookreader.ui.theme.LocalWarmLight
import com.ann.ebookreader.ui.theme.unlit
import kotlin.math.abs

/**
 * The page that was left on its way out, over the WebView. It is as wide as the window and as high as the space between
 * the lines at [edges]. With [labels] it is the whole screen instead, and takes those lines along: they have to lie below.
 */
@Composable
fun FlipLayer(turner: PageTurner, edges: PageEdges, paper: Color, labels: PageLabels? = null) {
    val left = turner.left ?: return
    val whole = labels != null
    // The book turns its page only once this is on screen, so at first these are still the lines of the old one.
    val linesBefore = printedLines(edges, remember(left) { labels })
    val linesAfter = printedLines(edges, labels)
    val at = if (whole) left.at else with(LocalDensity.current) { left.at - Offset(0f, edges.top.toPx()) }
    // Taken from the lit screen, and shown on it.
    val light = LocalWarmLight.current
    val colors = remember(light) { unlit(light) }
    val page = remember(left, at, colors) { left.image.printed(at, colors) }
    val other = left.other
    val covered = remember(other, at) { other?.let { it.image.printed(at + it.at) } }
    val spine = printedSpine(LocalWindowInfo.current.containerSize.width)
    Canvas((if (whole) Modifier else Modifier.padding(top = edges.top, bottom = edges.bottom)).fillMaxSize().clipToBounds()) {
        val picture: DrawScope.() -> Unit = {
            drawRect(paper)
            // The picture has its own part of it.
            if (left.isOpenBook) drawSpine()
            drawImage(left.image, at, colorFilter = colors)
            linesBefore.forEach { drawImage(it.image, it.at.topLeft) }
        }
        // The WebView shows the other page itself, below this drawing.
        val live: DrawScope.() -> Unit = {
            if (turner.blank > 0) {
                drawRect(paper, alpha = turner.blank)
                if (left.isOpenBook) drawSpine(turner.blank)
            }
        }
        if (turner.landed > 0) {
            covered?.let {
                drawImage(it.image, it.at.topLeft, alpha = 1 - turner.landed)
                // The page itself has its shade above the WebView, so it is not in the picture.
                if (left.isOpenBook) clipRect(it.at.left, it.at.top, it.at.right, it.at.bottom) { drawSpine(1 - turner.landed) }
            }
            return@Canvas
        }
        val curl = PageCurl(size.width, size.height, turner.turned, left.isOpenBook)
        // Copied from the screen, the old page has the shade of its own part.
        val shadeBefore = if (left.isOpenBook) listOf(spine(0f, page.at.top), spine(page.at.bottom, size.height)) else emptyList()
        val shadeAfter = if (left.isOpenBook) listOf(spine(0f, size.height)) else emptyList()
        val before = Side(listOf(page) + linesBefore, shadeBefore)
        // Only what moves along with the leaf has to be a picture.
        val after = Side(listOfNotNull(covered) + linesAfter, shadeAfter, veil = if (covered == null) 1f else turner.blank)
        drawFlat(curl, page = if (left.forward) picture else live)
        drawUncovered(curl, page = if (left.forward) live else picture)
        if (left.forward) {
            drawLeaf(curl, paper, front = before, nextLeft = after.takeIf { left.isOpenBook })
        } else {
            drawLeaf(curl, paper, front = after, nextLeft = before.takeIf { left.isOpenBook })
        }
    }
}

private fun ImageBitmap.printed(at: Offset, filter: ColorFilter? = null) = Printed(this, Rect(at, Size(width.toFloat(), height.toFloat())), filter = filter)

/** Lets a finger that moves sideways turn the page. Everything else is left to the WebView. */
fun Modifier.flipByHand(turner: PageTurner) = pointerInput(turner) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.isConsumed || !turner.followsFinger) return@awaitEachGesture
        val speed = VelocityTracker()
        var forward: Boolean? = null
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                speed.addPosition(finger.uptimeMillis, finger.position)
                val by = finger.position - down.position
                val turning = forward
                if (turning == null) {
                    // Two fingers, a tap, or a long press that selects text.
                    if (event.changes.size > 1 || !finger.pressed) break
                    if (finger.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) break
                    if (by.getDistance() <= viewConfiguration.touchSlop) continue
                    if (abs(by.x) <= abs(by.y)) break
                    forward = by.x < 0
                    turner.grab(by.x < 0)
                } else {
                    val part = (if (turning) -by.x else by.x) / size.width
                    turner.drag(part)
                    if (!finger.pressed) {
                        val pace = speed.calculateVelocity().x.let { if (turning) -it else it }
                        finger.consume()
                        turner.release(if (abs(pace) > FAST.toPx()) pace > 0 else part > ENOUGH, pace / size.width)
                        forward = null
                        break
                    }
                }
                finger.consume()
            }
        } finally {
            if (forward != null) turner.release(false)
        }
    }
}

/** Per second. */
private val FAST = 400.dp

/** The part of the width after which a page goes on by itself. */
private const val ENOUGH = 0.3f
