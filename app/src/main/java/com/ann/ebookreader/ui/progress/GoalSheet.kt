package com.ann.ebookreader.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.common.ROW_HEIGHT
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** How many minutes a day needs for its tick. */
@Composable
fun GoalSheet(goal: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) = Sheet(onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Text(
            text = stringResource(R.string.goal),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.goal_about),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (minutes in ReadingLog.GOALS) {
            Goal(minutes, minutes == goal) {
                onChange(minutes)
                onDismiss()
            }
        }
    }
}

@Composable
private fun Goal(minutes: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = accents
    val shape = forms.button
    val chosen = when (colors.look) {
        AppLook.SOFT -> Modifier.background(colors.main, shape)
        AppLook.LAMP -> Modifier
        AppLook.WOOD -> Modifier.background(colors.spark).border(forms.line, colors.line)
    }
    val ink = when {
        !selected -> colors.ink
        colors.look == AppLook.SOFT -> colors.onMain
        colors.look == AppLook.LAMP -> colors.main
        else -> WOOD_INK
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (selected) chosen else Modifier)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = ROW_HEIGHT)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.minutes, minutes),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            color = ink,
        )
        if (selected) Tick(22.dp, ink, if (colors.look == AppLook.LAMP) 2.2f else 3.4f)
    }
}
