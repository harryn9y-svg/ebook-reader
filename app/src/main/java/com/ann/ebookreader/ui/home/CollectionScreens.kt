package com.ann.ebookreader.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.NaturalOrder
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.BookCollection
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.theme.forms

/** Makes a collection, or changes the name and the books of [collection]. */
@Composable
fun EditCollectionScreen(
    collection: BookCollection?,
    comics: Boolean,
    firstBook: String?,
    allBooks: List<StoredBook>,
    covers: Covers,
    onDone: (BookCollection) -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(collection?.name.orEmpty()) }
    var chosen by rememberSaveable { mutableStateOf(collection?.books.orEmpty() + listOfNotNull(firstBook)) }
    // The books that are in it already come first.
    val books = remember(allBooks) {
        val start = chosen.toSet()
        allBooks.filter { it.isComic == comics }
            .sortedWith(compareByDescending<StoredBook> { it.id in start }.thenBy(NaturalOrder) { it.title })
    }
    val title = if (collection == null) R.string.new_collection else R.string.edit_collection
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.imePadding()) {
            BlockHeader(stringResource(title), onBack)
            NameField(name) { name = it }
            SectionTitle(
                text = stringResource(if (comics) R.string.choose_comics else R.string.choose_books, books.count { it.id in chosen }),
                modifier = Modifier.padding(start = SIDE, end = SIDE, top = 16.dp, bottom = 4.dp),
            )
            LazyColumn(Modifier.weight(1f)) {
                items(books, key = { it.id }) { book ->
                    val selected = book.id in chosen
                    BookChoice(book, covers, selected) { chosen = if (selected) chosen - book.id else chosen + book.id }
                }
            }
            MainButton(
                text = stringResource(R.string.done),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SIDE, vertical = 12.dp),
                enabled = name.isNotBlank(),
            ) { onDone(BookCollection(name, comics, chosen)) }
        }
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(R.string.collection_name)
    BasicTextField(
        value = name,
        onValueChange = onChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.onSurface),
        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp).semantics { contentDescription = label },
        decorationBox = { field ->
            Box(
                Modifier.heightIn(min = 48.dp).border(1.dp, scheme.outline, forms.button).padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (name.isEmpty()) Text(label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                field()
            }
        },
    )
}

@Composable
private fun BookChoice(book: StoredBook, covers: Covers, selected: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(selected, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = SIDE, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, covers, Modifier.size(40.dp, 58.dp), small = true)
        Text(book.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val corner = forms.label
        Box(
            Modifier
                .size(24.dp)
                .background(if (selected) scheme.onSurface else Color.Transparent, corner)
                .border(1.dp, if (selected) scheme.onSurface else scheme.outline, corner),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(16.dp), tint = scheme.surface)
        }
    }
}
