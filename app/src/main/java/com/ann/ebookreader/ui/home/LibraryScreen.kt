package com.ann.ebookreader.ui.home

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.LibraryScanner
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.ReadStates
import com.ann.ebookreader.library.Shelf
import com.ann.ebookreader.library.ShelfItem
import com.ann.ebookreader.library.ShelfTab
import com.ann.ebookreader.library.ShelfView
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SideButton
import com.ann.ebookreader.ui.common.Tabs
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline

/** All books on two shelves. [searchOnly] is for a search that began at home, and leads back there. */
@Composable
fun LibraryScreen(
    uiState: HomeUiState,
    searchOnly: Boolean,
    states: ReadStates,
    /** The book of this shelf that was read last. */
    goOn: StoredBook?,
    covers: Covers,
    actions: ShelfActions,
    menu: MenuActions,
    onEmpty: EmptyActions,
    onSearch: (String) -> Unit,
    onTab: (ShelfTab) -> Unit,
    onView: (ShelfView) -> Unit,
    onNewCollection: () -> Unit,
    onStopScan: () -> Unit,
    onBack: () -> Unit,
) = WithMenu(menu) { onMenu ->
    val searching = uiState.query.isNotBlank()
    val view = uiState.view
    val focusManager = LocalFocusManager.current
    var typing by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val shelf = remember(uiState.books, uiState.collections, states, uiState.tab, view, uiState.query) {
        fun items(tab: ShelfTab) = Shelf.items(uiState.books, uiState.collections, states, tab, view, uiState.query)
        // A search also tells what the other shelf has.
        ShownShelf(items(uiState.tab), if (searching) items(ShelfTab.entries.first { it != uiState.tab }) else emptyList())
    }
    val endSearch = {
        onSearch("")
        focusManager.clearFocus()
        if (searchOnly) onBack()
    }
    BackHandler(typing || searching, endSearch)
    Box {
        Column {
            BlockHeader(
                title = stringResource(R.string.library),
                onBack = {
                    onSearch("")
                    onBack()
                },
                actions = { IconAction(R.drawable.ic_menu, R.string.open_menu, onMenu) },
            ) {
                if (uiState.books.isEmpty()) return@BlockHeader
                SearchField(
                    query = uiState.query,
                    startsTyping = searchOnly,
                    typing = typing,
                    onTyping = { typing = it },
                    onSearch = onSearch,
                    onClose = endSearch,
                )
                Row(Modifier.padding(start = SIDE, end = SIDE - 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShelfTabs(uiState.tab, onTab, Modifier.weight(1f))
                    FilterButton(isChanged = view != ShelfView()) {
                        focusManager.clearFocus()
                        choosing = true
                    }
                }
            }
            Busy(uiState, onStopScan)
            if (uiState.books.isEmpty()) {
                EmptyLibrary(uiState, onEmpty)
                return@Column
            }
            // Whatever is chosen anew starts at the top, and so does the library after a search.
            key(searching, uiState.tab, view) {
                ShelfGrid(shelf, uiState, states, covers, actions)
            }
        }
        if (goOn != null && !typing && !searching && !searchOnly) {
            GoOnBar(goOn, states, covers, Modifier.align(Alignment.BottomCenter)) { actions.onOpen(goOn) }
        }
    }
    if (choosing) {
        ViewSheet(view, onView, onNewCollection = {
            choosing = false
            onNewCollection()
        }, onDismiss = { choosing = false })
    }
}

/** What is on screen, already taken apart. [others] were found on the other shelf. */
private class ShownShelf(items: List<ShelfItem>, others: List<ShelfItem>) {
    val groups = items.filter { it !is ShelfItem.Book }
    val books = items.filterIsInstance<ShelfItem.Book>().map { it.book }
    val others = others.filterIsInstance<ShelfItem.Book>().map { it.book }
    val isEmpty get() = groups.isEmpty() && books.isEmpty() && others.isEmpty()
}

/** Two collections or three covers beside each other on a phone, more on wider screens. */
private object SixParts : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = 6 * (availableSize / 340.dp.roundToPx()).coerceAtLeast(1)
        val free = availableSize - spacing * (count - 1)
        return List(count) { free / count + if (it < free % count) 1 else 0 }
    }
}

