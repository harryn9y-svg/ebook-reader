package com.ann.ebookreader.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.SideButton
import com.ann.ebookreader.ui.common.TextField

/** Changes what the app calls [book]. [original] has the names from its file. */
@Composable
fun NameSheet(book: StoredBook, original: StoredBook, onSave: (title: String, author: String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(book.title) }
    var author by rememberSaveable { mutableStateOf(book.author.orEmpty()) }
    Sheet(onDismiss) {
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = SIDE),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.rename_book), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (title != original.title || author != original.author.orEmpty()) {
                    TextButton(
                        onClick = {
                            title = original.title
                            author = original.author.orEmpty()
                        },
                    ) { Text(stringResource(R.string.original_name)) }
                }
            }
            Field(R.string.book_title, title, error = if (title.isBlank()) stringResource(R.string.title_missing) else null) { title = it }
            Field(R.string.book_author, author) { author = it }
            Text(
                text = stringResource(R.string.rename_about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SideButton(stringResource(R.string.cancel), Modifier.weight(1f), onClick = onDismiss)
                MainButton(stringResource(R.string.save), Modifier.weight(1f), enabled = title.isNotBlank()) { onSave(title, author) }
            }
        }
    }
}

@Composable
private fun Field(@StringRes label: Int, value: String, error: String? = null, onChange: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val name = stringResource(label)
    Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // Pasted text may bring line breaks along.
    TextField(value, { onChange(it.replace('\n', ' ')) }, name, lines = 3, isWrong = error != null)
    if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}
