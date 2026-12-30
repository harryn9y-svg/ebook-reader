package com.ann.ebookreader.ui.progress

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.Progress
import com.ann.ebookreader.progress.DayMark
import com.ann.ebookreader.progress.ReadingStats
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.common.ColorBlock
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.home.Cover
import com.ann.ebookreader.ui.home.ReadBar
import com.ann.ebookreader.ui.home.SwipeBook
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** What was read this week on a block of color, how many books there are, and the last [recent] ones. */
@Composable
fun ReadingProgress(
    stats: ReadingStats,
    recent: List<StoredBook>,
    progress: Map<String, Progress>,
    covers: Covers,
    onOpen: (StoredBook) -> Unit,
    onMore: (StoredBook) -> Unit,
    onFinish: (StoredBook) -> Unit,
    onTakeOff: (StoredBook) -> Unit,
    counts: List<Count>,
    /** Leads to where the goal of a day is chosen. */
    onGoal: () -> Unit,
    /** Beside the days in a row. */
    buttons: @Composable RowScope.() -> Unit,
    /** Below the block. */
    notice: @Composable () -> Unit,
) {
    Box {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Header(stats, onGoal, buttons)
            notice()
            Column(
                Modifier.navigationBarsPadding().padding(top = if (forms.cut > 0.dp) 30.dp else 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Counts(counts)
                if (recent.isNotEmpty()) Recent(recent, progress, covers, onOpen, onMore, onFinish, onTakeOff)
            }
        }
        // Keeps the clock readable once the block is scrolled away.
        val behindClock = if (accents.look == AppLook.SOFT) accents.paper else accents.block
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(behindClock))
    }
}

private val EDGE = 20.dp

@Composable
private fun Recent(
    books: List<StoredBook>,
    progress: Map<String, Progress>,
    covers: Covers,
    onOpen: (StoredBook) -> Unit,
    onMore: (StoredBook) -> Unit,
    onFinish: (StoredBook) -> Unit,
    onTakeOff: (StoredBook) -> Unit,
) {
    var swiped by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(if (accents.look == AppLook.SOFT) 8.dp else 0.dp)) {
        Text(
            text = stringResource(R.string.reading_now),
            modifier = Modifier.padding(start = EDGE + 4.dp, end = EDGE, bottom = 2.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        books.forEach { book ->
            key(book.id) {
                // A book that comes back must not come back open.
                fun closing(action: (StoredBook) -> Unit) = {
                    swiped = null
                    action(book)
                }
                SwipeBook(
                    open = swiped == book.id,
                    onSwiped = { swiped = if (it) book.id else null },
                    onFinish = closing(onFinish),
                    onTakeOff = closing(onTakeOff),
                ) { spoken ->
                    ReadingRow(
                        book = book,
                        progress = progress[book.id]?.fraction ?: 0f,
                        covers = covers,
                        onOpen = { if (swiped == null) onOpen(book) else swiped = null },
                        onMore = closing(onMore),
                        modifier = spoken,
                    )
                }
            }
        }
    }
}

/** A number that leads to the books it counts. */
class Count(val number: Int, @StringRes val label: Int, val color: Color, val onClick: () -> Unit)

/** The days in a row, how far today is, and the days of this week. */
@Composable
private fun Header(stats: ReadingStats, onGoal: () -> Unit, buttons: @Composable RowScope.() -> Unit) {
    val colors = accents
    when (colors.look) {
        AppLook.SOFT -> ColorBlock {
            StreakLine(stats, buttons, Modifier.padding(start = EDGE + 4.dp, end = 12.dp, top = 8.dp))
            Column(
                Modifier.padding(start = EDGE, end = EDGE, top = 8.dp).fillMaxWidth().background(colors.block, RoundedCornerShape(32.dp))
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 16.dp),
            ) {
                Today(stats, onGoal, Modifier.padding(horizontal = 4.dp))
                WeekDays(stats, Modifier.padding(top = 4.dp))
            }
        }
        AppLook.LAMP -> ColorBlock(light = true) {
            Row(Modifier.fillMaxWidth().padding(end = 12.dp, top = 8.dp), horizontalArrangement = Arrangement.End, content = buttons)
            Row(Modifier.padding(horizontal = SIDE).offset(y = (-6).dp), Arrangement.spacedBy(12.dp)) {
                StreakNumber(stats, Modifier.weight(1f, fill = false).alignByBaseline())
                Longest(stats, Modifier.alignByBaseline())
            }
            Today(stats, onGoal, Modifier.padding(horizontal = SIDE))
            WeekDays(stats, Modifier.padding(start = SIDE - 8.dp, end = SIDE - 8.dp, top = 8.dp, bottom = 16.dp))
        }
        AppLook.WOOD -> ColorBlock {
            StreakLine(stats, buttons, Modifier.padding(start = EDGE, end = 12.dp, top = 8.dp))
            Today(stats, onGoal, Modifier.padding(horizontal = EDGE))
            WeekDays(stats, Modifier.padding(start = EDGE - 6.dp, end = EDGE - 6.dp, top = 6.dp, bottom = 14.dp))
        }
    }
}

