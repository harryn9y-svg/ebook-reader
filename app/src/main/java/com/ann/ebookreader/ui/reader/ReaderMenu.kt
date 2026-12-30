package com.ann.ebookreader.ui.reader

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.home.ReadBar
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** An arrow of the menu, for the chapter or the page beside this one. */
class MenuArrow(@StringRes val label: Int, val enabled: Boolean = true, val onClick: () -> Unit)

/** [isOn] is null for what opens something. The others are switched where they are, and the menu stays, unless [isSwitch] is false. */
class MenuItem(@DrawableRes val icon: Int, @StringRes val label: Int, val isOn: Boolean? = null, val isSwitch: Boolean = isOn != null, val onClick: () -> Unit)

/** The dark paper, for this book only as everything in its settings. */
fun nightItem(settings: ReaderSettings, actions: BookSettingsActions) =
    MenuItem(R.drawable.ic_night, R.string.night, isOn = settings.colors.dark) { actions.onChange(settings.toggleNight()) }

fun fullScreenItem(settings: ReaderSettings, actions: BookSettingsActions) =
    MenuItem(R.drawable.ic_full_screen, R.string.full_screen, isOn = settings.fullScreen, onClick = actions.onFullScreen)

/**
 * All that can be done with the open book, at the bottom of the screen: [title] and [place] between the arrows
 * to the left and to the right, and the [items] below. On its side the phone has room for one row, which scrolls.
 */
@Composable
fun ReaderMenu(title: String, place: String?, previous: MenuArrow, next: MenuArrow, isWide: Boolean, items: List<MenuItem>, modifier: Modifier = Modifier, progress: Float? = null) {
    val scheme = MaterialTheme.colorScheme
    BottomPanel(modifier) {
        if (isWide) {
            Row(Modifier.bottomBarPadding().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Place(title, place, previous, next, Modifier.width(230.dp))
                BoxWithConstraints(Modifier.weight(1f)) {
                    // All of them at once where they fit, as nothing tells that there are more.
                    val each = ((maxWidth - GAP * (items.size - 1)) / items.size).takeIf { it >= NARROWEST } ?: 92.dp
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(GAP), Alignment.CenterVertically) {
                        items.forEachIndexed { i, item -> Item(item, Modifier.width(each).heightIn(min = 60.dp), i) }
                    }
                }
            }
            return@BottomPanel
        }
        Column(Modifier.bottomBarPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Place(title, place, previous, next, Modifier.fillMaxWidth())
            val below = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
            if (progress == null) HorizontalDivider(below, color = scheme.outlineVariant) else ReadBar(progress, below)
            val columns = if (items.size <= 6 || items.size == 9) 3 else 4
            Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                items.chunked(columns).forEachIndexed { line, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                        row.forEachIndexed { i, item -> Item(item, Modifier.weight(1f).heightIn(min = 76.dp), line * columns + i) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Place(title: String, place: String?, previous: MenuArrow, next: MenuArrow, modifier: Modifier) {
    Row(modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_back, previous.label, previous.onClick, enabled = previous.enabled)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            place?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }
        IconAction(R.drawable.ic_next, next.label, next.onClick, enabled = next.enabled)
    }
}

@Composable
private fun Item(item: MenuItem, modifier: Modifier, index: Int) {
    val touch = when {
        item.isOn == null -> Modifier.clickable(role = Role.Button, onClick = item.onClick)
        item.isSwitch -> Modifier.toggleable(item.isOn, role = Role.Switch) { item.onClick() }
        else -> Modifier.selectable(item.isOn, role = Role.Button, onClick = item.onClick)
    }
    Column(
        modifier
            .clip(forms.button)
            .background(if (item.isOn == true && accents.look != AppLook.WOOD) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .then(touch)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        ItemIcon(item, index)
        Text(stringResource(item.label), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Each look has its own way to hold the pictures. */
@Composable
private fun ItemIcon(item: MenuItem, index: Int) {
    val colors = accents
    val icon = painterResource(item.icon)
    when (colors.look) {
        AppLook.SOFT -> {
            val tiles = listOf(colors.reading, colors.finished, colors.all, colors.block)
            val tile = tiles[index % tiles.size]
            Box(Modifier.size(44.dp).background(tile, RoundedCornerShape(16.dp)), Alignment.Center) {
                Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = if (tile == colors.block) colors.onBlock else colors.onCount)
            }
        }
        AppLook.LAMP -> Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = colors.main)
        AppLook.WOOD -> {
            val isOn = item.isOn == true
            Box(Modifier.size(44.dp, 40.dp).background(if (isOn) colors.spark else Color.Transparent).border(forms.line, colors.line), Alignment.Center) {
                Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = if (isOn) WOOD_INK else colors.ink)
            }
        }
    }
}

private val GAP = 4.dp

/** For the words below the pictures. */
private val NARROWEST = 66.dp
