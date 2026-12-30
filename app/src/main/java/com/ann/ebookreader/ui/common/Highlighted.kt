package com.ann.ebookreader.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor

/** Behind words, on light and on dark paper. The same as in reader.js. */
private val HighlightColor.behindText: Color
    get() = when (this) {
        HighlightColor.PINK -> Color(0x66E85D8A)
        HighlightColor.GREEN -> Color(0x664FAE5A)
        HighlightColor.BLUE -> Color(0x663D94D9)
        HighlightColor.PURPLE -> Color(0x668E6BD9)
    }

/** How it looks on light paper, for choosing it. */
private val HighlightColor.dot: Color
    get() = when (this) {
        HighlightColor.PINK -> Color(0xFFF3B9C5)
        HighlightColor.GREEN -> Color(0xFFB6D9B2)
        HighlightColor.BLUE -> Color(0xFFAECFE4)
        HighlightColor.PURPLE -> Color(0xFFCFBEE4)
    }

private val HighlightColor.label: Int
    @StringRes get() = when (this) {
        HighlightColor.PINK -> R.string.highlight_pink
        HighlightColor.GREEN -> R.string.highlight_green
        HighlightColor.BLUE -> R.string.highlight_blue
        HighlightColor.PURPLE -> R.string.highlight_purple
    }

/** One color to choose, with a ring and a tick when it is chosen. */
@Composable
fun ColorDot(color: HighlightColor, selected: Boolean, size: Dp, onClick: () -> Unit) {
    val name = stringResource(color.label)
    Box(
        Modifier.size(48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(size + 8.dp).border(1.5.dp, LocalContentColor.current, CircleShape))
        Box(Modifier.size(size).background(color.dot, CircleShape), Alignment.Center) {
            // The dots are light by day and by night.
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(size / 2), tint = Color(0xFF1B1B1B))
        }
    }
}

/** Shows the highlights of one color, or all of them when [chosen] is null. */
@Composable
fun ColorFilter(chosen: HighlightColor?, modifier: Modifier = Modifier, onBlock: Boolean = false, onChoose: (HighlightColor?) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Chip(stringResource(R.string.all_colors), selected = chosen == null, modifier = Modifier.padding(end = 8.dp), role = Role.RadioButton, onBlock = onBlock) { onChoose(null) }
        for (color in HighlightColor.entries) ColorDot(color, color == chosen, 24.dp) { onChoose(color) }
    }
}

@Composable
fun MarkedQuote(highlight: Highlight, modifier: Modifier = Modifier) = Text(
    text = buildAnnotatedString { withStyle(SpanStyle(background = highlight.color.behindText)) { append(highlight.text) } },
    modifier = modifier,
    fontFamily = FontFamily.Serif,
    fontSize = 16.sp,
    lineHeight = 25.sp,
    maxLines = 8,
    overflow = TextOverflow.Ellipsis,
)
