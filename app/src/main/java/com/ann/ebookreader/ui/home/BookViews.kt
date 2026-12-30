package com.ann.ebookreader.ui.home

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.Progress
import com.ann.ebookreader.library.ReadState
import com.ann.ebookreader.library.ReadStates
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.theme.LabelColors
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline
import kotlin.math.abs

/** How a book looks on the shelf, in lists and at the top of the library. */

private const val COVER_RATIO = 104f / 154f

private class LoadedCover(val picture: Bitmap?)

/** The picture on the book, or a plain card with its title, in fewer words when it is [small]. */
@Composable
fun Cover(
    book: StoredBook,
    covers: Covers,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    wide: Boolean = false,
) {
    val loaded by produceState(covers.cached(book, wide)?.let(::LoadedCover), book.id, wide) {
        if (value == null) value = LoadedCover(runCatching { covers.load(book, wide) }.getOrNull())
    }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.clip(forms.cover).background(scheme.outlineVariant)) {
        val now = loaded
        val picture = now?.picture
        when {
            now == null -> Unit
            picture == null -> CoverCard(book, small)
            else -> Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        CoverEdge()
    }
}

@Composable
private fun BoxScope.CoverEdge() {
    val isInk = accents.look == AppLook.WOOD
    val color = if (isInk) accents.line else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Box(Modifier.matchParentSize().border(if (isInk) 2.dp else 1.dp, color, forms.cover))
}

