package com.ann.ebookreader.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.settings.PageColors
import com.ann.ebookreader.settings.PageFlip
import com.ann.ebookreader.settings.PageRatio
import com.ann.ebookreader.settings.ReaderSettings
import com.ann.ebookreader.settings.TextAlign
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.OptionRow
import com.ann.ebookreader.ui.common.ROW_HEIGHT
import com.ann.ebookreader.ui.common.SliderRow
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** The rows of settings, the same for all books and inside one. */

/** The papers a book can have, whatever the look of the app. */
@Composable
fun ColorsRow(@StringRes label: Int, settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) = Column {
    Row(Modifier.padding(top = 10.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(settings.colors.label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // As far to the sides as the rows around it, although each has room for a finger.
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.SpaceBetween) {
        for (paper in PageColors.SHOWN) PaperChoice(paper, paper == settings.colors) { onChange(settings.withColors(paper)) }
    }
}

@Composable
private fun PaperChoice(paper: PageColors, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(paper.label)
    val isInk = accents.look == AppLook.WOOD
    Box(
        Modifier.size(46.dp, 50.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(44.dp).border(3.dp, accents.main, forms.dot))
        Box(
            Modifier.size(36.dp).background(Color(paper.background.toColorInt()), forms.dot)
                .border(if (isInk) 2.dp else 1.dp, if (isInk) accents.line else accents.muted, forms.dot),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(20.dp), tint = Color(paper.text.toColorInt()))
        }
    }
}

private val PageColors.label: Int
    @StringRes get() = when (this) {
        PageColors.WHITE -> R.string.colors_white
        PageColors.LIGHT -> R.string.colors_light
        PageColors.SEPIA -> R.string.colors_sepia
        PageColors.GREEN -> R.string.colors_green
        PageColors.BLUE -> R.string.colors_blue
        PageColors.DARK -> R.string.colors_dark
    }

@Composable
fun LetterRows(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    SliderRow(R.string.font_size, settings.fontSize, ReaderSettings.FONT_SIZE) { onChange(settings.copy(fontSize = it)) }
    SliderRow(R.string.weight, settings.weight, ReaderSettings.WEIGHT) { onChange(settings.copy(weight = it)) }
    SliderRow(R.string.letter_gap, settings.letterGap, ReaderSettings.GAP, ::percent) {
        onChange(settings.copy(letterGap = it))
    }
    SliderRow(R.string.word_gap, settings.wordGap, ReaderSettings.GAP, ::percent) {
        onChange(settings.copy(wordGap = it))
    }
}

@Composable
fun ParagraphRows(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    val asBook = stringResource(R.string.as_book)
    Row(Modifier.fillMaxWidth().height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.align), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        for ((align, icon, label) in ALIGNMENTS) {
            val selected = align == settings.align
            IconAction(
                icon = icon,
                label = label,
                // Tapping the chosen one again gives the paragraphs back to the book.
                onClick = { onChange(settings.copy(align = if (selected) TextAlign.BOOK else align)) },
                modifier = Modifier
                    .clip(forms.button)
                    .background(if (selected) MaterialTheme.colorScheme.outlineVariant else Color.Transparent),
            )
        }
    }
    SliderRow(R.string.line_height, settings.lineHeight, ReaderSettings.LINE_HEIGHT, { decimal(it / 10) }) {
        onChange(settings.copy(lineHeight = it))
    }
    SliderRow(R.string.paragraph_gap, settings.paragraphGap, ReaderSettings.PARAGRAPH_GAP, { if (it < 0) asBook else percent(it) }) {
        onChange(settings.copy(paragraphGap = it))
    }
    SliderRow(R.string.indent, settings.indent, ReaderSettings.INDENT, ::decimal) {
        onChange(settings.copy(indent = it))
    }
}

private fun percent(value: Int) = "$value%"

private fun decimal(tenths: Int) = "${tenths / 10}.${tenths % 10}"

private val ALIGNMENTS = listOf(
    Triple(TextAlign.LEFT, R.drawable.ic_align_left, R.string.align_left),
    Triple(TextAlign.CENTER, R.drawable.ic_align_center, R.string.align_center),
    Triple(TextAlign.RIGHT, R.drawable.ic_align_right, R.string.align_right),
    Triple(TextAlign.JUSTIFY, R.drawable.ic_align_justify, R.string.align_justify),
)

@Composable
fun MarginRows(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    val scale = ReaderSettings.MARGIN
    SliderRow(R.string.margin_sides, settings.marginSides, scale) { onChange(settings.copy(marginSides = it)) }
    SliderRow(R.string.margin_top, settings.marginTop, scale) { onChange(settings.copy(marginTop = it)) }
    SliderRow(R.string.margin_bottom, settings.marginBottom, scale) { onChange(settings.copy(marginBottom = it)) }
}

@Composable
fun TextModeRows(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    ModeRow(settings.pagedText) { onChange(settings.copy(pagedText = it)) }
    if (settings.pagedText) FlipRow(settings.flipText) { onChange(settings.copy(flipText = it)) }
}

@Composable
private fun FlipRow(flip: PageFlip, onChange: (PageFlip) -> Unit) = OptionRow(
    label = stringResource(R.string.flip),
    options = listOf(
        PageFlip.SLOW to stringResource(R.string.flip_slow),
        PageFlip.NORMAL to stringResource(R.string.flip_normal),
        PageFlip.FAST to stringResource(R.string.flip_fast),
        PageFlip.OFF to stringResource(R.string.off),
    ),
    selected = flip,
    onSelect = onChange,
)

/** The direction only matters to turned pages, the gap only to scrolled ones. */
@Composable
fun ComicModeRows(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    ModeRow(settings.pagedComic) { onChange(settings.copy(pagedComic = it)) }
    if (settings.pagedComic) {
        val original = stringResource(R.string.ratio_original)
        SliderRow(R.string.page_ratio, settings.ratio.ordinal, PageRatio.SCALE, { ratioName(PageRatio.entries[it], original) }) {
            onChange(settings.copy(ratio = PageRatio.entries[it]))
        }
        FlipRow(settings.flipComic) { onChange(settings.copy(flipComic = it)) }
        CropRow(settings, onChange)
        OptionRow(
            label = stringResource(R.string.direction),
            options = listOf(false to stringResource(R.string.left_to_right), true to stringResource(R.string.right_to_left)),
            selected = settings.rightToLeft,
        ) { onChange(settings.copy(rightToLeft = it)) }
    } else {
        SliderRow(R.string.page_gap, settings.pageGap, ReaderSettings.PAGE_GAP) { onChange(settings.copy(pageGap = it)) }
        CropRow(settings, onChange)
    }
}

@Composable
private fun CropRow(settings: ReaderSettings, onChange: (ReaderSettings) -> Unit) = OptionRow(
    label = stringResource(R.string.crop),
    options = listOf(true to stringResource(R.string.on), false to stringResource(R.string.off)),
    selected = settings.crop,
) { onChange(settings.copy(crop = it)) }

private fun ratioName(ratio: PageRatio, original: String) = if (ratio == PageRatio.ORIGINAL) original else "${ratio.wide}:${ratio.high}"

@Composable
private fun ModeRow(paged: Boolean, onChange: (Boolean) -> Unit) = OptionRow(
    label = stringResource(R.string.reading_mode),
    options = listOf(false to stringResource(R.string.scroll), true to stringResource(R.string.turn_pages)),
    selected = paged,
    onSelect = onChange,
)
