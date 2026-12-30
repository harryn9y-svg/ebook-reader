package com.ann.ebookreader.ui.reader

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.Contents
import com.ann.ebookreader.book.SearchHit
import com.ann.ebookreader.book.SearchState
import com.ann.ebookreader.book.TextSearch
import com.ann.ebookreader.book.TocEntry
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.reader.Removals
import com.ann.ebookreader.ui.common.ColorFilter
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.MarkedQuote
import com.ann.ebookreader.ui.common.ScreenHeader
import com.ann.ebookreader.ui.common.TextField
import kotlinx.coroutines.delay

enum class ContentsTab(val label: Int) { TOC(R.string.toc), BOOKMARKS(R.string.bookmark_list), HIGHLIGHTS(R.string.highlights), FIND(R.string.find) }

/**
 * The ways to another place of the open book: its chapters, the reader's bookmarks and highlights, and a search.
 * A book without chapters or without text has no tab for them. [thumbnails] show the bookmarks of
 * books made of pictures. [page] is the page being read, from 1. Opens at the tab [first].
 */
@Composable
fun ContentsScreen(
    first: ContentsTab,
    title: String,
    contents: Contents,
    page: Int,
    bookmarks: List<Bookmark>,
    search: SearchState?,
    onOpenEntry: (TocEntry) -> Unit,
    onOpenBookmark: (Bookmark) -> Unit,
    onRemoveBookmark: (Bookmark) -> Unit,
    onSearch: (String) -> Unit,
    onOpenHit: (SearchHit) -> Unit,
    onBack: () -> Unit,
    removals: Removals,
    thumbnails: Thumbnails? = null,
    /** Null for books in which no text can be marked. */
    highlights: HighlightList? = null,
) {
    val tabs = ContentsTab.entries.filter {
        when (it) {
            ContentsTab.TOC -> contents.entries.isNotEmpty()
            ContentsTab.BOOKMARKS -> true
            ContentsTab.HIGHLIGHTS -> highlights != null
            ContentsTab.FIND -> search != null
        }
    }
    var chosen by rememberSaveable { mutableStateOf(first) }
    val tab = chosen.takeIf { it in tabs } ?: tabs.first()
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().sidePadding().imePadding()) {
            ScreenHeader(title, onBack)
            if (tabs.size > 1) {
                Row(Modifier.padding(horizontal = 12.dp)) {
                    tabs.forEach { Tab(stringResource(it.label), selected = it == tab, onClick = { chosen = it }) }
                }
            } else {
                Text(
                    text = stringResource(tab.label),
                    modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp).semantics { heading() },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            when (tab) {
                ContentsTab.TOC -> Toc(contents, page, onOpenEntry)
                ContentsTab.BOOKMARKS -> when {
                    bookmarks.isEmpty() -> Note(stringResource(R.string.no_bookmarks))
                    thumbnails != null -> PictureBookmarks(bookmarks, thumbnails, onOpenBookmark, onRemoveBookmark)
                    else -> TextBookmarks(bookmarks, contents, onOpenBookmark, onRemoveBookmark)
                }
                ContentsTab.HIGHLIGHTS -> if (highlights != null) MarkedTexts(highlights)
                ContentsTab.FIND -> if (search != null) Find(search, contents, onSearch, onOpenHit)
            }
        }
        Box(contentAlignment = Alignment.BottomCenter) { RemovedNotice(removals) }
    }
}

@Composable
private fun Tab(name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        Alignment.Center,
    ) {
        Text(
            text = name,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Toc(contents: Contents, page: Int, onOpen: (TocEntry) -> Unit) {
    val current = remember(contents, page) { contents.indexAt(page) }
    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState((current - 2).coerceAtLeast(0))) {
        itemsIndexed(contents.entries) { index, entry ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(entry) }
                    .heightIn(min = 52.dp)
                    .padding(start = (24 + entry.depth.coerceAtMost(5) * 16).dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                TocLine(entry.title, contents.pages.getOrNull(index), isCurrent = index == current)
            }
        }
    }
}

/** The title, dots from the end of its last line, and the page, as printed books have it. */
@Composable
private fun TocLine(title: String, page: Int?, isCurrent: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val weight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
    var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
    Row {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .alignBy(LastBaseline)
                .drawBehind { if (page != null) lines?.let { drawDots(it, scheme.onSurfaceVariant) } }
                .padding(end = if (page != null) DOTS_GAP + SHORTEST_DOTS else 0.dp),
            fontSize = 16.sp,
            fontWeight = weight,
            onTextLayout = { lines = it },
        )
        if (page != null) {
            Text(
                text = "$page",
                modifier = Modifier.alignBy(LastBaseline).padding(start = DOTS_GAP),
                color = if (isCurrent) scheme.onSurface else scheme.onSurfaceVariant,
                fontSize = 15.sp,
                fontWeight = weight,
            )
        }
    }
}

private val DOTS_GAP = 8.dp
private val SHORTEST_DOTS = 28.dp

private fun DrawScope.drawDots(lines: TextLayoutResult, ink: Color) {
    val radius = 0.75.dp.toPx()
    val from = lines.getLineRight(lines.lineCount - 1) + DOTS_GAP.toPx() + radius
    var x = size.width - radius
    while (x >= from) {
        drawCircle(ink, radius, Offset(x, lines.lastBaseline - radius), alpha = 0.7f)
        x -= 4.dp.toPx()
    }
}

