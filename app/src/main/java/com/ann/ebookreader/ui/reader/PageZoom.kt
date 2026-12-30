package com.ann.ebookreader.ui.reader

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Enlarges the whole view of the pages. [scrollBy] moves the pages under the enlarged view by
 * pixels of their own and returns how far they went, 0 where pages do not scroll.
 */
class PageZoom(private val scope: CoroutineScope, private val scrollBy: (Float) -> Float) {

    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    /** True while fingers or an animation change the scale. */
    var changing by mutableStateOf(false)
        private set

    val isZoomed get() = scale > 1f

    private var size = IntSize.Zero
    private var motion: Job? = null

    /** Enlarges by [factor] and keeps what is at [centre] under the fingers. */
    private fun zoomBy(factor: Float, centre: Offset) {
        val old = scale
        val new = (old * factor).coerceIn(1f, MOST)
        scale = new
        offset = bounded(centre - (centre - offset) * (new / old))
    }

    private fun drag(by: Offset) {
        val scrolled = scrollBy(-by.y / scale) * scale
        offset = bounded(offset + Offset(by.x, by.y + scrolled))
    }

    private fun bounded(at: Offset) =
        Offset(at.x.coerceIn(-(scale - 1) * size.width, 0f), at.y.coerceIn(-(scale - 1) * size.height, 0f))

    fun reset() {
        motion?.cancel()
        changing = false
        scale = 1f
        offset = Offset.Zero
    }

    private fun toggle(at: Offset) {
        motion?.cancel()
        motion = scope.launch {
            changing = true
            try {
                animate(scale, if (isZoomed) 1f else DOUBLE_TAP) { value, _ -> zoomBy(value / scale, at) }
            } finally {
                changing = false
            }
        }
    }

    private fun fling(velocity: Offset, density: Density) {
        motion = scope.launch {
            var last = Offset.Zero
            AnimationState(Offset.VectorConverter, Offset.Zero, velocity).animateDecay(splineBasedDecay(density)) {
                drag(value - last)
                last = value
            }
        }
    }

    /** Two fingers enlarge; one finger moves the enlarged pages and is left to the pages themselves otherwise. */
    suspend fun PointerInputScope.watchFingers() {
        awaitEachGesture {
            this@PageZoom.size = this@watchFingers.size
            // Seen before the list or pager underneath, which would scroll with two fingers.
            // One that is used already began at the bottom edge.
            if (awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).isConsumed) return@awaitEachGesture
            motion?.cancel()
            val tracker = VelocityTracker()
            var moved = Offset.Zero
            var moving = false
            var pinched = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers > 1 || (isZoomed && fingers == 1)) {
                    val pan = event.calculatePan()
                    moved += pan
                    if (fingers > 1) {
                        moving = true
                        pinched = true
                        changing = true
                        val centre = event.calculateCentroid(useCurrent = false)
                        if (centre.isSpecified) zoomBy(event.calculateZoom(), centre)
                    }
                    if (!moving && moved.getDistance() > viewConfiguration.touchSlop) moving = true
                    if (moving) {
                        if (isZoomed) drag(pan)
                        tracker.addPosition(event.changes.first().uptimeMillis, moved)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
            if (pinched) {
                changing = false
                if (scale < SNAP) reset()
            } else if (moving && isZoomed) {
                val velocity = tracker.calculateVelocity()
                fling(Offset(velocity.x, velocity.y), this@watchFingers)
            }
        }
    }

    /**
     * Tells taps from double taps, which enlarge. [onTap] gets a tap at once and returns true when it
     * used it; otherwise [onSingleTap] follows once it is sure that no second one comes.
     */
    suspend fun PointerInputScope.watchTaps(onTap: (Offset) -> Boolean, onSingleTap: (Offset) -> Unit) = awaitEachGesture {
        val down = awaitFirstDown()
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        if (up.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis || onTap(up.position)) return@awaitEachGesture
        val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
        if (second == null) onSingleTap(up.position) else waitForUpOrCancellation()?.let { toggle(it.position) }
    }

    private companion object {
        const val MOST = 4f
        const val DOUBLE_TAP = 2f
        const val SNAP = 1.05f
    }
}
