package com.ann.ebookreader.ui.reader

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.Scale
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LineSlider
import com.ann.ebookreader.ui.home.ReadBar
import com.ann.ebookreader.ui.settings.BookSettingsActions
import com.ann.ebookreader.ui.theme.forms
import kotlinx.coroutines.delay

/** An arrow of the menu, for the chapter or the page beside this one. */
class MenuArrow(@StringRes val label: Int, val enabled: Boolean = true, val onClick: () -> Unit)

/** [isOn] is null for what opens something. The others are switched where they are, and the menu stays, unless [isSwitch] is false. */
class MenuItem(@DrawableRes val icon: Int, @StringRes val label: Int, val isOn: Boolean? = null, val isSwitch: Boolean = isOn != null, val onClick: () -> Unit)

/** Direct page scrubber inside [ReaderMenu]. */
class PageSlider(val page: Int, val pageCount: Int, val fromRight: Boolean = false, val onGo: (Int) -> Unit)

/** The dark paper, for this book only as everything in its settings. */
fun nightItem(settings: ReaderSettings, actions: BookSettingsActions) =
    MenuItem(R.drawable.ic_night, R.string.night, isOn = settings.colors.dark) { actions.onChange(settings.toggleNight()) }

fun fullScreenItem(settings: ReaderSettings, actions: BookSettingsActions) =
    MenuItem(R.drawable.ic_full_screen, R.string.full_screen, isOn = settings.fullScreen, onClick = actions.onFullScreen)

/**
 * Compact paper-blended bottom bar for the open book: [title] and [place] between the arrows,
 * an optional direct [pageSlider], a single row of core [items], and an expandable drawer for [moreItems].
 * On its side the phone has room for one scrolling row with all items.
 */
@Composable
fun ReaderMenu(
    title: String,
    place: String?,
    previous: MenuArrow,
    next: MenuArrow,
    isWide: Boolean,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    pageSlider: PageSlider? = null,
    moreItems: List<MenuItem> = emptyList(),
) {
    val scheme = MaterialTheme.colorScheme
    val panel = paperPanelColor()
    val ink = scheme.onBackground
    val muted = ink.copy(alpha = 0.68f)
    var expanded by remember { mutableStateOf(false) }

    // Track scrubbed page locally so the label updates instantly while dragging and commits smoothly.
    var shownPage by remember(pageSlider?.pageCount) { mutableIntStateOf(pageSlider?.page ?: 1) }
    LaunchedEffect(pageSlider?.page) {
        if (pageSlider != null) shownPage = pageSlider.page
    }
    LaunchedEffect(shownPage, pageSlider) {
        if (pageSlider != null && shownPage != pageSlider.page) {
            delay(120)
            pageSlider.onGo(shownPage)
        }
    }

    val livePlace = when {
        pageSlider != null && pageSlider.pageCount > 1 && shownPage != pageSlider.page ->
            stringResource(R.string.place, shownPage, pageSlider.pageCount)
        else -> place
    }

    BottomPanel(modifier, color = panel, contentColor = ink) {
        if (isWide) {
            val all = items + moreItems
            Row(Modifier.bottomBarPadding().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Place(title, livePlace, previous, next, muted, Modifier.width(230.dp))
                BoxWithConstraints(Modifier.weight(1f)) {
                    val each = ((maxWidth - GAP * (all.size - 1)) / all.size).takeIf { it >= NARROWEST } ?: 92.dp
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(GAP), Alignment.CenterVertically) {
                        all.forEach { item -> PrimaryItem(item, ink, Modifier.width(each).heightIn(min = 58.dp)) }
                    }
                }
            }
            return@BottomPanel
        }
        Column(Modifier.bottomBarPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Place(title, livePlace, previous, next, muted, Modifier.fillMaxWidth())
            if (pageSlider != null && pageSlider.pageCount > 1) {
                val scale = remember(pageSlider.pageCount) { Scale(1..pageSlider.pageCount, 1) }
                LineSlider(
                    name = stringResource(R.string.go_to_page),
                    value = shownPage.coerceIn(1, pageSlider.pageCount),
                    scale = scale,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    fromRight = pageSlider.fromRight,
                    accent = scheme.primary,
                    track = ink.copy(alpha = 0.16f),
                    ring = panel,
                    onChange = { shownPage = it },
                )
            } else {
                val below = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
                if (progress == null) HorizontalDivider(below, color = ink.copy(alpha = 0.12f)) else ReadBar(progress, below)
            }

            // Single compact row of core actions + optional "Thêm" toggle
            val hasMoreActive = moreItems.any { it.isOn == true }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                items.forEach { item ->
                    PrimaryItem(item, ink, Modifier.weight(1f).heightIn(min = 60.dp))
                }
                if (moreItems.isNotEmpty()) {
                    MoreButton(
                        expanded = expanded,
                        hasActive = hasMoreActive,
                        ink = ink,
                        modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                        onClick = { expanded = !expanded },
                    )
                }
            }

            AnimatedVisibility(visible = expanded && moreItems.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = ink.copy(alpha = 0.10f))
                    moreItems.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { item -> SecondaryItem(item, ink, scheme.background, Modifier.weight(1f)) }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Place(title: String, place: String?, previous: MenuArrow, next: MenuArrow, muted: Color, modifier: Modifier) {
    Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_back, previous.label, previous.onClick, enabled = previous.enabled)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            place?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontSize = 11.sp, color = muted, maxLines = 1) }
        }
        IconAction(R.drawable.ic_next, next.label, next.onClick, enabled = next.enabled)
    }
}

@Composable
private fun PrimaryItem(item: MenuItem, ink: Color, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isOn = item.isOn == true
    val touch = when {
        item.isOn == null -> Modifier.clickable(role = Role.Button, onClick = item.onClick)
        item.isSwitch -> Modifier.toggleable(isOn, role = Role.Switch) { item.onClick() }
        else -> Modifier.selectable(isOn, role = Role.Button, onClick = item.onClick)
    }
    val tint = if (isOn) scheme.primary else ink
    Column(
        modifier
            .clip(forms.button)
            .background(if (isOn) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .then(touch)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(item.icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
        Text(
            text = stringResource(item.label),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoreButton(expanded: Boolean, hasActive: Boolean, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (expanded || hasActive) scheme.primary else ink
    Column(
        modifier
            .clip(forms.button)
            .background(if (expanded) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Box {
            Icon(painterResource(R.drawable.ic_more), contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
            if (hasActive && !expanded) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-2).dp)
                        .size(7.dp)
                        .background(scheme.primary, CircleShape),
                )
            }
        }
        Text(
            text = stringResource(if (expanded) R.string.less else R.string.more),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (expanded || hasActive) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun SecondaryItem(item: MenuItem, ink: Color, pillBackground: Color, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isOn = item.isOn == true
    val touch = when {
        item.isOn == null -> Modifier.clickable(role = Role.Button, onClick = item.onClick)
        item.isSwitch -> Modifier.toggleable(isOn, role = Role.Switch) { item.onClick() }
        else -> Modifier.selectable(isOn, role = Role.Button, onClick = item.onClick)
    }
    val tint = if (isOn) scheme.primary else ink
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(forms.button)
            .background(if (isOn) scheme.primary.copy(alpha = 0.15f) else pillBackground)
            .then(touch)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(item.icon), contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
        Text(
            text = stringResource(item.label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val GAP = 4.dp

/** For the words below the pictures. */
private val NARROWEST = 66.dp
