package com.ann.ebookreader.ui.common

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.settings.Scale
import com.ann.ebookreader.ui.theme.LocalWarmLight
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.litBy
import com.ann.ebookreader.ui.theme.outline
import com.ann.ebookreader.ui.theme.sheetEdge

/** The building blocks shared by every screen. Rows bring no side padding, their screen does. */

val ROW_HEIGHT = 48.dp
val SIDE = 24.dp

/** A panel at the bottom that leaves the page above it undimmed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = 480.dp,
        shape = forms.sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = Color.Transparent,
        dragHandle = null,
    ) {
        Column(Modifier.litBy(LocalWarmLight.current).sheetEdge().navigationBarsPadding().padding(top = 10.dp + forms.cut, bottom = 12.dp), content = content)
    }
}

/** A bar at the bottom while a book is open. [content] keeps out of the edges of the screen itself. */
@Composable
fun BottomPanel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = color,
        contentColor = contentColor,
        shape = forms.sheet,
        shadowElevation = if (forms.cut > 0.dp) 0.dp else 8.dp,
    ) { Box(Modifier.sheetEdge().padding(top = forms.cut), propagateMinConstraints = true) { content() } }
}

/** Header of a screen about the open book. The others have a [BlockHeader]. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_back, R.string.back, onBack)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A grouped surface card for related settings rows, respecting the active look's shape and outline. */
@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = forms.card,
        color = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
        border = outline ?: BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), content = content)
    }
}

