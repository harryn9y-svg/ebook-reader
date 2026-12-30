package com.ann.ebookreader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.Choice
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.Tabs

/** How an open book connects its settings: [isChanged] when it no longer follows the settings for all books. */
class BookSettingsActions(
    val isChanged: Boolean,
    val onChange: (ReaderSettings) -> Unit,
    val onReset: () -> Unit,
    val onFullScreen: () -> Unit,
    val onAutoPace: (faster: Boolean) -> Unit,
    val onWarm: (on: Boolean) -> Unit,
    val onWarmth: (percent: Int) -> Unit,
)

private enum class Group { LETTERS, PARAGRAPHS, PAGE }

/**
 * Settings of the open text book. Covers the lower half of the screen and leaves the page above
 * undimmed, so each change is seen at once.
 */
@Composable
fun TextSettingsSheet(
    settings: ReaderSettings,
    actions: BookSettingsActions,
    fonts: FontOptions,
    onDismiss: () -> Unit,
) {
    var group by rememberSaveable { mutableStateOf(Group.LETTERS) }
    var choosingFont by remember { mutableStateOf(false) }
    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE)) {
            if (choosingFont) {
                // As high as the settings it covers, so that the page above stays in sight.
                FontPanel(
                    selected = settings.font,
                    options = fonts,
                    onPick = { actions.onChange(settings.copy(font = it)) },
                    onClose = { choosingFont = false },
                    modifier = Modifier.height(384.dp),
                )
                return@Column
            }
            Tabs(
                listOf(
                    Group.LETTERS to stringResource(R.string.group_letters),
                    Group.PARAGRAPHS to stringResource(R.string.group_paragraphs),
                    Group.PAGE to stringResource(R.string.group_page),
                ),
                selected = group,
            ) { group = it }
            Column(Modifier.height(244.dp).verticalScroll(rememberScrollState())) {
                when (group) {
                    Group.LETTERS -> {
                        FontRow(settings.font, fonts.state) { choosingFont = true }
                        LetterRows(settings, actions.onChange)
                    }
                    Group.PARAGRAPHS -> ParagraphRows(settings, actions.onChange)
                    Group.PAGE -> {
                        ColorsRow(R.string.page_color, settings, actions.onChange)
                        TextModeRows(settings, actions.onChange)
                        MarginRows(settings, actions.onChange)
                    }
                }
            }
            OnlyThisBook(actions)
        }
    }
}

/** Settings of the open comic or PDF. */
@Composable
fun PageSettingsSheet(
    settings: ReaderSettings,
    actions: BookSettingsActions,
    onDismiss: () -> Unit,
) {
    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE)) {
            ColorsRow(R.string.page_color, settings, actions.onChange)
            ComicModeRows(settings, actions.onChange)
            OnlyThisBook(actions)
        }
    }
}

@Composable
private fun OnlyThisBook(actions: BookSettingsActions) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.only_this_book),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actions.isChanged) Choice(stringResource(R.string.use_general), selected = true, onClick = actions.onReset)
    }
}
