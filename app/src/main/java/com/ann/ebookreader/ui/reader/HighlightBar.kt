package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.ui.common.BottomPanel
import com.ann.ebookreader.ui.common.ColorDot
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** Changes the highlight that was just made or touched. Stays until the page is touched. */
@Composable
fun HighlightBar(color: HighlightColor, onColor: (HighlightColor) -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val red = accents.warning
    BottomPanel(modifier) {
        Row(Modifier.bottomBarPadding().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            for (one in HighlightColor.entries) ColorDot(one, one == color, 32.dp) { onColor(one) }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onRemove).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(20.dp), tint = red)
                Text(stringResource(R.string.remove), color = red, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
