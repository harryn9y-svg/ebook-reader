package com.ann.ebookreader.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.library.ReadState
import com.ann.ebookreader.library.ShelfGroup
import com.ann.ebookreader.library.ShelfOrder
import com.ann.ebookreader.library.ShelfView
import com.ann.ebookreader.ui.common.LinkRow
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import com.ann.ebookreader.ui.theme.outline

/** How the library is grouped, filtered, ordered and drawn. Every choice shows at once behind the sheet. */
@Composable
fun ViewSheet(view: ShelfView, onChange: (ShelfView) -> Unit, onNewCollection: () -> Unit, onDismiss: () -> Unit) = Sheet(onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SIDE)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sort_and_filter), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (view != ShelfView()) {
                TextButton(onClick = { onChange(ShelfView()) }) { Text(stringResource(R.string.to_defaults)) }
            }
        }
        Pills(
            R.string.group_by,
            listOf(
                ShelfGroup.COLLECTION to R.string.collection,
                ShelfGroup.AUTHOR to R.string.group_author,
                ShelfGroup.NONE to R.string.group_none,
            ),
            view.group,
        ) { onChange(view.copy(group = it)) }
        Pills(
            R.string.state,
            listOf(
                null to R.string.state_all,
                ReadState.UNREAD to R.string.state_unread,
                ReadState.READING to R.string.state_reading,
                ReadState.FINISHED to R.string.state_finished,
            ),
            view.state,
        ) { onChange(view.copy(state = it)) }
        Pills(
            R.string.order,
            listOf(
                ShelfOrder.RECENT to R.string.order_recent,
                ShelfOrder.TITLE to R.string.order_title,
                ShelfOrder.PROGRESS to R.string.order_progress,
            ),
            view.order,
        ) { onChange(view.copy(order = it)) }
        Pills(R.string.view, listOf(false to R.string.view_covers, true to R.string.view_list), view.asList) { onChange(view.copy(asList = it)) }
        LinkRow(stringResource(R.string.make_collection), icon = R.drawable.ic_add, onClick = onNewCollection)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Pills(@StringRes label: Int, options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    SectionTitle(stringResource(label), Modifier.padding(top = 6.dp, bottom = 8.dp))
    FlowRow(
        Modifier.padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((option, name) in options) {
            val isChosen = option == selected
            Box(
                Modifier
                    .clip(forms.chip)
                    .background(if (isChosen) accents.main else Color.Transparent)
                    .border(forms.line.coerceAtMost(2.dp), if (isChosen && outline == null) accents.main else outline?.let { accents.line } ?: MaterialTheme.colorScheme.outline, forms.chip)
                    .selectable(isChosen, role = Role.RadioButton) { onSelect(option) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(name),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isChosen) accents.onMain else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

