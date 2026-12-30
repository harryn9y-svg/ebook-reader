package com.ann.ebookreader.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.R
import com.ann.ebookreader.book.BookAbout
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.library.Covers
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.common.ColorBlock
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.block
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shown when a book is opened for the first time. What its file does not tell is left out. */
@Composable
fun IntroScreen(book: StoredBook, about: BookAbout, covers: Covers, onBack: () -> Unit, onStart: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column {
            // Stays while the rest scrolls, so the clock is always on the color.
            ColorBlock(edge = false) {
                Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { IconAction(R.drawable.ic_back, R.string.back, onBack) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    // Where the top of a screen has no color of its own, a card stands behind the cover.
                    val block = if (accents.look == AppLook.SOFT) Modifier.padding(horizontal = 20.dp).background(accents.block, RoundedCornerShape(32.dp)) else Modifier.block()
                    Spacer(Modifier.fillMaxWidth().height(126.dp).then(block))
                    LargeCover(book, covers, width = 148.dp, maxHeight = 218.dp, modifier = Modifier.padding(top = 4.dp))
                }
                Text(
                    text = book.title,
                    modifier = Modifier.padding(start = SIDE, end = SIDE, top = 20.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    textAlign = TextAlign.Center,
                )
                book.author?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(start = SIDE, end = SIDE, top = 6.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Details(book, about)
            }
            MainButton(
                text = stringResource(R.string.start_reading),
                modifier = Modifier.navigationBarsPadding().padding(horizontal = SIDE, vertical = 12.dp).fillMaxWidth(),
                onClick = onStart,
            )
        }
    }
}

@Composable
private fun Details(book: StoredBook, about: BookAbout) = Column(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 20.dp)) {
    val context = LocalContext.current
    val locale = remember { Locale.forLanguageTag("vi") }
    val size by produceState<String?>(null, book.id) {
        value = withContext(Dispatchers.IO) {
            // Unpacked books that were copied into the app have no file any more.
            Phone.find(book.source)?.size?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
        }
    }
    val series = about.series?.let { if (about.volume == null) it else stringResource(R.string.about_volume, it, about.volume) }
    Detail(R.string.about_series, series)
    Detail(R.string.about_publisher, about.publisher)
    Detail(R.string.about_year, about.year?.toString())
    Detail(R.string.about_language, about.language?.getDisplayLanguage(locale)?.replaceFirstChar { it.titlecase(locale) })
    Detail(R.string.about_subjects, about.subjects.joinToString(", ").ifEmpty { null })
    Detail(R.string.about_file, listOfNotNull(book.formatName, size).joinToString(", "))
    about.description?.let {
        Text(
            text = stringResource(R.string.about_description),
            modifier = Modifier.padding(top = 20.dp, bottom = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        Text(it, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Detail(label: Int, value: String?) {
    if (value == null) return
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = stringResource(label),
            modifier = Modifier.width(112.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
