package com.ann.ebookreader.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.OptionRow
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.common.SideButton
import com.ann.ebookreader.ui.common.UndoNotice
import com.ann.ebookreader.ui.theme.accents
import java.io.File

class ScanActions(
    val onAdd: (File) -> Unit,
    /** In Android's own picker, which begins at the given folder. */
    val onPickFolder: (File?) -> Unit,
    val onDrop: (File) -> Unit,
    val onUndoDrop: () -> Unit,
    val onScanAgain: () -> Unit,
    val onPickFiles: () -> Unit,
    val onByFolder: (Boolean) -> Unit,
    val onWithDocuments: (Boolean) -> Unit,
    val onAccess: () -> Unit,
)

/** The folders that are looked through for books, and the way to pick single files. */
@Composable
fun AddBooksScreen(uiState: HomeUiState, choosing: Boolean, actions: ScanActions, onStopScan: () -> Unit, onBack: () -> Unit) {
    val isIdle = uiState.scanning == null
    val context = LocalContext.current
    val roots = remember { PhoneFiles.roots(context) }
    val access = uiState.access
    var showChooser by rememberSaveable { mutableStateOf(choosing) }
    val onAddFolder = { if (access.seesAll) showChooser = true else actions.onPickFolder(null) }
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(stringResource(R.string.import_books), onBack)
            Busy(uiState, onStopScan)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE).navigationBarsPadding().padding(top = 8.dp, bottom = 24.dp),
            ) {
                access.mode?.let { AccessRow(it, isIdle, actions.onAccess) }
                if (access.mode == AccessMode.FOLDERS && access.isAllAllowed) StillAllowed { PhoneFiles.openSettings(context) }
                SectionTitle(stringResource(R.string.scanned_folders))
                if (uiState.folders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_folders),
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                uiState.folders.forEach { folder ->
                    val count = uiState.books.count { it.file?.startsWith(folder) == true }
                    FolderRow(
                        name = nameOf(folder, roots),
                        count = count,
                        onOpenAgain = if (folder in access.closed) ({ actions.onPickFolder(folder) }) else null,
                        isIdle = isIdle,
                    ) { actions.onDrop(folder) }
                }
                SectionTitle(stringResource(R.string.folders_about), Modifier.padding(top = 8.dp))
                OptionRow(
                    label = stringResource(R.string.by_folder),
                    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
                    selected = uiState.byFolder,
                    enabled = isIdle,
                    onSelect = actions.onByFolder,
                )
                SectionTitle(stringResource(R.string.by_folder_about))
                OptionRow(
                    label = stringResource(R.string.with_documents),
                    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
                    selected = uiState.withDocuments,
                    enabled = isIdle,
                    onSelect = actions.onWithDocuments,
                )
                SectionTitle(stringResource(R.string.with_documents_about))
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (uiState.folders.isEmpty()) {
                        MainButton(stringResource(R.string.add_folder), Modifier.weight(1f), isIdle, onAddFolder)
                    } else {
                        SideButton(stringResource(R.string.add_folder), Modifier.weight(1f), isIdle, onAddFolder)
                        MainButton(stringResource(R.string.scan_again), Modifier.weight(1f), isIdle, actions.onScanAgain)
                    }
                }
                SectionTitle(stringResource(R.string.or_single_files), Modifier.padding(top = 32.dp, bottom = 12.dp))
                SideButton(stringResource(R.string.pick_files), Modifier.fillMaxWidth(), onClick = actions.onPickFiles)
            }
        }
        uiState.dropped?.let {
            Box(contentAlignment = Alignment.BottomCenter) {
                UndoNotice(stringResource(R.string.folder_dropped, it.folder.name, it.books), actions.onUndoDrop)
            }
        }
    }
    if (showChooser && access.seesAll) {
        FolderChooser(
            onChoose = {
                showChooser = false
                actions.onAdd(it)
            },
            onDismiss = { showChooser = false },
        )
    }
}

/** Its path as people know it, since many folders have the same name. */
@Composable
private fun nameOf(folder: File, roots: List<File>): String {
    val root = roots.firstOrNull(folder::startsWith) ?: return folder.name
    return folder.relativeTo(root).path.ifEmpty { if (root == roots.first()) stringResource(R.string.phone_storage) else root.name }
}

@Composable
private fun AccessRow(mode: AccessMode, isIdle: Boolean, onChange: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SectionTitle(stringResource(R.string.access))
            Text(
                text = stringResource(if (mode == AccessMode.ALL) R.string.access_all else R.string.access_folders),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (isIdle) TextAction(R.string.access_change, onClick = onChange)
    }
}

/** [onOpenAgain] is for a folder that the app may not read any more. */
@Composable
private fun FolderRow(name: String, count: Int, onOpenAgain: (() -> Unit)?, isIdle: Boolean, onDrop: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            Text(
                text = stringResource(if (onOpenAgain == null) R.string.book_count else R.string.folder_closed, count),
                style = MaterialTheme.typography.bodySmall,
                color = if (onOpenAgain == null) MaterialTheme.colorScheme.onSurfaceVariant else accents.warning,
            )
        }
        if (onOpenAgain != null && isIdle) TextAction(R.string.folder_open_again, onClick = onOpenAgain)
        IconButton(onDrop) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.drop_folder, name)) }
    }
}
