package com.ann.ebookreader.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ann.ebookreader.progress.DayMark
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.ui.theme.WOOD_INK
import com.ann.ebookreader.ui.theme.accents
import com.ann.ebookreader.ui.theme.forms

/** One day on the colored top: a tick, a dash, nothing yet, or how far today is with its [minutes] of [goal]. */
@Composable
internal fun DayMarkView(mark: DayMark, minutes: Int, goal: Int) {
    val done = (minutes.toFloat() / goal).coerceIn(0f, 1f)
    when (accents.look) {
        AppLook.SOFT -> SoftDay(mark, minutes, done)
        AppLook.LAMP -> LampDay(mark, minutes, done)
        AppLook.WOOD -> WoodDay(mark, minutes, done)
    }
}

@Composable
private fun SoftDay(mark: DayMark, minutes: Int, done: Float) {
    val colors = accents
    val fill = when (mark) {
        DayMark.MET -> colors.main
        DayMark.OPEN -> Color.Transparent
        DayMark.MISSED, DayMark.NONE -> colors.faint
    }
    Box(Modifier.size(40.dp).background(fill, CircleShape), Alignment.Center) {
        when (mark) {
            DayMark.MET -> Tick(24.dp, colors.onMain, 3.4f)
            DayMark.MISSED -> Dash(colors.onBlockMuted, 3.dp)
            DayMark.OPEN -> {
                Ring(done, colors.spark, colors.faint, 6.dp)
                Minutes(minutes, colors.onBlock)
            }
            DayMark.NONE -> Unit
        }
    }
}

@Composable
private fun LampDay(mark: DayMark, minutes: Int, done: Float) {
    val colors = accents
    val fill = if (mark == DayMark.MET) Modifier.background(colors.spark, CircleShape) else if (mark == DayMark.MISSED) Modifier.border(1.5.dp, colors.faint, CircleShape) else Modifier
    Box(Modifier.size(38.dp).then(fill), Alignment.Center) {
        when (mark) {
            DayMark.MET -> Tick(20.dp, colors.readingLabel.ink, 2.6f)
            DayMark.MISSED -> Dash(colors.onBlockMuted, 1.5.dp)
            DayMark.OPEN -> {
                Ring(done, colors.spark, colors.faint, 3.dp)
                Minutes(minutes, colors.spark)
            }
            DayMark.NONE -> Box(Modifier.size(6.dp).background(colors.faint, CircleShape))
        }
    }
}

@Composable
private fun WoodDay(mark: DayMark, minutes: Int, done: Float) {
    val colors = accents
    val fill = when (mark) {
        DayMark.MET -> colors.spark
        DayMark.MISSED, DayMark.OPEN -> colors.faint
        DayMark.NONE -> colors.field
    }
    Box(Modifier.size(40.dp).background(fill).border(forms.line, WOOD_INK), Alignment.Center) {
        when (mark) {
            DayMark.MET -> Tick(26.dp, WOOD_INK, 3.6f)
            DayMark.MISSED -> Dash(WOOD_INK, 3.dp)
            DayMark.OPEN -> {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(done).background(colors.spark))
                Box(Modifier.size(40.dp).border(forms.line, WOOD_INK))
                Minutes(minutes, WOOD_INK)
            }
            DayMark.NONE -> Unit
        }
    }
}

@Composable
private fun Minutes(minutes: Int, color: Color) = Text("$minutes", fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)

/** Fills the box it is in. */
@Composable
internal fun BoxScope.Ring(done: Float, color: Color, track: Color, width: Dp) = Canvas(Modifier.matchParentSize()) {
    val stroke = Stroke(width.toPx(), cap = StrokeCap.Round)
    val corner = Offset(stroke.width / 2, stroke.width / 2)
    val oval = Size(size.width - stroke.width, size.height - stroke.width)
    drawArc(track, 0f, 360f, useCenter = false, topLeft = corner, size = oval, style = stroke)
    if (done > 0) drawArc(color, -90f, 360 * done.coerceAtMost(1f), useCenter = false, topLeft = corner, size = oval, style = stroke)
}

/** [weight] is how thick it is in a picture of 24. */
@Composable
internal fun Tick(size: Dp, color: Color, weight: Float) = Canvas(Modifier.size(size)) {
    val unit = this.size.width / 24
    val path = Path().apply {
        moveTo(5 * unit, 12.5f * unit)
        lineTo(10 * unit, 17.5f * unit)
        lineTo(19 * unit, 7 * unit)
    }
    drawPath(path, color, style = Stroke(weight * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun Dash(color: Color, height: Dp) = Box(Modifier.size(12.dp, height).background(color))
