package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.reader.SleepTime
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.NumberList
import com.ann.ebookreader.ui.settings.rateName
import com.ann.ebookreader.ui.theme.forms
import java.util.Locale

private val hardware: WindowInsets
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    get() = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)

/** Keeps out of the status bar and the camera, also while the status bar is only just coming back. */
@Composable
fun Modifier.topBarPadding() = windowInsetsPadding(hardware.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

/** The same for a bar at the bottom. */
@Composable
fun Modifier.bottomBarPadding() = windowInsetsPadding(hardware.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

/** Keeps out of the camera when the phone lies on its side. */
@Composable
fun Modifier.sidePadding() = windowInsetsPadding(hardware.only(WindowInsetsSides.Horizontal))

/** Soft paper-matched surface for reader overlays so panels blend with the open book's page. */
@Composable
fun paperPanelColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val shift = if (scheme.background.luminance() < 0.25f) 0.08f else 0.045f
    return lerp(scheme.background, scheme.onBackground, shift)
}

/** Seamless paper-blended top bar with Back at the left, title in the middle, and quick actions at the right. */
@Composable
fun ReaderTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val hairline = scheme.onBackground.copy(alpha = 0.10f)
    Surface(modifier.fillMaxWidth(), color = scheme.background, contentColor = scheme.onBackground) {
        Row(
            Modifier
                .drawBehind { drawRect(hairline, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
                .topBarPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(R.drawable.ic_back, R.string.back, onBack)
            Text(
                text = title,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onBackground.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            actions?.invoke(this)
        }
    }
}

/** Filled when the page on screen has a bookmark. */
@Composable
fun BookmarkAction(isMarked: Boolean, onClick: () -> Unit) = IconAction(
    icon = if (isMarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
    label = if (isMarked) R.string.remove_bookmark else R.string.add_bookmark,
    onClick = onClick,
)

class ListenActions(
    val onRate: (Int) -> Unit,
    val onSkip: (Int) -> Unit,
    val onPause: () -> Unit,
    val onResume: () -> Unit,
    val onStop: () -> Unit,
    val onSleepTime: (SleepTime?) -> Unit,
)

/** The timer as the bar shows it, see TextReaderState. */
class SleepState(val time: SleepTime?, val secondsLeft: Int, val isOver: Boolean)

/** Stays on screen for as long as the book is being read aloud. */
@Composable
fun ListenBar(preparing: Boolean, paused: Boolean, rate: Int, sleep: SleepState, actions: ListenActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val panel = paperPanelColor()
    val ink = scheme.onBackground
    var choosing by remember { mutableStateOf(false) }
    BottomPanel(modifier, color = panel, contentColor = ink) {
        Column(Modifier.bottomBarPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (choosing) {
                SleepTimes(sleep.time) {
                    choosing = false
                    actions.onSleepTime(it)
                }
            } else if (sleep.isOver) {
                Text(
                    text = stringResource(R.string.sleep_over),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelMedium,
                    color = ink.copy(alpha = 0.72f),
                )
            }
            ListenButtons(preparing, paused, rate, sleep, actions, onTimer = { choosing = !choosing })
        }
    }
}

@Composable
private fun ListenButtons(preparing: Boolean, paused: Boolean, rate: Int, sleep: SleepState, actions: ListenActions, onTimer: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onBackground
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val rateLabel = stringResource(R.string.speech_rate)
        var choosingRate by remember { mutableStateOf(false) }
        Box(
            Modifier
                .heightIn(min = 44.dp)
                .widthIn(min = 52.dp)
                .clip(CircleShape)
                .background(scheme.background)
                .clickable(role = Role.DropdownList) { choosingRate = true }
                .padding(horizontal = 10.dp)
                .semantics { contentDescription = rateLabel },
            contentAlignment = Alignment.Center,
        ) {
            Text(rateName(rate), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
            if (choosingRate) {
                NumberList(rate, ReaderSettings.RATE, ::rateName, onDismiss = { choosingRate = false }) {
                    choosingRate = false
                    actions.onRate(it)
                }
            }
        }
        IconAction(R.drawable.ic_sentence_before, R.string.sentence_before, { actions.onSkip(-1) }, enabled = !preparing)
        Box(Modifier.size(56.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            when {
                preparing -> CircularProgressIndicator(Modifier.size(22.dp), color = scheme.onPrimary, strokeWidth = 1.5.dp)
                paused -> IconAction(R.drawable.ic_play, R.string.resume, actions.onResume, Modifier.size(56.dp), tint = scheme.onPrimary)
                else -> IconAction(R.drawable.ic_pause, R.string.pause, actions.onPause, Modifier.size(56.dp), tint = scheme.onPrimary)
            }
        }
        IconAction(R.drawable.ic_sentence_after, R.string.sentence_after, { actions.onSkip(1) }, enabled = !preparing)
        TimerButton(sleep, onTimer)
        IconAction(R.drawable.ic_close, R.string.stop_speaking, actions.onStop)
    }
}

/** Shows the time left once the timer is set. */
@Composable
private fun TimerButton(sleep: SleepState, onClick: () -> Unit) {
    if (sleep.time == null) {
        IconAction(R.drawable.ic_timer, R.string.sleep_timer, onClick)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.change_sleep_timer)
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 48.dp)
            .clip(CircleShape)
            .background(scheme.primary.copy(alpha = 0.16f))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (sleep.time == SleepTime.CHAPTER) stringResource(R.string.end_of_chapter)
            else String.format(Locale.ROOT, "%d:%02d", sleep.secondsLeft / 60, sleep.secondsLeft % 60),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SleepTimes(chosen: SleepTime?, onChoose: (SleepTime?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = forms.button
    Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.sleep_timer), style = MaterialTheme.typography.labelLarge)
        (listOf(null) + SleepTime.entries).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { time ->
                    val selected = time == chosen
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(shape)
                            .background(if (selected) scheme.primary else Color.Transparent)
                            .border(1.dp, if (selected) scheme.primary else scheme.outline, shape)
                            .selectable(selected, role = Role.RadioButton) { onChoose(time) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when (time) {
                                null -> stringResource(R.string.timer_off)
                                SleepTime.CHAPTER -> stringResource(R.string.end_of_chapter)
                                else -> stringResource(R.string.minutes, time.minutes)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) scheme.onPrimary else scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Offered after a jump, in case the new page is not the wanted one. [page] is null when the place left has the same number. */
@Composable
fun BackToPage(page: Int?, onBack: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.padding(bottom = 12.dp).background(scheme.onSurface, forms.button), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(forms.button).clickable(onClick = onBack).height(46.dp).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = null, Modifier.size(18.dp), tint = scheme.surface)
            Text(
                text = if (page == null) stringResource(R.string.back_to_place) else stringResource(R.string.back_to_page, page),
                modifier = Modifier.padding(start = 6.dp),
                color = scheme.surface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        IconAction(R.drawable.ic_close, R.string.close, onDismiss, Modifier.width(44.dp), tint = scheme.surface)
    }
}
