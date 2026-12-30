package com.ann.ebookreader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.reader.PageJump
import com.ann.ebookreader.settings.Scale
import com.ann.ebookreader.ui.common.LineSlider
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import com.ann.ebookreader.ui.common.SideButton
import com.ann.ebookreader.ui.common.Tabs
import com.ann.ebookreader.ui.theme.forms
import kotlinx.coroutines.delay

/** The page chosen so far, from 1, typed as a number or as a percentage. */
class PageChoice(page: Int, private val pageCount: Int) {
    var page by mutableIntStateOf(page)
        private set

    var percent by mutableStateOf(false)
        private set

    /** Null while the number follows the slider. */
    private var typed by mutableStateOf<String?>(null)

    val text get() = typed ?: PageJump.show(page, percent, pageCount)
    val isValid get() = typed.let { it == null || PageJump.parse(it, percent, pageCount) != null }

    fun type(text: String) {
        typed = text
        PageJump.parse(text, percent, pageCount)?.let { page = it }
    }

    fun pick(page: Int) {
        this.page = page
        typed = null
    }

    fun count(inPercent: Boolean) {
        percent = inPercent
        typed = null
    }
}

/**
 * Picks a page, given as a number or a percentage. The book behind shows the chosen page through
 * [onPreview]; the reader then either goes there or is taken back. While typing only the number and the
 * buttons stay, so that the page above the keyboard can be seen. Books made of pictures have [PagePicker].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoToSheet(
    page: Int,
    pageCount: Int,
    onPreview: (Int) -> Unit,
    onCancel: () -> Unit,
    onGo: (Int) -> Unit,
) {
    val choice = remember { PageChoice(page, pageCount) }
    val chosen = choice.page
    var previewed by remember { mutableIntStateOf(page) }
    LaunchedEffect(chosen) {
        // Pages that only rush past are not drawn.
        delay(200)
        if (chosen != previewed) {
            onPreview(chosen)
            previewed = chosen
        }
    }
    val typing = WindowInsets.isImeVisible
    val focus = LocalFocusManager.current
    Sheet(onCancel) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(horizontal = SIDE), verticalAlignment = Alignment.CenterVertically) {
                NumberField(choice, Modifier.size(92.dp, 48.dp))
                Text(
                    text = if (choice.percent) stringResource(R.string.percent_page, chosen) else "/ $pageCount",
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PageOrPercent(choice)
            }
            Column(Modifier.padding(horizontal = SIDE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!typing) {
                    val scale = remember(pageCount) { Scale(1..pageCount.coerceAtLeast(2), 1) }
                    LineSlider(stringResource(R.string.go_to_page), chosen, scale) {
                        focus.clearFocus()
                        choice.pick(it)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SideButton(stringResource(R.string.cancel), Modifier.weight(1f), onClick = onCancel)
                    MainButton(stringResource(R.string.go_there), Modifier.weight(1f), enabled = choice.isValid) { onGo(chosen) }
                }
            }
        }
    }
}

@Composable
fun PageOrPercent(choice: PageChoice) = Tabs(
    listOf(false to stringResource(R.string.by_page), true to stringResource(R.string.by_percent)),
    selected = choice.percent,
    onSelect = choice::count,
)

@Composable
fun NumberField(choice: PageChoice, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    BasicTextField(
        value = choice.text,
        onValueChange = { new -> choice.type(new.filter(Char::isDigit).take(6)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall.copy(color = scheme.onSurface, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(scheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        // Done only closes the keyboard; going there is a choice of its own.
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = modifier,
        decorationBox = { field ->
            Box(
                Modifier.fillMaxSize().border(1.dp, if (choice.isValid) scheme.outline else scheme.error, forms.button).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { field() }
        },
    )
}

/** Shown over the page while it is only being looked at. */
@Composable
fun PreviewLabel(page: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = stringResource(R.string.preview_page, page),
        modifier = modifier.topBarPadding().padding(top = 8.dp).background(scheme.onSurface, forms.button).padding(horizontal = 14.dp, vertical = 8.dp),
        color = scheme.surface,
        style = MaterialTheme.typography.bodySmall,
    )
}