@Composable
private fun StreakLine(stats: ReadingStats, buttons: @Composable RowScope.() -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
            StreakNumber(stats, Modifier.weight(1f, fill = false).alignByBaseline())
            Longest(stats, Modifier.alignByBaseline())
        }
        buttons()
    }
}

/** Gets smaller when there is little room, as beside the buttons. */
@Composable
private fun StreakNumber(stats: ReadingStats, modifier: Modifier) {
    val style = MaterialTheme.typography.headlineLarge
    BasicText(
        text = stringResource(R.string.days, stats.streak),
        modifier = modifier.semantics { heading() },
        style = style.copy(color = LocalContentColor.current, lineHeight = 1.1.em, letterSpacing = (-0.01).em),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

@Composable
private fun Longest(stats: ReadingStats, modifier: Modifier) =
    Text(stringResource(R.string.longest_streak, stats.longestStreak), modifier, fontSize = 14.sp, lineHeight = 18.sp, color = accents.onBlockMuted, maxLines = 1)

/** How much was read today of what is wanted, which leads to the goal, and all of this week. */
@Composable
private fun Today(stats: ReadingStats, onGoal: () -> Unit, modifier: Modifier) {
    val colors = accents
    // Large letters put the week below the day.
    FlowRow(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Row(
            Modifier.heightIn(min = 48.dp).clickable(onClickLabel = stringResource(R.string.change_goal), role = Role.Button, onClick = onGoal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = if (colors.look == AppLook.LAMP) colors.spark else colors.onBlock
            Text(
                text = stringResource(R.string.today_of_goal, stats.todaySeconds / 60, stats.goal),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
            )
            Icon(painterResource(R.drawable.ic_next), contentDescription = null, Modifier.padding(start = 2.dp).size(16.dp), tint = color)
        }
        Text(
            text = stringResource(R.string.this_week, duration(stats.weekSeconds)),
            modifier = Modifier.align(Alignment.CenterVertically),
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = colors.onBlockMuted,
        )
    }
}

/** A tick for every day on which enough was read. */
@Composable
private fun WeekDays(stats: ReadingStats, modifier: Modifier) {
    val names = stringArrayResource(R.array.weekdays)
    val short = stringArrayResource(R.array.weekdays_short)
    val colors = accents
    Row(modifier.fillMaxWidth()) {
        stats.marks.forEachIndexed { day, mark ->
            val isToday = day == stats.weekday
            val said = stringResource(
                R.string.day_time,
                if (isToday) stringResource(R.string.today) else names[day],
                when {
                    day > stats.weekday -> stringResource(R.string.not_yet)
                    mark == DayMark.MET -> stringResource(R.string.goal_met, duration(stats.week[day]))
                    else -> stringResource(R.string.goal_not_met, duration(stats.week[day]))
                },
            )
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = said },
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DayMarkView(mark, stats.todaySeconds / 60, stats.goal)
                Text(
                    text = short[day],
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isToday) colors.onBlock else colors.onBlockMuted,
                )
            }
        }
    }
}

