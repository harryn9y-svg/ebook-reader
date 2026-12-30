package com.ann.ebookreader.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.ColorFilter
import com.ann.ebookreader.ui.common.MarkedQuote
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.theme.accents

/** The highlights of all books in the library. Each book shows its latest ones until all are asked for. */
@Composable
fun HighlightsScreen(
    highlights: List<Highlight>,
    books: List<StoredBook>,
    covers: Covers,
    onOpen: (Highlight) -> Unit,
    onBack: () -> Unit,
) {
    var color by rememberSaveable { mutableStateOf<HighlightColor?>(null) }
    var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val byId = remember(books) { books.associateBy { it.id } }
    val shown = remember(highlights, byId, color) { Highlights.byBook(highlights, byId.keys, color) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(stringResource(R.string.highlights), onBack) {
                Text(
                    text = stringResource(R.string.highlight_count, shown.sumOf { it.highlights.size }, shown.size),
                    modifier = Modifier.padding(horizontal = SIDE),
                    style = MaterialTheme.typography.labelMedium,
                    color = accents.onBlockMuted,
                )
                ColorFilter(color, Modifier.padding(horizontal = SIDE, vertical = 4.dp), onBlock = true) { color = it }
            }
            if (shown.isEmpty()) {
                Text(
                    text = stringResource(if (color == null) R.string.no_highlights else R.string.no_highlights_color),
                    modifier = Modifier.padding(horizontal = SIDE, vertical = 20.dp),
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + bottom)) {
                for (its in shown) {
                    val book = byId.getValue(its.book)
                    val all = its.highlights.size
                    val folded = all > Highlights.LATEST && its.book !in unfolded
                    item(its.book) { BookHead(book, all, covers) }
                    items(if (folded) its.latest() else its.highlights, key = Highlight::key) { Quote(it) { onOpen(it) } }
                    if (folded) {
                        item(its.book + " more") {
                            Box(
                                Modifier.clickable(role = Role.Button) { unfolded = unfolded + its.book }.heightIn(min = 48.dp).padding(horizontal = SIDE),
                                Alignment.CenterStart,
                            ) {
                                Text(stringResource(R.string.all_highlights, all), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = accents.main)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookHead(book: StoredBook, count: Int, covers: Covers) {
    val author = book.author
    Row(
        Modifier.fillMaxWidth().padding(start = SIDE, end = SIDE, top = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, covers, Modifier.size(width = 44.dp, height = 64.dp), small = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Small(if (author.isNullOrBlank()) stringResource(R.string.highlights_in_book, count) else stringResource(R.string.author_and_highlights, author, count))
        }
    }
}

@Composable
private fun Quote(highlight: Highlight, onClick: () -> Unit) {
    val title = highlight.title
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = SIDE, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MarkedQuote(highlight)
        Small(
            if (title == null) stringResource(R.string.page_number, highlight.page) else stringResource(R.string.chapter_and_page, title, highlight.page),
        )
    }
}

@Composable
private fun Small(text: String) = Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
