package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.ROW_HEIGHT
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.home.Cover
import com.ann.ebookreader.ui.theme.LocalPageMuted
import com.ann.ebookreader.ui.theme.forms

/** The volume that follows the open one in its collection. [opening] while it is on its way. */
class NextVolume(val book: StoredBook, val covers: Covers, val opening: Boolean, val onOpen: () -> Unit)

/** Offers the next volume on a page of its own after the last one. [done] is the title of the open volume. */
@Composable
fun NextVolumePage(done: String, next: NextVolume, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Done(done, TextAlign.Center)
        Cover(next.book, next.covers, Modifier.padding(top = 24.dp).size(150.dp, 221.dp).shadow(6.dp, forms.cover))
        Title(next, TextAlign.Center, Modifier.padding(top = 24.dp, bottom = 28.dp))
        Buttons(next, onClose)
    }
}

/** The same in less height, as below the last page. */
@Composable
fun NextVolumeBelow(done: String, next: NextVolume, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = SIDE, top = 28.dp, end = SIDE, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(next.book, next.covers, Modifier.size(104.dp, 153.dp).shadow(6.dp, forms.cover))
        Column(Modifier.weight(1f)) {
            Done(done, TextAlign.Start)
            Title(next, TextAlign.Start, Modifier.padding(top = 4.dp, bottom = 14.dp))
            Buttons(next, onClose)
        }
    }
}

@Composable
private fun Done(title: String, align: TextAlign) = Text(
    text = stringResource(R.string.volume_done, title),
    color = LocalPageMuted.current,
    style = MaterialTheme.typography.bodyMedium,
    textAlign = align,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun Title(next: NextVolume, align: TextAlign, modifier: Modifier) = Text(
    text = next.book.title,
    modifier = modifier,
    color = MaterialTheme.colorScheme.onBackground,
    style = MaterialTheme.typography.titleLarge,
    textAlign = align,
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun Buttons(next: NextVolume, onClose: () -> Unit) {
    MainButton(stringResource(R.string.read_next), Modifier.fillMaxWidth(), enabled = !next.opening, onClick = next.onOpen)
    TextButton(onClose, Modifier.padding(top = 4.dp).fillMaxWidth().height(ROW_HEIGHT)) {
        Text(stringResource(R.string.close), color = MaterialTheme.colorScheme.onBackground)
    }
}
