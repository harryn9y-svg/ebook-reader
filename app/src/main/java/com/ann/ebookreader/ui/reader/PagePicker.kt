package com.ann.ebookreader.ui.reader

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.Scale
import com.ann.ebookreader.ui.common.IconAction
import com.ann.ebookreader.ui.common.LineSlider
import com.ann.ebookreader.ui.common.MainButton
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms
import kotlinx.coroutines.delay

/** Pictures of the pages, for books made of pictures. [ratios] are heights for a width of 1; [large] takes the width it is shown in. */
class Thumbnails(val ratios: List<Float>, val load: suspend (Int) -> Bitmap?, val large: suspend (page: Int, width: Int) -> Bitmap?)

/**
 * Picks a page of a comic or PDF: the chosen one large, and all of them in small below, so that one sees what
 * happens around it. Scrolling the small ones only looks; a tap, the slider or a number chooses. [fromRight]
 * for books read that way.
 */
@Composable
fun PagePicker(page: Int, thumbnails: Thumbnails, fromRight: Boolean, onCancel: () -> Unit, onGo: (Int) -> Unit) {
    val pageCount = thumbnails.ratios.size
    val choice = remember { PageChoice(page, pageCount) }
    val focus = LocalFocusManager.current
    val pick = { new: Int ->
        focus.clearFocus()
        choice.pick(new)
    }
    BackHandler(onBack = onCancel)
    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.topBarPadding()) {
            val width = maxWidth
            val height = maxHeight
            if (width > height) {
                Row {
                    Column(Modifier.width(width * 0.45f).verticalScroll(rememberScrollState())) {
                        ChosenPage(choice, page, thumbnails, fromRight, height - 130.dp, pick, onCancel, onGo)
                    }
                    PageGrid(choice.page, page, thumbnails, fromRight, pick, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column {
                    ChosenPage(choice, page, thumbnails, fromRight, height * 0.4f, pick, onCancel, onGo)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PageGrid(choice.page, page, thumbnails, fromRight, pick, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ChosenPage(
    choice: PageChoice,
    reading: Int,
    thumbnails: Thumbnails,
    fromRight: Boolean,
    room: Dp,
    onPick: (Int) -> Unit,
    onCancel: () -> Unit,
    onGo: (Int) -> Unit,
) {
    val pageCount = thumbnails.ratios.size
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.padding(start = 6.dp, end = SIDE), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_close, R.string.cancel, onCancel)
        Text(stringResource(R.string.go_to_page), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    }
    val height = room.coerceIn(180.dp, 306.dp)
    Row(Modifier.padding(horizontal = SIDE).height(height), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        LargePage(choice.page, thumbnails, Modifier.size(height * (2f / 3), height))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PageOrPercent(choice)
            NumberField(choice, Modifier.fillMaxWidth().height(if (height < 260.dp) 48.dp else 60.dp))
            Column {
                Text(
                    text = if (choice.percent) stringResource(R.string.page_with_total, choice.page, pageCount) else stringResource(R.string.page_total, pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
                Text(stringResource(R.string.reading_page, reading), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            Spacer(Modifier.weight(1f))
            MainButton(stringResource(R.string.go_there), Modifier.fillMaxWidth(), enabled = choice.isValid) { onGo(choice.page) }
        }
    }
    val scale = remember(pageCount) { Scale(1..pageCount.coerceAtLeast(2), 1) }
    LineSlider(
        name = stringResource(R.string.go_to_page),
        value = choice.page,
        scale = scale,
        modifier = Modifier.padding(horizontal = SIDE, vertical = 4.dp),
        fromRight = fromRight,
        onChange = { onPick(it.coerceAtMost(pageCount)) },
    )
}

@Composable
private fun LargePage(page: Int, thumbnails: Thumbnails, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = thumbnails.ratios.getOrElse(page - 1) { 1.5f }.coerceIn(0.3f, MOST_RATIO)
        val width = minOf(maxWidth, maxHeight / ratio)
        val pixels = with(LocalDensity.current) { width.roundToPx() }
        val picture by produceState<Bitmap?>(null, page, pixels) {
            // The slider may rush on.
            delay(40)
            thumbnails.large(page - 1, pixels)?.let { value = it }
        }
        PagePicture(picture, Modifier.size(width, width * ratio).border(1.dp, MaterialTheme.colorScheme.outlineVariant))
    }
}

/** All pages in small. Follows the chosen one, but may be scrolled away from it. */
@Composable
private fun PageGrid(chosen: Int, reading: Int, thumbnails: Thumbnails, fromRight: Boolean, onPick: (Int) -> Unit, modifier: Modifier) {
    // One line above the page being read, for what came before it.
    val grid = remember { LazyGridState((chosen - 1 - COLUMNS).coerceAtLeast(0) / COLUMNS * COLUMNS) }
    LaunchedEffect(chosen) {
        val info = grid.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == chosen - 1 }
        val isSeen = item != null && item.offset.y >= info.viewportStartOffset && item.offset.y + item.size.height <= info.viewportEndOffset
        if (info.visibleItemsInfo.isNotEmpty() && !isSeen) grid.scrollToItem((chosen - 1 - COLUMNS).coerceAtLeast(0) / COLUMNS * COLUMNS)
    }
    val own = LocalLayoutDirection.current
    CompositionLocalProvider(LocalLayoutDirection provides if (fromRight) LayoutDirection.Rtl else own) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            state = grid,
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer),
            contentPadding = PaddingValues(
                start = SIDE,
                top = 14.dp,
                end = SIDE,
                bottom = 14.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(thumbnails.ratios.size, key = { it }) { index ->
                SmallPage(thumbnails, index + 1, isChosen = index + 1 == chosen, isRead = index + 1 == reading, onClick = { onPick(index + 1) })
            }
        }
    }
}

@Composable
private fun SmallPage(thumbnails: Thumbnails, page: Int, isChosen: Boolean, isRead: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Stops loading when the page leaves the screen.
    val picture by produceState<Bitmap?>(null, page) { value = thumbnails.load(page - 1) }
    val label = stringResource(if (isRead) R.string.reading_page else R.string.page_number, page)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.clickable(onClick = onClick).semantics {
            contentDescription = label
            selected = isChosen
        },
    ) {
        PagePicture(
            picture = picture,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3)
                .border(if (isChosen) 3.dp else 1.dp, if (isChosen) scheme.onSurface else scheme.outlineVariant)
                .padding(if (isChosen) 3.dp else 1.dp),
        )
        Box(
            Modifier
                .clearAndSetSemantics {}
                .background(if (isRead) accents.readingLabel.paper else scheme.surfaceContainer, forms.label)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            Text(
                text = "$page",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isChosen || isRead) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isRead) accents.readingLabel.ink else scheme.onSurface,
            )
        }
    }
}

/** The top of a page that is taller than its place. */
@Composable
private fun PagePicture(picture: Bitmap?, modifier: Modifier) = Box(modifier.background(MaterialTheme.colorScheme.outlineVariant)) {
    if (picture != null) {
        Image(picture.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    }
}

private const val COLUMNS = 4

/** Long strips are shown from their top. */
private const val MOST_RATIO = 2f
