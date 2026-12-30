package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** As high as the phone's own swipes from the bottom begin. Where its bar is hidden it may not say so. */
@Composable
fun bottomEdge(): Dp = with(LocalDensity.current) { maxOf(WindowInsets.mandatorySystemGestures.getBottom(this).toDp(), LEAST) }

/**
 * Whoever swipes up from the bottom [edge] leaves the app or changes to another one: such a finger is kept from the page,
 * which would turn or scroll until the phone takes over. What only taps there is told to [onTap].
 */
@Composable
fun Modifier.keepBottomEdge(edge: Dp = bottomEdge(), onTap: (at: Offset, size: IntSize) -> Unit): Modifier {
    val tapped by rememberUpdatedState(onTap)
    return pointerInput(edge) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.y < size.height - edge.toPx()) return@awaitEachGesture
            down.consume()
            var isTap = true
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.singleOrNull()
                // Used already when the phone took the finger over, or something else did.
                if (finger == null || finger.isConsumed || finger.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis ||
                    (finger.position - down.position).getDistance() > viewConfiguration.touchSlop
                ) isTap = false
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            if (isTap) tapped(down.position, size)
        }
    }
}

private val LEAST = 32.dp