/** Words to choose or to tap, in the main color when chosen. */
@Composable
fun Choice(
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.heightIn(min = 44.dp).selectable(selected = selected, role = role, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** One of a few words of which the chosen one stands out as the look has it. [onBlock] on the colored top of a screen. */
@Composable
fun Chip(name: String, selected: Boolean, modifier: Modifier = Modifier, role: Role = Role.Tab, onBlock: Boolean = false, onClick: () -> Unit) {
    val colors = accents
    val quiet = if (onBlock) colors.onBlockMuted else colors.muted
    // The lamp only lights the word.
    val fill = when (colors.look) {
        AppLook.SOFT -> colors.main
        AppLook.LAMP -> Color.Transparent
        AppLook.WOOD -> colors.spark
    }
    val ink = when (colors.look) {
        AppLook.SOFT -> colors.onMain
        AppLook.LAMP -> if (onBlock) colors.spark else colors.main
        AppLook.WOOD -> WOOD_INK
    }
    val line = if (colors.look != AppLook.WOOD || !selected) Color.Transparent else if (onBlock) WOOD_INK else colors.line
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(forms.chip)
            .background(if (selected) fill else Color.Transparent)
            .border(forms.line, line, forms.chip)
            .selectable(selected = selected, role = role, onClick = onClick)
            .padding(horizontal = if (colors.look == AppLook.LAMP) 10.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium.takeIf { colors.look != AppLook.LAMP },
            color = if (selected) ink else quiet,
            maxLines = 1,
        )
    }
}

/** Scrolls where large letters leave no room for all of them. */
@Composable
fun <T> Tabs(
    tabs: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier,
    onBlock: Boolean = false,
    onSelect: (T) -> Unit,
) {
    // Without a filled chip the first word stands where everything else begins.
    val shift = if (accents.look == AppLook.LAMP) (-10).dp else 0.dp
    Row(modifier.offset(x = shift).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        tabs.forEach { (tab, name) -> Chip(name, tab == selected, onBlock = onBlock) { onSelect(tab) } }
    }
}

/** A few words side by side of which one is chosen. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T?, modifier: Modifier = Modifier, enabled: Boolean = true, onSelect: (T) -> Unit) {
    val colors = accents
    val look = colors.look
    val frame = when (look) {
        AppLook.SOFT -> Modifier.background(colors.track, forms.segments).padding(3.dp)
        AppLook.LAMP -> Modifier.border(1.dp, colors.line, forms.segments).padding(2.dp)
        AppLook.WOOD -> Modifier.border(forms.line, colors.line)
    }
    Row(modifier.alpha(if (enabled) 1f else 0.4f).then(frame).selectableGroup()) {
        for ((option, name) in options) {
            val isChosen = option == selected
            val fill = when {
                !isChosen -> Color.Transparent
                look == AppLook.SOFT -> colors.main
                look == AppLook.LAMP -> colors.track
                else -> colors.spark
            }
            val ink = when {
                !isChosen -> colors.muted
                look == AppLook.SOFT -> colors.onMain
                look == AppLook.LAMP -> colors.main
                else -> WOOD_INK
            }
            Box(
                Modifier
                    .clip(forms.segment)
                    .background(fill)
                    .selectable(isChosen, enabled = enabled, role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 36.dp)
                    .padding(horizontal = if (options.size > 2) 10.dp else 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = if (isChosen) FontWeight.SemiBold else null, color = ink, maxLines = 1)
            }
        }
    }
}

/** A label with a few words to choose from at its right, or below it when they leave too little room for it. */
@Composable
fun <T> OptionRow(label: String, options: List<Pair<T, String>>, selected: T?, enabled: Boolean = true, onSelect: (T) -> Unit) {
    Layout(
        content = {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Segments(options, selected, enabled = enabled, onSelect = onSelect)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    ) { (text, segments), constraints ->
        val gap = 12.dp.roundToPx()
        val choices = segments.measure(Constraints(maxWidth = constraints.maxWidth))
        val left = constraints.maxWidth - choices.width - gap
        val isBeside = left >= minOf(text.maxIntrinsicWidth(Constraints.Infinity), constraints.maxWidth * 2 / 5)
        val name = text.measure(Constraints(maxWidth = if (isBeside) left else constraints.maxWidth))
        val least = (ROW_HEIGHT - 10.dp).roundToPx()
        if (isBeside) {
            val height = maxOf(name.height, choices.height, least)
            layout(constraints.maxWidth, height) {
                name.placeRelative(0, (height - name.height) / 2)
                choices.placeRelative(constraints.maxWidth - choices.width, (height - choices.height) / 2)
            }
        } else {
            val between = 6.dp.roundToPx()
            layout(constraints.maxWidth, name.height + between + choices.height) {
                name.placeRelative(0, 0)
                choices.placeRelative(0, name.height + between)
            }
        }
    }
}

/** A row that leads somewhere else. Without an [icon] it does at once what it says. */
@Composable
fun LinkRow(
    label: String,
    value: String = "",
    @DrawableRes icon: Int? = R.drawable.ic_next,
    color: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = color)
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

/** A number that opens the list of all its values, already scrolled to the one in use. */
@Composable
fun NumberRow(@StringRes label: Int, value: Int, scale: Scale, shown: (Int) -> String = Int::toString, onChange: (Int) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .clickable(onClickLabel = stringResource(R.string.choose_number), role = Role.DropdownList) { isOpen = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(shown(value), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Icon(painterResource(R.drawable.ic_expand), contentDescription = null, modifier = Modifier.size(16.dp))
            }
            if (isOpen) {
                NumberList(value, scale, shown, onDismiss = { isOpen = false }) {
                    isOpen = false
                    onChange(it)
                }
            }
        }
    }
}

/** All values of [scale] in a menu that belongs to the box it is in. */
@Composable
fun NumberList(value: Int, scale: Scale, shown: (Int) -> String, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    // The value in use starts in the middle.
    val start = with(LocalDensity.current) { (NUMBER_HEIGHT * scale.values.indexOf(value) - (LIST_HEIGHT - NUMBER_HEIGHT) / 2).roundToPx() }
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        modifier = Modifier.litBy(LocalWarmLight.current).width(132.dp).heightIn(max = LIST_HEIGHT + LIST_PADDING * 2),
        scrollState = rememberScrollState(start.coerceAtLeast(0)),
        shape = forms.menu,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        border = outline ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        for (number in scale.values) {
            val selected = number == value
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(NUMBER_HEIGHT)
                    .selectable(selected, role = Role.RadioButton) { onPick(number) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = shown(number),
                    modifier = Modifier.weight(1f),
                    fontSize = 16.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
                if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private val NUMBER_HEIGHT = 44.dp
private val LIST_HEIGHT = 228.dp

/** What Material leaves above and below the entries of a menu. */
private val LIST_PADDING = 8.dp

/** A direct slider row with a tappable value badge that also opens [NumberList] for exact selection. */
@Composable
fun SliderRow(
    @StringRes label: Int,
    value: Int,
    scale: Scale,
    shown: (Int) -> String = Int::toString,
    onChange: (Int) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val name = stringResource(label)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Box {
                Row(
                    Modifier
                        .clip(forms.chip)
                        .clickable(onClickLabel = stringResource(R.string.choose_number), role = Role.DropdownList) { isOpen = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = shown(value),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                    Icon(
                        painterResource(R.drawable.ic_expand),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (isOpen) {
                    NumberList(value, scale, shown, onDismiss = { isOpen = false }) {
                        isOpen = false
                        onChange(it)
                    }
                }
            }
        }
        LineSlider(name, value, scale, onChange = onChange)
    }
}

/** A clean slider with an active track and a thumb; a vertical drag still scrolls the screen. */
@Composable
fun LineSlider(
    name: String,
    value: Int,
    scale: Scale,
    modifier: Modifier = Modifier,
    /** Starts at the right, for books read that way. */
    fromRight: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.outlineVariant,
    ring: Color = MaterialTheme.colorScheme.surfaceContainer,
    onChange: (Int) -> Unit,
) {
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), scale.range.first.toFloat()..scale.range.last.toFloat())
                setProgress { target ->
                    change(scale.clamp(Math.round(target)))
                    true
                }
            }
            .pointerInput(scale.range, scale.step, fromRight) {
                fun show(x: Float) {
                    val inset = DOT.toPx()
                    val new = scale.at(((if (fromRight) size.width - x else x) - inset) / (size.width - 2 * inset))
                    if (new != now) change(new)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { point, _ -> point.consume() }
                    if (drag == null) {
                        // Lifted without moving: a tap. Taken over by a scroll: nothing.
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) show(down.position.x)
                        return@awaitEachGesture
                    }
                    show(drag.position.x)
                    horizontalDrag(drag.id) { point ->
                        point.consume()
                        show(point.position.x)
                    }
                }
            },
    ) {
        val radius = DOT.toPx()
        val stroke = 4.dp.toPx()
        val along = scale.along(value)
        val x = radius + (if (fromRight) 1 - along else along) * (size.width - 2 * radius)
        drawLine(track, Offset(radius, center.y), Offset(size.width - radius, center.y), stroke, StrokeCap.Round)
        val activeStart = if (fromRight) x else radius
        val activeEnd = if (fromRight) size.width - radius else x
        drawLine(accent, Offset(activeStart, center.y), Offset(activeEnd, center.y), stroke, StrokeCap.Round)
        drawCircle(ring, radius + 2.dp.toPx(), Offset(x, center.y))
        drawCircle(accent, radius, Offset(x, center.y))
    }
}

private val DOT = 8.dp

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.height(ROW_HEIGHT), enabled, shape = forms.button, border = outline, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Text(text, maxLines = 1)
    }
}

@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(ROW_HEIGHT),
        enabled = enabled,
        shape = forms.button,
        border = outline ?: BorderStroke(1.dp, scheme.outline),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { Text(text, color = scheme.onSurface, maxLines = 1) }
}

/** Tells at the bottom of the screen what was just taken away, and offers to bring it back. */
@Composable
fun UndoNotice(text: String, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.navigationBarsPadding().padding(horizontal = SIDE, vertical = 28.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = forms.button,
        color = MaterialTheme.colorScheme.primary,
        border = outline,
    ) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f, fill = false), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 12.dp), Alignment.Center) {
                Text(stringResource(R.string.undo), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** How long something taken away can be brought back. */
const val UNDO_TIME = 5_000L