@Composable
private fun ShelfGrid(shelf: ShownShelf, uiState: HomeUiState, states: ReadStates, covers: Covers, actions: ShelfActions) {
    val view = uiState.view
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    fun LazyGridScope.books(books: List<StoredBook>) = items(
        items = books,
        key = { it.id },
        span = { GridItemSpan(if (view.asList) maxLineSpan else 2) },
        contentType = { "book" },
    ) { book ->
        val onOpen = { actions.onOpen(book) }
        val onMore = { actions.onMore(ShelfItem.Book(book)) }
        if (view.asList) {
            BookRow(book, states, covers, onOpen, onMore)
        } else {
            Box(Modifier.padding(bottom = 20.dp)) { BookTile(book, states, covers, onOpen, onMore) }
        }
    }
    LazyVerticalGrid(
        columns = SixParts,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SIDE, end = SIDE, top = 16.dp, bottom = GO_ON_SPACE + bottom),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (shelf.isEmpty) {
            val isChosen = uiState.query.isNotBlank() || view.state != null
            fullLine("no-books") { NoBooksHere(text = if (isChosen) R.string.no_match else R.string.no_books_here) }
        }
        itemsIndexed(
            items = shelf.groups,
            key = { _, item -> "group-${groupName(item)}" },
            span = { _, _ -> GridItemSpan(3) },
            contentType = { _, _ -> "group" },
        ) { index, item ->
            val books = when (item) {
                is ShelfItem.Collection -> item.books
                is ShelfItem.Author -> item.books
                is ShelfItem.Book -> listOf(item.book)
            }
            // An author is no collection that could be changed.
            val onMore = { actions.onMore(item) }.takeIf { item is ShelfItem.Collection }
            Box(Modifier.padding(bottom = 24.dp)) {
                CollectionTile(groupName(item), index, books, states, covers, onOpen = { actions.onOpenGroup(item) }, onMore = onMore)
            }
        }
        if (shelf.groups.isNotEmpty() && shelf.books.isNotEmpty()) {
            val byAuthor = shelf.groups.first() is ShelfItem.Author
            fullLine("single") { ShelfHeading(if (byAuthor) R.string.without_author else R.string.in_no_collection) }
        }
        books(shelf.books)
        if (shelf.others.isNotEmpty()) {
            fullLine("others") { ShelfHeading(if (uiState.tab == ShelfTab.TEXT) R.string.tab_comics else R.string.tab_text) }
            books(shelf.others)
        }
    }
}

private fun groupName(item: ShelfItem): String = when (item) {
    is ShelfItem.Book -> item.book.title
    is ShelfItem.Collection -> item.collection.name
    is ShelfItem.Author -> item.name
}

@Composable
private fun ShelfHeading(@StringRes text: Int) = Text(
    text = stringResource(text),
    modifier = Modifier.padding(top = 6.dp, bottom = 16.dp).semantics { heading() },
    fontSize = 15.sp,
    fontWeight = FontWeight.SemiBold,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The books of a collection or an author, one below the other. */
@Composable
fun VolumesScreen(
    title: String,
    books: List<StoredBook>,
    states: ReadStates,
    covers: Covers,
    actions: ShelfActions,
    onBack: () -> Unit,
    buttons: @Composable RowScope.() -> Unit = {},
) {
    val goOn = remember(books, states) { states.next(books) }
    val finished = remember(books, states) { states.finishedOf(books) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(Modifier.fillMaxSize()) {
        Box {
            Column {
                BlockHeader(title, onBack, actions = buttons) {
                    HeaderLine(
                        if (finished == 0) stringResource(R.string.book_count, books.size) else stringResource(R.string.volumes_finished, books.size, finished),
                    )
                }
                if (books.isEmpty()) NoBooksHere(Modifier.padding(horizontal = SIDE))
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = GO_ON_SPACE + bottom)) {
                    items(books, key = { it.id }) { book ->
                        BookRow(book, states, covers, { actions.onOpen(book) }, { actions.onMore(ShelfItem.Book(book)) }, side = SIDE)
                    }
                }
            }
            if (goOn != null) GoOnBar(goOn, states, covers, Modifier.align(Alignment.BottomCenter)) { actions.onOpen(goOn) }
        }
    }
}

/** How many books there are, in the header. */
@Composable
fun CountLine(books: Int) = HeaderLine(stringResource(R.string.book_count, books))

@Composable
private fun HeaderLine(text: String) = Text(
    text = text,
    modifier = IN_BLOCK.heightIn(min = 44.dp).wrapContentHeight(),
    style = MaterialTheme.typography.labelMedium,
    color = accents.onBlockMuted,
)

