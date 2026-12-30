package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ann.ebookreader.R
import com.ann.ebookreader.pages.PdfLock
import com.ann.ebookreader.ui.common.TextField
import com.ann.ebookreader.ui.theme.LocalWarmLight
import com.ann.ebookreader.ui.theme.litBy

/** Asks for the password of a PDF until one opens it or the reader leaves the book. */
@Composable
internal fun PasswordDialog(lock: PdfLock, onOpen: (String) -> Unit, onLeave: () -> Unit) {
    // Not rememberSaveable: Android writes that to the disk.
    var password by remember { mutableStateOf("") }
    var isShown by remember { mutableStateOf(false) }
    val canOpen = password.isNotEmpty() && lock != PdfLock.TRIES
    val isWrong = lock == PdfLock.WRONG
    AlertDialog(
        onDismissRequest = onLeave,
        modifier = Modifier.litBy(LocalWarmLight.current),
        // A touch beside the dialog would lose what was typed, and the book with it.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.password_title), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.password_text))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val focus = remember { FocusRequester() }
                    // The keyboard does not come up for a window that is not in front yet.
                    val isInFront = LocalWindowInfo.current.isWindowFocused
                    LaunchedEffect(isInFront) { if (isInFront) focus.requestFocus() }
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.password),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        lines = 1,
                        isWrong = isWrong,
                        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions { if (canOpen) onOpen(password) },
                        shownAs = if (isShown) VisualTransformation.None else PasswordVisualTransformation(),
                    )
                    TextButton(onClick = { isShown = !isShown }) {
                        Text(stringResource(if (isShown) R.string.password_hide else R.string.password_show))
                    }
                }
                if (isWrong) {
                    Text(
                        text = stringResource(R.string.password_wrong),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onOpen(password) }, enabled = canOpen) { Text(stringResource(R.string.password_open)) } },
        dismissButton = { TextButton(onClick = onLeave) { Text(stringResource(R.string.close)) } },
    )
}
