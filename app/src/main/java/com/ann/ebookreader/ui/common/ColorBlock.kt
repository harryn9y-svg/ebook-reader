package com.ann.ebookreader.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.theme.BlockStatusBar
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.block
import com.ann.ebookreader.ui.theme.forms

/** The top of a screen, also behind the clock, with the [light] of a lamp in the look that has one. Its [edge] hangs over what comes below, which keeps that free. */
@Composable
fun ColorBlock(modifier: Modifier = Modifier, edge: Boolean = true, light: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = accents
    BlockStatusBar()
    CompositionLocalProvider(LocalContentColor provides colors.onBlock) {
        // Lists scroll below the edge.
        Column(modifier.zIndex(1f).fillMaxWidth().block(edge, light).statusBarsPadding(), content = content)
    }
}

/** The header of every screen that is not about an open book. [below] is still on the color. */
@Composable
fun BlockHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    below: @Composable ColumnScope.() -> Unit = {},
) = ColorBlock(modifier.padding(bottom = if (accents.look == AppLook.SOFT) 0.dp else forms.cut + 8.dp)) {
    Row(Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_back, R.string.back, onBack)
        Text(
            text = title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
    below()
}