@Composable
private fun TextBookmarks(bookmarks: List<Bookmark>, contents: Contents, onOpen: (Bookmark) -> Unit, onRemove: (Bookmark) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(bookmarks, key = { it.createdAt }) { bookmark ->
            Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).clickable { onOpen(bookmark) }.padding(start = 24.dp, top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (bookmark.text.isNotEmpty()) Quote { append(bookmark.text) }
                    Muted(placeName(contents, bookmark.page))
                }
                IconAction(R.drawable.ic_close, R.string.remove_bookmark, { onRemove(bookmark) })
            }
        }
    }
}

class HighlightList(val all: List<Highlight>, val onOpen: (Highlight) -> Unit, val onRemove: (Highlight) -> Unit)

@Composable
private fun MarkedTexts(highlights: HighlightList) {
    var color by rememberSaveable { mutableStateOf<HighlightColor?>(null) }
    if (highlights.all.isEmpty()) {
        Note(stringResource(R.string.no_highlights))
        return
    }
    ColorFilter(color, Modifier.padding(horizontal = 24.dp)) { color = it }
    val shown = remember(highlights.all, color) { highlights.all.filter { color == null || it.color == color } }
    if (shown.isEmpty()) Note(stringResource(R.string.no_highlights_color))
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(shown, key = { _, it -> it.key }) { index, highlight ->
            Column {
                val title = highlight.title
                if (title != null && title != shown.getOrNull(index - 1)?.title) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clickable { highlights.onOpen(highlight) }.padding(start = 24.dp, top = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MarkedQuote(highlight)
                        Muted(stringResource(R.string.page_number, highlight.page))
                    }
                    IconAction(R.drawable.ic_close, R.string.remove_highlight, { highlights.onRemove(highlight) })
                }
            }
        }
    }
}

@Composable
private fun PictureBookmarks(bookmarks: List<Bookmark>, thumbnails: Thumbnails, onOpen: (Bookmark) -> Unit, onRemove: (Bookmark) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(bookmarks, key = { it.createdAt }) { bookmark ->
            val index = bookmark.page - 1
            val picture by produceState<Bitmap?>(null, index) { if (index in thumbnails.ratios.indices) value = thumbnails.load(index) }
            val name = stringResource(R.string.page_number, bookmark.page)
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f / (thumbnails.ratios.getOrNull(index) ?: 1.5f).coerceIn(0.5f, 2f))
                        .background(scheme.surfaceContainerHighest)
                        .border(1.dp, scheme.outlineVariant)
                        .clickable { onOpen(bookmark) }
                        .semantics { contentDescription = name },
                ) {
                    picture?.let {
                        Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1)
                    IconAction(R.drawable.ic_close, R.string.remove_bookmark, { onRemove(bookmark) })
                }
            }
        }
    }
}

@Composable
private fun Find(search: SearchState, contents: Contents, onSearch: (String) -> Unit, onOpen: (SearchHit) -> Unit) {
    var query by rememberSaveable { mutableStateOf(search.query) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Coming back to a search, its places matter more than the keyboard.
        if (query.isEmpty()) field.requestFocus()
    }
    LaunchedEffect(query) {
        // The search waits until the typing pauses.
        delay(300)
        if (query != search.query) onSearch(query)
    }
    TextField(
        value = query,
        onValueChange = { query = it },
        label = stringResource(R.string.find_in_book),
        placeholder = stringResource(R.string.find_in_book),
        lines = 1,
        modifier = Modifier.padding(horizontal = 24.dp).focusRequester(field),
    )
    val waiting = query != search.query && query.isNotBlank()
    Muted(
        when {
            query.isBlank() -> stringResource(R.string.type_to_find)
            waiting -> stringResource(R.string.finding)
            search.more -> stringResource(R.string.found_too_many, TextSearch.MOST)
            search.searching -> stringResource(R.string.finding)
            search.hits.isEmpty() -> stringResource(R.string.nothing_found)
            else -> stringResource(R.string.found_places, search.hits.size)
        },
        Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
    )
    if (query.isBlank()) return
    LazyColumn(Modifier.fillMaxSize()) {
        items(search.hits) { hit ->
            Column(
                Modifier.fillMaxWidth().clickable { onOpen(hit) }.padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Quote {
                    append(hit.before)
                    withStyle(SpanStyle(color = FOUND_INK, background = FOUND_PAPER)) { append(hit.match) }
                    append(hit.after)
                }
                Muted(placeName(contents, hit.page))
            }
        }
    }
}

/** The colours of a found word on the page too, see reader.html. */
private val FOUND_PAPER = Color(0xFFF7DC93)
private val FOUND_INK = Color(0xFF1B1B1B)

@Composable
private fun placeName(contents: Contents, page: Int): String {
    val chapter = remember(contents, page) { contents.titleAt(page) }
    return if (chapter == null) stringResource(R.string.page_number, page) else stringResource(R.string.chapter_and_page, chapter, page)
}

@Composable
private fun Quote(text: AnnotatedString.Builder.() -> Unit) {
    Text(buildAnnotatedString(text), fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 23.sp)
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