/** The whole cover, as large as [width] and [maxHeight] allow. */
@Composable
fun LargeCover(book: StoredBook, covers: Covers, width: Dp, maxHeight: Dp, modifier: Modifier = Modifier) {
    val loaded by produceState(covers.cached(book)?.let(::LoadedCover), book.id) {
        if (value == null) value = LoadedCover(runCatching { covers.load(book) }.getOrNull())
        // The small one is there at once, but not sharp at this size.
        if (value?.picture != null) covers.large(book)?.let { value = LoadedCover(it) }
    }
    val now = loaded
    val picture = now?.picture
    val ratio = if (picture == null) width / maxHeight else picture.width.toFloat() / picture.height
    val shownWidth = minOf(width, maxHeight * ratio)
    Box(modifier.size(shownWidth, shownWidth / ratio).clip(forms.cover).background(MaterialTheme.colorScheme.outlineVariant)) {
        when {
            now == null -> Unit
            picture == null -> CoverCard(book, small = false)
            else -> Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        CoverEdge()
    }
}

/** The paper and the ink of a book without a cover. */
internal fun cardColors(title: String): Pair<Color, Color> = CARDS[Math.floorMod(title.hashCode(), CARDS.size)]

@Composable
private fun CoverCard(book: StoredBook, small: Boolean) {
    val (paper, ink) = cardColors(book.title)
    if (small) {
        // No word fits, but books beside each other can still be told apart.
        Box(Modifier.fillMaxSize().background(paper), Alignment.Center) {
            Text(
                text = book.title.firstOrNull(Char::isLetterOrDigit)?.uppercase().orEmpty(),
                modifier = Modifier.clearAndSetSemantics {},
                color = ink,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        return
    }
    Column(Modifier.fillMaxSize().background(paper).padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = book.title,
            color = ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = book.author.orEmpty(),
            color = ink,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private fun card(paper: Long, darkText: Boolean = false) = Color(paper) to (if (darkText) Color(0xFF1C1B18) else Color(0xFFFAF6EC))

private val CARDS = listOf(
    card(0xFF1F3A4D), card(0xFFB23A2B), card(0xFF161616), card(0xFFE6B93F, true), card(0xFF33473A), card(0xFFC8CCD0, true),
    card(0xFF6D4A5E), card(0xFFA9C3CF, true), card(0xFF3D3F63), card(0xFF8D3A34), card(0xFFD98A3D, true), card(0xFF2F5D6B),
)

@Composable
fun progressText(progress: Progress?): String = when {
    progress == null -> stringResource(R.string.not_started)
    progress.isFinished -> stringResource(R.string.state_finished)
    else -> "${progress.percent}%"
}

/** Whether a book was read: a word on its own color. */
@Composable
fun StateLabel(book: StoredBook, states: ReadStates, modifier: Modifier = Modifier) = when (states[book]) {
    ReadState.UNREAD -> Label(stringResource(R.string.state_unread), accents.unreadLabel, modifier)
    ReadState.READING -> Label(stringResource(R.string.state_reading_percent, states.percent(book)), accents.readingLabel, modifier)
    ReadState.FINISHED -> Label(stringResource(R.string.state_finished), accents.finishedLabel, modifier)
}

/** The same on a cover, where there is less room: most books are unread and need no word for it. */
@Composable
private fun CoverLabel(book: StoredBook, states: ReadStates, modifier: Modifier = Modifier) {
    val state = states[book]
    if (state == ReadState.UNREAD) return
    val said = if (state == ReadState.READING) stringResource(R.string.state_reading_percent, states.percent(book)) else stringResource(R.string.state_finished)
    val spoken = modifier.clearAndSetSemantics { contentDescription = said }
    if (state == ReadState.READING) {
        Label(stringResource(R.string.percent, states.percent(book)), accents.readingLabel, spoken)
    } else {
        val colors = accents.finishedLabel
        Icon(painterResource(R.drawable.ic_check), contentDescription = null, spoken.labelled(colors).padding(horizontal = 5.dp, vertical = 2.dp).size(16.dp), tint = colors.ink)
    }
}

@Composable
private fun Label(text: String, colors: LabelColors, modifier: Modifier) = Text(
    text = text,
    modifier = modifier.labelled(colors).padding(horizontal = 8.dp, vertical = 2.dp),
    color = colors.ink,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.SemiBold,
)

@Composable
private fun Modifier.labelled(colors: LabelColors): Modifier {
    val label = background(colors.paper, forms.label)
    return if (accents.look == AppLook.WOOD) label.border(2.dp, WOOD_INK, forms.label) else label
}

/** How much was read, from 0 to 1. The words beside it say the same. */
@Composable
fun ReadBar(fraction: Float, modifier: Modifier = Modifier) {
    val colors = accents
    val forms = forms
    Box(modifier.fillMaxWidth().height(forms.barHeight).clip(forms.bar).background(colors.track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(colors.main, forms.bar))
        if (colors.look == AppLook.WOOD) Box(Modifier.matchParentSize().border(2.dp, colors.line))
    }
}

/** A book on the shelf. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookTile(book: StoredBook, states: ReadStates, covers: Covers, onOpen: () -> Unit, onMore: () -> Unit) {
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = onMore)) {
        // A book without a picture has its title on the cover too, which should not be read out twice.
        // The label is on the cover, as a third of the screen has no room for it beside the title.
        Box {
            Cover(book, covers, Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clearAndSetSemantics {})
            CoverLabel(book, states, Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        // Three lines, as the volumes of a series often differ only at the end.
        Text(
            text = book.title,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A collection on the shelf: its first books beside each other on a tile, whose color changes with [index]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionTile(name: String, index: Int, books: List<StoredBook>, states: ReadStates, covers: Covers, onOpen: () -> Unit, onMore: (() -> Unit)?) {
    val finished = remember(books, states) { states.finishedOf(books) }
    val colors = accents
    Column(Modifier.combinedClickable(onClick = onOpen, onLongClick = onMore)) {
        val paper = when (colors.look) {
            AppLook.LAMP -> colors.panel
            else -> if (index % 2 == 0) colors.reading else colors.all
        }
        val edge = if (outline == null) Modifier else Modifier.border(forms.line, colors.line, forms.card)
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(TILE_RATIO).clip(forms.card).background(paper).then(edge).clearAndSetSemantics {}) {
            val part = maxWidth / 167
            val shown = books.take(3)
            val leans = colors.look != AppLook.LAMP
            // One or two stand in the middle.
            val first = (167 - 66 - 36 * (shown.size - 1)) / 2
            shown.forEachIndexed { i, book ->
                val side = i - (shown.size - 1) / 2f
                Cover(
                    book = book,
                    covers = covers,
                    modifier = Modifier
                        .offset(part * (first + 36 * i), part * (16 + 6 * abs(side)))
                        .rotate(if (leans) 7 * side else 0f)
                        .size(part * 66, part * 98),
                    small = true,
                )
            }
        }
        Text(
            text = name,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when (finished) {
                0 -> stringResource(R.string.book_count, books.size)
                books.size -> stringResource(R.string.collection_finished, finished)
                else -> stringResource(R.string.collection_some_finished, finished, books.size)
            },
            modifier = Modifier.padding(top = 3.dp, bottom = 6.dp),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        ReadBar(remember(books, states) { states.fraction(books) })
    }
}

/** A book in a list, with its state at the end of the title's line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookRow(book: StoredBook, states: ReadStates, covers: Covers, onOpen: () -> Unit, onMore: () -> Unit, side: Dp = 0.dp) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onMore).padding(horizontal = side, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, covers, Modifier.size(60.dp, 88.dp), small = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = book.title,
                    modifier = Modifier.weight(1f),
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                StateLabel(book, states)
            }
            if (states[book] == ReadState.READING) ReadBar(states.fraction(book))
        }
    }
}

/** Floats over the bottom of a shelf and leads straight back into a book. */
@Composable
fun GoOnBar(book: StoredBook, states: ReadStates, covers: Covers, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val colors = accents
    val isInk = colors.look == AppLook.WOOD
    Surface(
        onClick = onOpen,
        modifier = modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 20.dp).fillMaxWidth()
            .then(if (isInk) Modifier.drawBehind { translate(5.dp.toPx(), 5.dp.toPx()) { drawRect(colors.block) } } else Modifier),
        shape = forms.goOn,
        color = colors.goOn,
        contentColor = colors.onGoOn,
        border = outline,
        shadowElevation = if (isInk) 0.dp else 8.dp,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(book, covers, Modifier.size(36.dp, 54.dp), small = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.go_on_reading), fontSize = 13.sp, lineHeight = 17.sp, color = colors.onGoOn.copy(alpha = 0.85f))
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (states[book] == ReadState.READING) {
                Text("${states.percent(book)}%", style = MaterialTheme.typography.titleLarge, fontSize = 19.sp, color = colors.goOnSpark)
            }
        }
    }
}

/** What a list keeps free at its end, so that the bar does not cover the last book. */
val GO_ON_SPACE = 112.dp

private const val TILE_RATIO = 167f / 134f

/** A line in the lists of books that are being read or finished. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryRow(
    book: StoredBook,
    title: String,
    detail: String?,
    end: String,
    covers: Covers,
    onOpen: () -> Unit,
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier,
    side: Dp = 0.dp,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onMore).padding(horizontal = side, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, covers, Modifier.size(44.dp, 64.dp), small = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(end, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}