@Composable
private fun Counts(counts: List<Count>) {
    val colors = accents
    val isLamp = colors.look == AppLook.LAMP
    val row = Modifier.padding(horizontal = if (isLamp) SIDE else EDGE).height(IntrinsicSize.Max)
    if (isLamp) {
        Column {
            Row(row) {
                counts.forEachIndexed { i, count ->
                    if (i > 0) VerticalDivider(Modifier.padding(top = 4.dp, bottom = 4.dp, end = 16.dp), color = colors.line)
                    CountText(count, Alignment.Start, Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = count.onClick))
                }
            }
            HorizontalDivider(Modifier.padding(start = SIDE, end = SIDE, top = 12.dp), color = colors.line)
        }
        return
    }
    val isInk = colors.look == AppLook.WOOD
    Row(row, horizontalArrangement = Arrangement.spacedBy(if (isInk) 14.dp else 10.dp)) {
        for (count in counts) {
            val paper = if (isInk) {
                // The color was printed a little beside its outline.
                val color = count.color
                Modifier.drawBehind { translate(5.dp.toPx(), 5.dp.toPx()) { drawRect(color) } }.border(forms.line, colors.line)
            } else {
                Modifier.clip(forms.tile).background(count.color)
            }
            CountText(
                count = count,
                align = if (isInk) Alignment.Start else Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).fillMaxHeight().then(paper).clickable(role = Role.Button, onClick = count.onClick)
                    .padding(horizontal = if (isInk) 11.dp else 4.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun CountText(count: Count, align: Alignment.Horizontal, modifier: Modifier) {
    val colors = accents
    // On paper as well as on its color the number is ink; by night the color covers only a part of the wooden tile.
    Column(modifier, horizontalAlignment = align) {
        Text("${count.number}", style = MaterialTheme.typography.headlineMedium, fontSize = 27.sp, lineHeight = 32.sp, color = colors.onCount)
        Text(stringResource(count.label), textAlign = if (align == Alignment.CenterHorizontally) TextAlign.Center else null, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (colors.look == AppLook.LAMP) null else FontWeight.Medium, color = if (colors.look == AppLook.LAMP) colors.muted else colors.onCount)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadingRow(book: StoredBook, progress: Float, covers: Covers, onOpen: () -> Unit, onMore: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = accents
    val isSoft = colors.look == AppLook.SOFT
    val percent = stringResource(R.string.percent, (progress * 100).toInt())
    val card = if (isSoft) Modifier.padding(horizontal = EDGE).clip(forms.card).background(colors.panel) else Modifier
    val inside = if (isSoft) Modifier.padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp) else Modifier.padding(horizontal = if (colors.look == AppLook.LAMP) SIDE else EDGE, vertical = 7.dp)
    Row(
        modifier.fillMaxWidth().then(card).combinedClickable(onClick = onOpen, onLongClick = onMore).then(inside),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isSoft) 14.dp else 16.dp),
    ) {
        Cover(book, covers, Modifier.size(if (isSoft) 54.dp else 62.dp, if (isSoft) 80.dp else 92.dp), small = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, fontSize = 17.sp, lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            book.author?.let { Text(it, fontSize = 14.sp, lineHeight = 18.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (!isSoft) {
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    ReadBar(progress, Modifier.weight(1f))
                    Text(percent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (colors.look == AppLook.LAMP) colors.main else colors.ink)
                }
            }
        }
        if (isSoft) {
            Box(Modifier.size(50.dp), Alignment.Center) {
                Ring(progress, colors.main, colors.track, 6.dp)
                Text(percent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun duration(seconds: Int): String {
    val minutes = seconds / 60
    return if (minutes < 60) stringResource(R.string.minutes, minutes) else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)
}
