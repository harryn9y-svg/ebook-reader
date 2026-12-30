package com.ann.ebookreader.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ann.ebookreader.R
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.progress.Tick
import com.ann.ebookreader.ui.theme.Accents
import com.ann.ebookreader.ui.theme.Forms
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents

/** The looks to choose from, each with a small picture of the first screen. */
@Composable
fun LookCards(chosen: AppLook, onChoose: (AppLook) -> Unit) {
    // On its side the phone would show little else.
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).selectableGroup(), Arrangement.spacedBy(14.dp)) {
        for (look in AppLook.entries) LookCard(look, look == chosen, Modifier.weight(1f)) { onChoose(look) }
    }
}

@Composable
private fun LookCard(look: AppLook, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val now = accents
    val shape = Forms.of(look).let { if (look == AppLook.SOFT) it.segment else it.chip }
    Column(modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.BottomEnd) {
            val picture = Accents.of(look, look.startsDark)
            Canvas(Modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).clip(shape).background(picture.paper)) {
                scale(size.width / WIDTH, pivot = Offset.Zero) { home(picture) }
            }
            Box(Modifier.matchParentSize().border(if (selected) 3.dp else 1.dp, if (selected) now.line.takeIf { now.look == AppLook.WOOD } ?: now.main else now.muted, shape))
            if (selected) {
                Box(Modifier.padding(8.dp).size(26.dp).background(now.main, Forms.of(now.look).dot), Alignment.Center) { Tick(18.dp, now.onMain, 3f) }
            }
        }
        Text(
            text = stringResource(look.label),
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            color = if (selected) now.ink else now.muted,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

private val AppLook.label: Int
    @StringRes get() = when (this) {
        AppLook.SOFT -> R.string.look_soft
        AppLook.LAMP -> R.string.look_lamp
        AppLook.WOOD -> R.string.look_wood
    }

private const val WIDTH = 104f
private const val HEIGHT = 118f

private val BOOKS = listOf(Color(0xFF1F3A4D) to 0.14f, Color(0xFFB23A2B) to 0.6f)

/** In units of which the picture is [WIDTH] wide. */
private fun DrawScope.home(colors: Accents) {
    fun box(color: Color, x: Float, y: Float, width: Float, height: Float, corner: Float = 0f) =
        drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(corner))

    fun frame(x: Float, y: Float, width: Float, height: Float) = drawRect(WOOD_INK, Offset(x, y), Size(width, height), style = Stroke(1.5f))
    val counts = listOf(colors.reading, colors.finished, colors.all)
    when (colors.look) {
        AppLook.SOFT -> {
            box(colors.ink, 8f, 10f, 38f, 8f, 4f)
            box(colors.block, 8f, 25f, 88f, 34f, 11f)
            for (i in 0..4) drawCircle(if (i < 3) colors.main else colors.field, 6f, Offset(18f + i * 17, 42f))
            counts.forEachIndexed { i, color -> box(color, 8f + i * 30, 65f, 28f, 16f, 8f) }
            BOOKS.forEachIndexed { i, (cover, _) ->
                box(colors.panel, 8f, 87f + i * 18, 88f, 14f, 7f)
                box(cover, 11f, 89f + i * 18, 8f, 10f, 3f)
            }
        }
        AppLook.LAMP -> {
            val light = Path().apply {
                moveTo(26f, 0f)
                lineTo(0f, 52f)
                lineTo(0f, 72f)
                lineTo(82f, 72f)
                lineTo(40f, 0f)
                close()
            }
            colors.light?.let { drawPath(light, it.second) }
            box(colors.ink, 8f, 20f, 44f, 10f, 2f)
            box(colors.line, 0f, 72f, WIDTH, 1f)
            for (i in 0..4) drawCircle(if (i < 3) colors.spark else colors.faint, if (i < 3) 6f else 1.5f, Offset(15f + i * 18, 52f))
            BOOKS.forEachIndexed { i, (cover, read) ->
                box(cover, 8f, 81f + i * 20, 10f, 15f, 1f)
                box(colors.track, 25f, 88f + i * 20, 70f, 2f)
                box(colors.main, 25f, 88f + i * 20, 70 * read, 2f)
            }
        }
        AppLook.WOOD -> {
            for (i in 0 until 8) {
                val arch = Path().apply { addOval(Rect(i * 13f, 50f, (i + 1) * 13f, 62f)) }
                drawPath(arch, colors.block)
                drawPath(arch, WOOD_INK, style = Stroke(1.5f))
            }
            box(colors.block, 0f, 0f, WIDTH, 56.5f)
            box(colors.onBlock, 8f, 12f, 40f, 10f)
            for (i in 0..4) {
                box(if (i < 3) colors.spark else colors.field, 8f + i * 18, 32f, 14f, 14f)
                frame(8f + i * 18, 32f, 14f, 14f)
            }
            counts.forEachIndexed { i, color ->
                box(color, 10f + i * 30, 72f, 25f, 13f)
                frame(8f + i * 30, 70f, 25f, 13f)
            }
            box(BOOKS[0].first, 8f, 92f, 15f, 21f)
            frame(8f, 92f, 15f, 21f)
            box(colors.track, 30f, 100f, 66f, 6f)
            box(colors.main, 30f, 100f, 24f, 6f)
            frame(30f, 100f, 66f, 6f)
        }
    }
}
