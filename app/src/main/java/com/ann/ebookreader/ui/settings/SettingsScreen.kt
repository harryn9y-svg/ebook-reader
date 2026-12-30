package com.ann.ebookreader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.LinkRow
import com.ann.ebookreader.ui.common.NumberRow
import com.ann.ebookreader.ui.common.OptionRow
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.common.Tabs
import com.ann.ebookreader.ui.progress.GoalSheet

private enum class Tab { GENERAL, TEXT, COMICS }

/** What the general tab says about the library. [folders] sums up the scanned ones. */
class LibraryOptions(val folders: String, val onFolders: () -> Unit)

/** Settings for all books. [data] adds rows about the app's data to the end of the general tab. */
@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    onChange: (ReaderSettings) -> Unit,
    library: LibraryOptions,
    fonts: FontOptions,
    /** Minutes to read each day. */
    goal: Int,
    onGoal: (Int) -> Unit,
    onTaps: () -> Unit,
    onBack: () -> Unit,
    data: @Composable () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(Tab.GENERAL) }
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(stringResource(R.string.settings), onBack) {
                Tabs(
                    listOf(
                        Tab.GENERAL to stringResource(R.string.tab_general),
                        Tab.TEXT to stringResource(R.string.tab_text),
                        Tab.COMICS to stringResource(R.string.tab_comics),
                    ),
                    selected = tab,
                    modifier = Modifier.padding(start = SIDE, end = SIDE, bottom = 8.dp),
                    onBlock = true,
                ) { tab = it }
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE).navigationBarsPadding().padding(bottom = 24.dp),
            ) {
                when (tab) {
                    Tab.GENERAL -> General(settings, onChange, library, goal, onGoal, onTaps, data)
                    Tab.TEXT -> {
                        ForAllBooks()
                        TextBooks(settings, onChange, fonts)
                    }
                    Tab.COMICS -> {
                        ForAllBooks()
                        ComicModeRows(settings, onChange)
                    }
                }
            }
        }
    }
}

@Composable
private fun General(
    settings: ReaderSettings,
    onChange: (ReaderSettings) -> Unit,
    library: LibraryOptions,
    goal: Int,
    onGoal: (Int) -> Unit,
    onTaps: () -> Unit,
    data: @Composable () -> Unit,
) {
    var choosingGoal by remember { mutableStateOf(false) }
    var choosingVoice by remember { mutableStateOf(false) }
    val section = Modifier.padding(top = 14.dp)
    SectionTitle(stringResource(R.string.section_look), section)
    LookCards(settings.look) { onChange(settings.copy(look = it)) }
    OptionRow(
        label = stringResource(R.string.app_paper),
        options = listOf(false to stringResource(R.string.app_light), true to stringResource(R.string.app_dark)),
        selected = settings.isAppDark,
    ) { onChange(settings.copy(appDark = it)) }
    SectionTitle(stringResource(R.string.section_reading), section)
    ColorsRow(R.string.page_color_general, settings, onChange)
    LinkRow(stringResource(R.string.goal), stringResource(R.string.minutes, goal), R.drawable.ic_expand) { choosingGoal = true }
    LinkRow(stringResource(R.string.taps_row), onClick = onTaps)
    SectionTitle(stringResource(R.string.library), section)
    LinkRow(stringResource(R.string.scan_folders), library.folders, onClick = library.onFolders)
    SectionTitle(stringResource(R.string.speak), section)
    LinkRow(stringResource(R.string.speech_voice), stringResource(R.string.vietnamese)) { choosingVoice = true }
    NumberRow(R.string.speech_rate, settings.rate, ReaderSettings.RATE, ::rateName) { onChange(settings.copy(rate = it)) }
    data()
    if (choosingGoal) GoalSheet(goal, onGoal, onDismiss = { choosingGoal = false })
    if (choosingVoice) VoiceSheet(settings.rate, onDismiss = { choosingVoice = false })
}

fun rateName(rate: Int) = "$rate%"

@Composable
private fun ForAllBooks() = Text(
    text = stringResource(R.string.for_all_books),
    modifier = Modifier.padding(vertical = 6.dp),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun TextBooks(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit, fonts: FontOptions) {
    var choosingFont by remember { mutableStateOf(false) }
    FontRow(settings.font, fonts.state) { choosingFont = !choosingFont }
    if (choosingFont) {
        FontList(settings.font, fonts, onPick = { onChange(settings.copy(font = it)) }, Modifier.heightIn(max = 384.dp))
    }
    LetterRows(settings, onChange)
    ParagraphRows(settings, onChange)
    TextModeRows(settings, onChange)
    MarginRows(settings, onChange)
}
