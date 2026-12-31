package com.ann.ebookreader.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.TapAction
import com.ann.ebookreader.settings.TapGrid
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.Choice
import com.ann.ebookreader.ui.common.OptionRow
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.Tabs
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** What a tap in each part of the page does and what a finger that stays there does, for all books. */
@Composable
fun TapsScreen(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit, onBack: () -> Unit) {
    var chosen by remember { mutableStateOf<Int?>(null) }
    var holding by rememberSaveable { mutableStateOf(false) }
    val grid = if (holding) settings.holds else settings.taps
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(stringResource(R.string.taps_title), onBack)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp),
            ) {
                Tabs(
                    listOf(false to stringResource(R.string.taps_by_tap), true to stringResource(R.string.taps_by_hold)),
                    selected = holding,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                ) { holding = it }
                Text(stringResource(if (holding) R.string.holds_hint else R.string.taps_hint), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Cells(grid, colored = { if (holding) it != TapAction.NOTHING else it == TapAction.MENU }, chosen, onChoose = { chosen = it }, Modifier.padding(top = 14.dp, bottom = 18.dp))
                OptionRow(
                    label = stringResource(R.string.swipe_turns),
                    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
                    selected = settings.swipe,
                ) { onChange(settings.copy(swipe = it)) }
                OptionRow(
                    label = stringResource(R.string.volume_turns),
                    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
                    selected = settings.volumeKeys,
                ) { onChange(settings.copy(volumeKeys = it)) }
                Text(
                    text = stringResource(R.string.volume_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                OptionRow(
                    label = stringResource(R.string.full_screen_reading),
                    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
                    selected = settings.fullScreen,
                ) { onChange(settings.copy(fullScreen = it)) }
                Text(
                    text = stringResource(R.string.full_screen_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.taps_shared),
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                if (settings.taps != TapGrid.DEFAULT || settings.holds != TapGrid.HOLD_DEFAULT || !settings.swipe || settings.volumeKeys) {
                    Choice(stringResource(R.string.taps_default), selected = true, role = Role.Button) {
                        onChange(settings.copy(taps = TapGrid.DEFAULT, holds = TapGrid.HOLD_DEFAULT, swipe = true, volumeKeys = false))
                    }
                }
            }
        }
    }
    chosen?.let { cell ->
        val other = if (holding) settings.taps else settings.holds
        ActionSheet(
            cell = cell,
            taps = grid,
            otherHasMenu = other.hasMenu,
            holding = holding,
            onPick = {
                val new = grid.with(cell, it, requireMenu = !other.hasMenu)
                onChange(if (holding) settings.copy(holds = new) else settings.copy(taps = new))
                chosen = null
            },
            onDismiss = { chosen = null },
        )
    }
}

/** The page in small. */
@Composable
private fun Cells(taps: TapGrid, colored: (TapAction) -> Boolean, chosen: Int?, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = accents
    val places = stringArrayResource(R.array.tap_cells)
    val shape = forms.card
    Column(
        modifier.fillMaxWidth().height(330.dp).clip(shape).background(scheme.outlineVariant).border(1.5.dp, scheme.onSurface, shape),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        taps.cells.chunked(TapGrid.SIDE).forEachIndexed { row, actions ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                actions.forEachIndexed { column, action ->
                    val cell = row * TapGrid.SIDE + column
                    val name = actionName(action)
                    val color = when {
                        cell == chosen -> scheme.primary
                        colored(action) -> colors.edge
                        else -> scheme.surface
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(color)
                            .clickable(role = Role.Button) { onChoose(cell) }
                            .semantics { contentDescription = places[cell] }
                            .padding(6.dp),
                        Alignment.Center,
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = when {
                                cell == chosen -> scheme.onPrimary
                                action == TapAction.NOTHING -> scheme.onSurfaceVariant
                                else -> scheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionSheet(cell: Int, taps: TapGrid, otherHasMenu: Boolean, holding: Boolean, onPick: (TapAction) -> Unit, onDismiss: () -> Unit) {
    var needsMenu by remember(cell) { mutableStateOf(false) }
    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE)) {
            val place = stringArrayResource(R.array.tap_cells)[cell]
            Text(
                text = if (holding) stringResource(R.string.hold_in_cell, place) else place,
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            TapAction.entries.forEach { action ->
                val selected = action == taps.cells[cell]
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).selectable(selected, role = Role.RadioButton) {
                        if (taps.keepsMenu(cell, action, otherHasMenu)) onPick(action) else needsMenu = true
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = actionName(action),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
            if (needsMenu) {
                Text(
                    text = stringResource(R.string.taps_need_menu),
                    modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun actionName(action: TapAction) = stringResource(
    when (action) {
        TapAction.PREVIOUS_PAGE -> R.string.tap_previous_page
        TapAction.NEXT_PAGE -> R.string.tap_next_page
        TapAction.PREVIOUS_CHAPTER -> R.string.tap_previous_chapter
        TapAction.NEXT_CHAPTER -> R.string.tap_next_chapter
        TapAction.MENU -> R.string.tap_menu
        TapAction.BOOKMARK -> R.string.add_bookmark
        TapAction.FULL_SCREEN -> R.string.full_screen
        TapAction.NOTHING -> R.string.tap_nothing
    },
)
