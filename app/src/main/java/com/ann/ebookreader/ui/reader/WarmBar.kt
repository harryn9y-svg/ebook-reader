package com.ann.ebookreader.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LineSlider
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline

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
    val dim = Modifier.alpha(if (settings.warm) 1f else 0.45f)
    BottomPanel(modifier) {
        Column(Modifier.bottomBarPadding().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.warmth), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.percent, settings.warmth),
                    modifier = Modifier.weight(1f).padding(start = 10.dp).then(dim),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Button(
                    onClick = { actions.onWarm(!settings.warm) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = forms.button,
                    border = outline,
                    contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_warm), contentDescription = null, Modifier.size(20.dp))
                    Text(
                        text = stringResource(if (settings.warm) R.string.off else R.string.on),
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                IconAction(R.drawable.ic_close, R.string.close_bar, onClose)
            }
            LineSlider(stringResource(R.string.warmth), settings.warmth, ReaderSettings.WARMTH, Modifier.padding(end = 12.dp).then(dim), onChange = actions.onWarmth)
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
