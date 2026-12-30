package com.ann.ebookreader.ui.settings

import android.content.res.AssetManager
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ann.ebookreader.R
import com.ann.ebookreader.fonts.FontFamilies
import com.ann.ebookreader.fonts.FontFamily as BookFont
import com.ann.ebookreader.fonts.FontLibrary
import com.ann.ebookreader.fonts.FontNews
import com.ann.ebookreader.fonts.FontsState
import com.ann.ebookreader.settings.ReaderFont
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LinkRow
import com.ann.ebookreader.ui.common.ROW_HEIGHT
import com.ann.ebookreader.ui.common.SectionTitle
import com.ann.ebookreader.ui.theme.forms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The fonts to choose from and what can be done with them. */
class FontOptions(
    val state: FontsState,
    /** The list was opened. */
    val onLoad: () -> Unit,
    val onAdd: (List<Uri>) -> Unit,
    val onRemove: (BookFont) -> Unit,
    val onUndo: () -> Unit,
    val onNewsRead: () -> Unit,
)

@Composable
fun fontOptions(fonts: FontLibrary): FontOptions {
    val state by fonts.state.collectAsStateWithLifecycle()
    return FontOptions(state, fonts::load, fonts::add, fonts::remove, fonts::undoRemove, fonts::endNews)
}

@Composable
fun FontRow(font: String, state: FontsState, onOpen: () -> Unit) =
    LinkRow(stringResource(R.string.font), fontName(font, state), R.drawable.ic_expand, onClick = onOpen)

@Composable
private fun fontName(id: String, state: FontsState): String {
    ReaderFont.entries.find { it.name == id }?.let { return fontName(it) }
    val all = if (id.startsWith(FontFamilies.ADDED)) state.added else state.phone
    return when {
        // Not looked for yet.
        all == null -> id.substringAfter(':')
        else -> all.find { it.id == id }?.name ?: fontName(ReaderFont.BOOK)
    }
}

@Composable
private fun fontName(font: ReaderFont) = when (font) {
    ReaderFont.BOOK -> stringResource(R.string.font_book)
    ReaderFont.SYSTEM -> stringResource(R.string.font_system)
    else -> font.family.orEmpty()
}

/** Takes the place of all settings of the open book. */
@Composable
fun FontPanel(selected: String, options: FontOptions, onPick: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.font), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconAction(R.drawable.ic_close, R.string.close, onClose)
        }
        FontList(selected, options, onPick, Modifier.weight(1f))
    }
}

/** Each font is written in itself. [modifier] must limit the height: only rows in sight load their font. */
@Composable
fun FontList(selected: String, options: FontOptions, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val state = options.state
    // Font files have no type that every file manager knows.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), options.onAdd)
    LaunchedEffect(Unit) { options.onLoad() }
    DisposableEffect(Unit) { onDispose(options.onNewsRead) }
    val added = state.added.orEmpty()
    val phone = state.phone.orEmpty()
    // A font that is gone leaves the text to the book.
    val isGone = FontFamilies.isId(selected) && state.added != null && state.phone != null && (added + phone).none { it.id == selected }
    val current = if (isGone) ReaderFont.BOOK.name else selected
    Column(modifier) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            own(ReaderFont.BOOK, current, onPick)
            if (added.isNotEmpty()) {
                title(R.string.fonts_added)
                items(added, key = { it.id }) { font -> FamilyRow(font, current, onPick) { options.onRemove(font) } }
            }
            title(R.string.fonts_phone)
            own(ReaderFont.SYSTEM, current, onPick)
            items(phone, key = { it.id }) { FamilyRow(it, current, onPick) }
            title(R.string.fonts_bundled)
            ReaderFont.entries.filter { it.bundled }.forEach { own(it, current, onPick) }
        }
        state.news?.let { News(it, options.onUndo, options.onNewsRead) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().height(ROW_HEIGHT).clickable(role = Role.Button) { picker.launch(arrayOf("*/*")) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.add_font), style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun LazyListScope.title(text: Int) = item(key = text) { SectionTitle(stringResource(text), Modifier.padding(top = 14.dp)) }

private fun LazyListScope.own(font: ReaderFont, selected: String, onPick: (String) -> Unit) = item(key = font.name) {
    val assets = LocalContext.current.assets
    val look = typeface(font) { if (font.bundled) bundled(assets, font) else null }
    FontChoice(fontName(font), look, font.name == selected, onPick = { onPick(font.name) })
}

/** Android cannot read the web fonts of the page, so for those there is a copy with just the letters of the name. */
private fun bundled(assets: AssetManager, font: ReaderFont): Typeface? {
    val name = font.name.lowercase()
    return Typeface.Builder(assets, if (font == ReaderFont.INTER) "fonts/$name.ttf" else "fonts/$name-name.ttf").build()
}

@Composable
private fun FamilyRow(font: BookFont, selected: String, onPick: (String) -> Unit, onRemove: (() -> Unit)? = null) {
    val look = typeface(font) { Typeface.Builder(font.regular.file).build() }
    FontChoice(font.name, look, font.id == selected, font.vietnamese, onPick = { onPick(font.id) }, onRemove = onRemove)
}

/** The font's look once it is loaded, the app's own until then and when it cannot be loaded. */
@Composable
private fun typeface(key: Any, load: () -> Typeface?): FontFamily? {
    val look by produceState<FontFamily?>(null, key) {
        value = withContext(Dispatchers.IO) { runCatching(load).getOrNull() }?.let { FontFamily(it) }
    }
    return look
}

@Composable
private fun FontChoice(
    name: String,
    look: FontFamily?,
    selected: Boolean,
    vietnamese: Boolean = true,
    onPick: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = ROW_HEIGHT).selectable(selected, role = Role.RadioButton, onClick = onPick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, fontFamily = look, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!vietnamese) {
                    Text(stringResource(R.string.font_lacks_marks), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
        }
        if (onRemove != null) {
            IconButton(onRemove) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_font, name), Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun News(news: FontNews, onUndo: () -> Unit, onRead: () -> Unit) {
    LaunchedEffect(news) {
        delay(NEWS_TIME)
        onRead()
    }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .background(scheme.primary, forms.button)
            .padding(horizontal = 16.dp)
            .heightIn(min = 44.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(newsText(news), Modifier.weight(1f).padding(vertical = 8.dp), color = scheme.onPrimary, fontSize = 14.sp)
        if (news is FontNews.Removed) {
            Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onUndo).padding(start = 16.dp), Alignment.Center) {
                Text(stringResource(R.string.undo), color = scheme.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun newsText(news: FontNews): String = when (news) {
    is FontNews.Removed -> stringResource(R.string.font_removed, news.name)
    is FontNews.Added -> listOfNotNull(
        when {
            news.names.isEmpty() -> null
            news.names.size == 1 && news.failed.isEmpty() -> stringResource(R.string.font_added, news.names[0])
            else -> stringResource(R.string.fonts_added_count, news.names.size)
        },
        news.known.ifEmpty { null }?.let { stringResource(R.string.font_known, it.joinToString()) },
        news.failed.ifEmpty { null }?.let { stringResource(R.string.font_failed, it.joinToString()) },
    ).joinToString(". ")
}

private const val NEWS_TIME = 5_000L
