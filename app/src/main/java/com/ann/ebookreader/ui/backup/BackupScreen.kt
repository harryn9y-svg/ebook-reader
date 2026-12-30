package com.ann.ebookreader.ui.backup

import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.R
import com.ann.ebookreader.backup.BackupState
import com.ann.ebookreader.backup.Backups
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.SideButton
import java.time.LocalDate
import java.util.Date

@Composable
fun BackupRoute(backups: Backups, onBack: () -> Unit) {
    val state by backups.state.collectAsStateWithLifecycle()
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(backups::save) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    BackupScreen(
        state = state,
        onSave = { create.launch("sao-luu-doc-sach-${LocalDate.now()}.txt") },
        // Apps that pass a file on often change its type, so any file can be picked.
        onPick = { open.launch(arrayOf("*/*")) },
        onBack = onBack,
    )
    picked?.let { file ->
        RestoreSheet(
            onRestore = {
                picked = null
                backups.restore(file)
            },
            onDismiss = { picked = null },
        )
    }
}

@Composable
fun BackupScreen(state: BackupState, onSave: () -> Unit, onPick: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            BlockHeader(stringResource(R.string.backup), onBack)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(R.string.backup_about), fontSize = 15.sp, lineHeight = 22.sp)
                MainButton(stringResource(R.string.make_backup), Modifier.fillMaxWidth(), enabled = !state.working, onClick = onSave)
                Status(
                    when {
                        state.saveFailed -> stringResource(R.string.backup_failed)
                        state.justSaved -> stringResource(R.string.just_backed_up)
                        state.savedAt > 0 -> stringResource(R.string.last_backup, DateFormat.getDateFormat(context).format(Date(state.savedAt)))
                        else -> stringResource(R.string.never_backed_up)
                    },
                )
                Text(stringResource(R.string.restore_about), Modifier.padding(top = 18.dp), fontSize = 15.sp, lineHeight = 22.sp)
                SideButton(stringResource(R.string.pick_backup), Modifier.fillMaxWidth(), enabled = !state.working, onClick = onPick)
                val restored = state.restored
                when {
                    state.notABackup -> Status(stringResource(R.string.not_a_backup))
                    restored != null -> Status(stringResource(R.string.restored, restored.bookmarks, restored.highlights, restored.books))
                }
            }
        }
    }
}

@Composable
private fun Status(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RestoreSheet(onRestore: () -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.restore_ask), fontSize = 15.sp, lineHeight = 22.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SideButton(stringResource(R.string.cancel), Modifier.weight(1f), onClick = onDismiss)
                MainButton(stringResource(R.string.restore), Modifier.weight(1f), onClick = onRestore)
            }
        }
    }
}
