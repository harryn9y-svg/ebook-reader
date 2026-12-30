package com.ann.ebookreader.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.library.Progress
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SwipeAction
import com.ann.ebookreader.ui.common.SwipeRow

/** The books being read or the finished ones, always as rows: swiping one to the left shows what can be done with it. */
@Composable
fun BookListScreen(
    title: String,
    books: List<StoredBook>,
    progress: Map<String, Progress>,
    covers: Covers,
    onOpen: (StoredBook) -> Unit,
    onBack: () -> Unit,
    /** Null for books that are finished already. */
    onFinish: ((StoredBook) -> Unit)?,
    onTakeOff: (StoredBook) -> Unit,
) {
    var swiped by remember { mutableStateOf<String?>(null) }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(title, onBack) { CountLine(books.size) }
            if (books.isEmpty()) {
                NoBooksHere(Modifier.padding(horizontal = SIDE))
            } else {
                // Nothing on screen gives the swiping away.
                Text(
                    text = stringResource(if (onFinish == null) R.string.swipe_finished else R.string.swipe_reading),
                    modifier = Modifier.padding(start = SIDE, end = SIDE, top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp + bottom)) {
                items(books, key = { it.id }) { book ->
                    // A book that comes back must not come back open.
                    fun closing(action: (StoredBook) -> Unit) = {
                        swiped = null
                        action(book)
                    }
                    SwipeBook(
                        open = swiped == book.id,
                        onSwiped = { swiped = if (it) book.id else null },
                        onFinish = onFinish?.let(::closing),
                        onTakeOff = closing(onTakeOff),
                    ) { spoken ->
                        LibraryRow(
                            book = book,
                            title = book.title,
                            detail = book.author,
                            end = progressText(progress[book.id]),
                            covers = covers,
                            onOpen = { if (swiped == null) onOpen(book) else swiped = null },
                            onMore = null,
                            modifier = Modifier.heightIn(min = 84.dp).then(spoken),
                            side = SIDE,
                        )
                    }
                }
            }
        }
    }
}

/** The actions behind the row of a book. [content] gets what offers them to screen readers, which cannot swipe. */
@Composable
fun SwipeBook(
    open: Boolean,
    onSwiped: (Boolean) -> Unit,
    /** Null for a book that is finished already. */
    onFinish: (() -> Unit)?,
    onTakeOff: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val finish = stringResource(R.string.finish)
    val takeOff = stringResource(R.string.take_off)
    val spoken = listOfNotNull(
        onFinish?.let { CustomAccessibilityAction(finish) { it(); true } },
        CustomAccessibilityAction(takeOff) { onTakeOff(); true },
    )
    SwipeRow(
        open = open,
        onOpen = onSwiped,
        count = if (onFinish == null) 1 else 2,
        actions = {
            if (onFinish != null) SwipeAction(R.drawable.ic_check, finish, FINISH, 26.dp, onClick = onFinish)
            SwipeAction(R.drawable.ic_delete, takeOff, TAKE_OFF, 22.dp, onClick = onTakeOff)
        },
    ) { content(Modifier.semantics { customActions = spoken }) }
}

private val FINISH = Color(0xFF2E7D4F)
private val TAKE_OFF = Color(0xFFA8322A)
