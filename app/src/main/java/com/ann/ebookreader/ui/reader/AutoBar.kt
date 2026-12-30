package com.ann.ebookreader.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.VolumeKeys
import com.ann.ebookreader.reader.AutoRun
import com.ann.ebookreader.settings.AutoPace
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline
import kotlinx.coroutines.delay

/** The button in the menu, named after the way the pages are shown. */
fun autoItem(paged: Boolean, onStart: () -> Unit) = MenuItem(R.drawable.ic_auto, if (paged) R.string.auto_turn else R.string.auto_scroll, onClick = onStart)

/** While the book that goes on by itself is paused: how fast it goes, and on or off. */
@Composable
fun AutoBar(pace: AutoPace, isIdle: Boolean, onPace: (faster: Boolean) -> Unit, onResume: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    BottomPanel(modifier) {
        Column(Modifier.bottomBarPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (isIdle) {
                Text(
                    text = stringResource(R.string.auto_idle),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction(R.drawable.ic_minus, R.string.slower, { onPace(false) }, enabled = pace.step(false) != pace)
                    Column(
                        Modifier.widthIn(min = 72.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (pace.isSeconds) stringResource(R.string.seconds, pace.value) else pace.value.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            text = stringResource(if (pace.isSeconds) R.string.each_page else R.string.speed),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    IconAction(R.drawable.ic_add, R.string.faster, { onPace(true) }, enabled = pace.step(true) != pace)
                }
                Button(
                    onClick = onResume,
                    modifier = Modifier.heightIn(min = 52.dp),
                    shape = forms.button,
                    border = outline,
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, Modifier.size(20.dp))
                    Text(stringResource(R.string.auto_resume), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                IconAction(R.drawable.ic_close, if (pace.isSeconds) R.string.auto_turn_off else R.string.auto_scroll_off, onStop)
            }
        }
    }
}

/** Says for a moment how to stop the book, or how fast it goes on. */
@Composable
fun AutoTip(auto: AutoRun, pace: AutoPace, modifier: Modifier = Modifier) {
    val tip = auto.tip ?: return
    LaunchedEffect(tip, pace) {
        delay(if (tip.isPace) PACE_TIME else TIP_TIME)
        auto.onTipShown()
    }
    val scheme = MaterialTheme.colorScheme
    @StringRes val hint = if (pace.isSeconds) R.string.auto_turning else R.string.auto_scrolling
    Text(
        text = when {
            !tip.isPace -> stringResource(hint)
            pace.isSeconds -> stringResource(R.string.seconds_each_page, pace.value)
            else -> stringResource(R.string.speed_is, pace.value)
        },
        modifier = modifier
            .padding(bottom = 12.dp)
            .background(scheme.onSurface, forms.button)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = scheme.surface,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Turns a page every few seconds while the book goes on by itself. [turn] returns false when there is nothing more to turn to. */
@Composable
fun AutoTurns(auto: AutoRun, pace: AutoPace, turn: suspend () -> Boolean) {
    val next by rememberUpdatedState(turn)
    // A page that was turned by hand is given its full time as well.
    LaunchedEffect(auto, auto.isRunning, auto.isHeld, pace) {
        if (!pace.isSeconds || !auto.isRunning || auto.isHeld) return@LaunchedEffect
        do delay(pace.value * 1000L) while (next())
        auto.stop()
    }
}

/**
 * Sees every touch before the page does. While the book goes on by itself a tap pauses it and does nothing else; so does a
 * finger that stays, as it selects words. One that moves takes the page along.
 */
fun Modifier.watchAuto(auto: AutoRun) = pointerInput(auto) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        auto.isHeld = true
        try {
            if (auto.isRunning) {
                val isTap = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var tapped: Boolean? = null
                    while (tapped == null) {
                        val finger = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                        if (finger == null || (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            tapped = false
                        } else if (!finger.pressed) {
                            finger.consume()
                            tapped = true
                        }
                    }
                    tapped
                }
                if (isTap != false) auto.pause()
            }
            while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(PointerEventPass.Initial)
        } finally {
            auto.isHeld = false
        }
    }
}

/** Gives the volume keys to the book while [enabled]. */
@Composable
fun VolumeTurns(keys: VolumeKeys, enabled: Boolean, onPress: (louder: Boolean) -> Unit) {
    val press by rememberUpdatedState(onPress)
    DisposableEffect(keys, enabled) {
        if (enabled) keys.onPress = { press(it) }
        onDispose { keys.onPress = null }
    }
}

private const val TIP_TIME = 4_000L
private const val PACE_TIME = 1_500L
