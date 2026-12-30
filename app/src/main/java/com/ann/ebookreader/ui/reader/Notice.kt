package com.ann.ebookreader.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.reader.Removals
import com.ann.ebookreader.ui.common.UndoNotice
import com.ann.ebookreader.ui.theme.forms
import kotlinx.coroutines.delay

/** Says for a few seconds what was just done. */
@Composable
fun Notice(@StringRes text: Int, onShown: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(text) {
        delay(NOTICE_TIME)
        onShown()
    }
    Surface(
        modifier = modifier.navigationBarsPadding().padding(32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = forms.button,
        color = MaterialTheme.colorScheme.primary,
    ) {
        Text(stringResource(text), Modifier.padding(horizontal = 18.dp, vertical = 12.dp), fontSize = 14.sp)
    }
}

/** Offers to bring back the highlight or bookmark that was just removed. */
@Composable
fun RemovedNotice(removals: Removals) {
    val removed by removals.last.collectAsStateWithLifecycle()
    removed?.let { UndoNotice(stringResource(it.text), removals::undo) }
}

private const val NOTICE_TIME = 5_000L
