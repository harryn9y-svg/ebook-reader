package com.ann.ebookreader.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ann.ebookreader.R
import com.ann.ebookreader.ui.common.BlockHeader
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** The reader decides how much of the phone the app may see. [mode] is chosen at first. */
@Composable
fun AccessScreen(mode: AccessMode, onPickFolder: () -> Unit, onAll: () -> Unit, onPickFiles: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var chosen by rememberSaveable { mutableStateOf(mode) }
    var isWaiting by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) onAll() }
    // Back from Android's settings. When nothing was allowed there, the choice is still open.
    LifecycleResumeEffect(Unit) {
        if (isWaiting) {
            isWaiting = false
            if (PhoneFiles.isAllowed(context)) onAll()
        }
        onPauseOrDispose {}
    }
    AccessChoice(
        chosen = chosen,
        onChoose = { chosen = it },
        onNext = {
            when {
                chosen == AccessMode.FOLDERS -> onPickFolder()
                PhoneFiles.isAllowed(context) -> onAll()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    isWaiting = true
                    PhoneFiles.openSettings(context)
                }
                else -> ask.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        },
        onPickFiles = onPickFiles,
        onBack = onBack,
    )
}

@Composable
fun AccessChoice(chosen: AccessMode, onChoose: (AccessMode) -> Unit, onNext: () -> Unit, onPickFiles: () -> Unit, onBack: () -> Unit) {
    val byFolder = chosen == AccessMode.FOLDERS
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(Modifier.fillMaxSize()) {
        Column {
            BlockHeader(stringResource(R.string.access), onBack)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = SIDE, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.access_about), style = MaterialTheme.typography.bodyMedium, color = muted)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(R.string.access_folders, R.string.access_folders_about, byFolder, isBest = true) { onChoose(AccessMode.FOLDERS) }
                    Card(R.string.access_all, R.string.access_all_about, !byFolder) { onChoose(AccessMode.ALL) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.access_next), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = stringResource(if (byFolder) R.string.access_folders_next else R.string.access_all_next),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
            }
            Column(Modifier.navigationBarsPadding().padding(horizontal = SIDE).padding(top = 8.dp, bottom = 12.dp)) {
                MainButton(stringResource(if (byFolder) R.string.choose_folder else R.string.open_android_settings), Modifier.fillMaxWidth(), onClick = onNext)
                TextAction(R.string.access_none, Modifier.fillMaxWidth(), onPickFiles)
            }
        }
    }
}

@Composable
private fun Card(@StringRes title: Int, @StringRes about: Int, selected: Boolean, isBest: Boolean = false, onClick: () -> Unit) {
    val colors = accents
    val scheme = MaterialTheme.colorScheme
    val shape = forms.card
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.edge else scheme.surfaceContainerLowest)
            .border(if (selected) BorderStroke(2.dp, colors.main) else BorderStroke(1.dp, scheme.outlineVariant), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.padding(top = 2.dp).size(20.dp)
                .border(if (selected) 6.dp else 1.dp, if (selected) colors.main else scheme.outline, CircleShape),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                if (isBest) {
                    Text(
                        text = stringResource(R.string.access_best),
                        modifier = Modifier.background(colors.readingLabel.paper, forms.label).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.readingLabel.ink,
                    )
                }
            }
            Text(stringResource(about), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** Words to tap, without the weight of a button. */
@Composable
internal fun TextAction(@StringRes text: Int, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
    contentAlignment = Alignment.Center,
) {
    Text(stringResource(text), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
}

/** While the app keeps to single folders although Android would let it see everything. */
@Composable
internal fun StillAllowed(onSettings: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(bottom = 16.dp).background(STILL_ALLOWED, forms.button).padding(start = 16.dp, end = 16.dp, top = 14.dp),
) {
    Text(stringResource(R.string.access_still_all), style = MaterialTheme.typography.bodySmall, color = ON_STILL_ALLOWED)
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSettings), Alignment.CenterStart) {
        Text(stringResource(R.string.open_android_settings), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ON_STILL_ALLOWED)
    }
}

private val STILL_ALLOWED = Color(0xFFF7E2AE)
private val ON_STILL_ALLOWED = Color(0xFF1C1B18)
