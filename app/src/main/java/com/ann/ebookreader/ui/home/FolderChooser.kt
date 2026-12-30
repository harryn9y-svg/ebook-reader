package com.ann.ebookreader.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.NaturalOrder
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lets the reader pick any folder of the phone, for an app that may read all files. */
@Composable
fun FolderChooser(onChoose: (File) -> Unit, onDismiss: () -> Unit) = Sheet(onDismiss) {
    val context = LocalContext.current
    FolderList(remember { PhoneFiles.roots(context) }, onChoose)
}

@Composable
private fun FolderList(roots: List<File>, onChoose: (File) -> Unit) {
    // Null is the list of storages, shown when the phone has a memory card.
    var folder by remember { mutableStateOf(roots.singleOrNull()) }
    val current = folder
    val children by produceState(emptyList(), current) {
        value = withContext(Dispatchers.IO) {
            current?.listFiles().orEmpty()
                .filter { it.isDirectory && !it.isHidden && it.name != "Android" }
                .sortedWith(compareBy(NaturalOrder) { it.name })
        }
    }
    val storage = stringResource(R.string.phone_storage)
    fun name(file: File) = if (file == roots.first()) storage else file.name
    Text(
        text = current?.let(::name) ?: stringResource(R.string.choose_storage),
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
    LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
        if (current != null && (current !in roots || roots.size > 1)) {
            item { SheetRow(stringResource(R.string.folder_up)) { folder = if (current in roots) null else current.parentFile } }
        }
        items(if (current == null) roots else children, key = { it.path }) { child -> SheetRow(name(child)) { folder = child } }
    }
    MainButton(
        text = stringResource(R.string.scan_this_folder),
        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp),
        enabled = current != null,
    ) { current?.let(onChoose) }
}

@Composable
private fun SheetRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
    )
}
