package com.ann.ebookreader.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.settings.TapAction
import com.ann.ebookreader.settings.TapGrid
import com.ann.ebookreader.ui.settings.actionName
import com.ann.ebookreader.ui.theme.forms
import kotlin.math.roundToInt

/** A finger that stays in a cell of the page for this long makes it do what was chosen in the settings. */
private const val HOLD_MILLIS = 2000L

/** Before this it may be a tap, or a long press that selects words. */
private const val SHOWN_AFTER = 600L

/** A finger resting on the page, shown by [HoldRing]. */
class Hold {
    class Resting(val at: Offset, val action: TapAction)

    var resting by mutableStateOf<Resting?>(null)
}

/**
 * Sees every touch before the page does. One that goes up or moves too soon is left to the page; one that
 * stays is taken from it.
 */
@Composable
fun Modifier.watchHolds(hold: Hold, grid: TapGrid, enabled: Boolean = true, onHold: (TapAction) -> Unit): Modifier {
    val cells by rememberUpdatedState(grid)
    val isOn by rememberUpdatedState(enabled)
    val act by rememberUpdatedState(onHold)
    val haptic = LocalHapticFeedback.current
    return pointerInput(hold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val action = if (isOn) cells.at(down.position.x / size.width, down.position.y / size.height) else TapAction.NOTHING
            if (action == TapAction.NOTHING || !stays(down, SHOWN_AFTER)) return@awaitEachGesture
            try {
                hold.resting = Hold.Resting(down.position, action)
                if (!stays(down, HOLD_MILLIS - SHOWN_AFTER)) return@awaitEachGesture
            } finally {
                hold.resting = null
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            act(action)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

/** False as soon as the finger of [down] goes up, moves away or gets company. */
private suspend fun AwaitPointerEventScope.stays(down: PointerInputChange, millis: Long): Boolean = withTimeoutOrNull(millis) {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val finger = event.changes.singleOrNull()
        val rests = finger != null && finger.id == down.id && finger.pressed &&
            (finger.position - down.position).getDistance() <= viewConfiguration.touchSlop
    } while (rests)
    false
} ?: true

/** Fills up around the finger, with the name of what will happen above it. */
@Composable
fun HoldRing(hold: Hold) {
    val resting = hold.resting ?: return
    val scheme = MaterialTheme.colorScheme
    val filled = remember(resting) { Animatable(0f) }
    LaunchedEffect(resting) { filled.animateTo(1f, tween((HOLD_MILLIS - SHOWN_AFTER).toInt(), easing = LinearEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        val radius = RING.toPx()
        val stroke = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(scheme.onSurface.copy(alpha = 0.1f), radius, resting.at)
        drawCircle(scheme.outlineVariant, radius, resting.at, style = stroke)
        val corner = resting.at - Offset(radius, radius)
        drawArc(scheme.onSurface, -90f, 360 * filled.value, useCenter = false, topLeft = corner, size = Size(2 * radius, 2 * radius), style = stroke)
    }
    Text(
        text = actionName(resting.action),
        modifier = Modifier
            .layout { measurable, room ->
                val label = measurable.measure(room.copy(minWidth = 0, minHeight = 0))
                layout(room.maxWidth, room.maxHeight) {
                    val away = (RING + 24.dp).toPx()
                    val above = resting.at.y - away - label.height
                    val x = (resting.at.x - label.width / 2).roundToInt().coerceIn(0, (room.maxWidth - label.width).coerceAtLeast(0))
                    label.place(x, (if (above >= 24.dp.toPx()) above else resting.at.y + away).roundToInt())
                }
            }
            .background(scheme.onSurface, forms.button)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = scheme.surface,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Wider than a finger. */
private val RING = 46.dp