@Composable
fun NoBooksHere(modifier: Modifier = Modifier, @StringRes text: Int = R.string.no_books_here) = Text(
    text = stringResource(text),
    modifier = modifier.padding(vertical = 16.dp),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** A line of its own between the books. */
private fun LazyGridScope.fullLine(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

/** The second line of a header. */
@Composable
private fun ShelfTabs(tab: ShelfTab, onTab: (ShelfTab) -> Unit, modifier: Modifier) = Tabs(
    listOf(
        ShelfTab.TEXT to stringResource(R.string.tab_text),
        ShelfTab.COMICS to stringResource(R.string.tab_comics),
    ),
    selected = tab,
    modifier = modifier,
    onBlock = true,
    onSelect = onTab,
)

private val IN_BLOCK = Modifier.padding(start = SIDE, end = SIDE, bottom = 8.dp)

/** In the line of the shelves, away from the menu. [isChanged] when the library does not look as it does at first. */
@Composable
private fun FilterButton(isChanged: Boolean, onClick: () -> Unit) {
    val colors = accents
    val color = if (isChanged) colors.spark else colors.onBlockMuted
    Row(
        Modifier
            .clip(forms.chip)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_filter), stringResource(R.string.sort_and_filter), Modifier.size(18.dp), tint = color)
        Text(
            text = stringResource(R.string.filter),
            modifier = Modifier.clearAndSetSemantics {},
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** The ways to get the first books. */
class EmptyActions(val onChooseFolder: () -> Unit, val onPickFiles: () -> Unit)

@Composable
fun EmptyLibrary(uiState: HomeUiState, actions: EmptyActions) {
    if (!uiState.loaded || uiState.importing > 0 || uiState.scanning != null) return
    Column(
        Modifier.fillMaxSize().padding(horizontal = SIDE),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.no_books), style = MaterialTheme.typography.titleLarge)
        Text(
            text = stringResource(R.string.no_books_text),
            modifier = Modifier.padding(bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        MainButton(stringResource(R.string.choose_folder), Modifier.fillMaxWidth(), onClick = actions.onChooseFolder)
        SideButton(stringResource(R.string.pick_files), Modifier.fillMaxWidth(), onClick = actions.onPickFiles)
    }
}

/** Finds books while the reader types. At its end is the way to the [ViewSheet], with a dot while the view [isChanged]. */
@Composable
private fun SearchField(
    query: String,
    startsTyping: Boolean,
    typing: Boolean,
    onTyping: (Boolean) -> Unit,
    onSearch: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = accents
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = colors.onBlock)
    Row(
        Modifier.padding(horizontal = SIDE).fillMaxWidth().height(48.dp).background(if (colors.look == AppLook.SOFT) colors.panel else colors.field, forms.field)
            .then(if (outline == null) Modifier else Modifier.border(forms.line, WOOD_INK)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.padding(start = 14.dp).size(20.dp), tint = colors.onBlockMuted)
        BasicTextField(
            value = query,
            onValueChange = onSearch,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(colors.onBlock),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f).fillMaxHeight().focusRequester(focus).onFocusChanged { onTyping(it.isFocused) },
            decorationBox = { field ->
                Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(stringResource(R.string.search_hint), style = style, color = colors.onBlockMuted, maxLines = 1)
                    field()
                }
            },
        )
        if (typing || query.isNotEmpty()) IconAction(R.drawable.ic_close, R.string.close, onClose)
    }
    LaunchedEffect(Unit) { if (startsTyping && query.isEmpty()) focus.requestFocus() }
}

/** Such as "24 books, 3 collections". */
@Composable
private fun newBooks(uiState: HomeUiState, scanned: LibraryScanner.Result): String {
    val collections = uiState.newCollections
    val parts = ArrayList<String>()
    if (scanned.added > 0 || collections == 0) parts += stringResource(R.string.book_count, scanned.added)
    if (collections > 0) parts += stringResource(R.string.collection_count, collections)
    return parts.joinToString(", ")
}

/** One quiet line about what is going on, or how the last scan ended. */
@Composable
fun Busy(uiState: HomeUiState, onStopScan: () -> Unit, showLast: Boolean = true) {
    val scanned = uiState.scanned.takeIf { showLast }
    val text = when {
        uiState.scanning != null -> stringResource(R.string.scanning, uiState.scanningFolder, uiState.scanning)
        uiState.importing > 0 -> stringResource(R.string.importing, uiState.importing)
        uiState.opening -> stringResource(R.string.opening)
        scanned == null -> return
        scanned.skipped > 0 -> stringResource(R.string.scanned_skipped, newBooks(uiState, scanned), scanned.skipped)
        else -> stringResource(R.string.scanned, newBooks(uiState, scanned))
    }
    Row(Modifier.padding(start = SIDE, end = 12.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (uiState.scanning != null) TextButton(onClick = onStopScan) { Text(stringResource(R.string.stop)) }
    }
    if (uiState.scanning != null || uiState.importing > 0 || uiState.opening) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = SIDE).height(2.dp))
    }
}
