package com.ann.ebookreader.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.ann.ebookreader.settings.ReaderSettings

/** What every color on the screen is multiplied with; white changes nothing. Panels and menus are windows of their own and ask for it. */
val LocalWarmLight = compositionLocalOf { Color.White }

/** Takes away blue and some green. Black stays black, which a colored veil over the page would not leave it. */
fun warmLight(settings: ReaderSettings): Color {
    if (!settings.warm) return Color.White
    val part = settings.warmth / 100f
    return Color(1f, 1 - LESS_GREEN * part, 1 - LESS_BLUE * part)
}

/** Shows [content] in the light that [settings] ask for. */
@Composable
fun WarmLight(settings: ReaderSettings, content: @Composable () -> Unit) {
    val light = warmLight(settings)
    CompositionLocalProvider(LocalWarmLight provides light) {
        Box(Modifier.litBy(light), propagateMinConstraints = true) { content() }
    }
}

/** Colors all that lies here, with what is around it in the same window or panel: that has edges without content. */
fun Modifier.litBy(light: Color) = if (light == Color.White) this else drawWithContent {
    drawContent()
    drawRect(light, Offset(-size.width, -size.height), Size(3 * size.width, 3 * size.height), blendMode = BlendMode.Modulate)
}

/** Gives a picture of the lit screen its own colors back, so that it can be shown in that [light] again. Null when they are the same. */
fun unlit(light: Color): ColorFilter? =
    if (light == Color.White) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1 / light.red, 1 / light.green, 1 / light.blue, 1f) })

private const val LESS_GREEN = 0.25f
private const val LESS_BLUE = 0.65f
