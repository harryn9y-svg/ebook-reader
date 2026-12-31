package com.ann.ebookreader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LineSlider
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.theme.forms

/** Switches the warm light on and has its bar shown, which can switch it off. */
fun warmItem(settings: ReaderSettings, actions: BookSettingsActions, onShow: () -> Unit) =
    MenuItem(R.drawable.ic_warm, R.string.warm_light, isOn = settings.warm, isSwitch = false) {
        actions.onWarm(true)
        onShow()
    }

/** How warm the light is. The page changes along with the slider. */
@Composable
fun WarmBar(settings: ReaderSettings, actions: BookSettingsActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val panel = paperPanelColor()
    val ink = scheme.onBackground
    val dim = Modifier.alpha(if (settings.warm) 1f else 0.45f)
    BottomPanel(modifier, color = panel, contentColor = ink) {
        Column(Modifier.bottomBarPadding().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.warmth), style = MaterialTheme.typography.bodyMedium, color = ink)
                Text(
                    text = stringResource(R.string.percent, settings.warmth),
                    modifier = Modifier.weight(1f).padding(start = 8.dp).then(dim),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    maxLines = 1,
                )
                val toggleBg = if (settings.warm) scheme.primary.copy(alpha = 0.16f) else scheme.background
                val toggleInk = if (settings.warm) scheme.primary else ink
                Row(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(forms.button)
                        .background(toggleBg)
                        .clickable(role = Role.Switch) { actions.onWarm(!settings.warm) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_warm), contentDescription = null, Modifier.size(16.dp), tint = toggleInk)
                    Text(
                        text = stringResource(if (settings.warm) R.string.off else R.string.on),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = toggleInk,
                        maxLines = 1,
                    )
                }
                IconAction(R.drawable.ic_close, R.string.close_bar, onClose)
            }
            LineSlider(
                name = stringResource(R.string.warmth),
                value = settings.warmth,
                scale = ReaderSettings.WARMTH,
                modifier = Modifier.padding(end = 8.dp).then(dim),
                accent = scheme.primary,
                track = ink.copy(alpha = 0.16f),
                ring = panel,
                onChange = actions.onWarmth,
            )
        }
    }
}

/** Lies over the page while the bar is shown: a touch there takes the bar away and does nothing else. */
@Composable
fun CloseByTouch(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().pointerInput(onClose) {
            awaitEachGesture {
                awaitFirstDown().consume()
                onClose()
            }
        },
    )
}
