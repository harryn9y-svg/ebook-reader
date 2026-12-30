package com.ann.ebookreader.ui.theme

import android.content.res.AssetManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.core.view.WindowCompat
import com.ann.ebookreader.settings.AppLook
import com.ann.ebookreader.settings.PageColors

/** Everything around the pages of the books. [page] is the open one: the lines on it are in its colors, not in those of the [look]. */
@Composable
fun AppTheme(
    look: AppLook,
    dark: Boolean,
    page: PageColors? = null,
    content: @Composable () -> Unit,
) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    if (window != null) {
        // Only when they change: a screen may have set its own since.
        DisposableEffect(window, view, dark) {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            onDispose {}
        }
    }
    val assets = LocalContext.current.assets
    val accents = Accents.of(look, dark)
    val forms = Forms.of(look)
    MaterialTheme(
        colorScheme = remember(accents, page) { scheme(accents, page) },
        typography = remember(assets, look) { typography(assets, look) },
        shapes = remember(forms) { shapes(forms) },
    ) {
        CompositionLocalProvider(
            LocalAccents provides accents,
            LocalForms provides forms,
            LocalPageMuted provides (page?.let { Color(it.muted.toColorInt()) } ?: accents.muted),
            content = content,
        )
    }
}

/** For small words on the page of a book. */
internal val LocalPageMuted = staticCompositionLocalOf { Color.Gray }

private fun shapes(forms: Forms): Shapes {
    // Material asks for corners it can take apart; the only other shape here has none.
    fun corners(shape: Shape) = shape as? CornerBasedShape ?: RoundedCornerShape(0.dp)
    return Shapes(
        extraSmall = corners(forms.menu),
        small = corners(forms.segment),
        medium = corners(forms.button),
        large = corners(forms.card),
        extraLarge = corners(forms.card),
    )
}

/** Inter holds every weight in one file; the reader's page uses the same one. The other fonts have a file for each. */
@OptIn(ExperimentalTextApi::class)
private fun typography(assets: AssetManager, look: AppLook): Typography {
    fun font(name: String, weight: FontWeight) = Font("fonts/$name.ttf", assets, weight)
    val text = when (look) {
        AppLook.SOFT -> FontFamily(font("nunito-500", FontWeight.Normal), font("nunito-700", FontWeight.Medium), font("nunito-700", FontWeight.SemiBold))
        AppLook.LAMP -> FontFamily(
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
                Font("fonts/inter.ttf", assets, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
            },
        )
        AppLook.WOOD -> FontFamily(font("bitter-500", FontWeight.Normal), font("bitter-700", FontWeight.Medium), font("bitter-700", FontWeight.SemiBold))
    }
    val headings = FontFamily(
        font(
            name = when (look) {
                AppLook.SOFT -> "nunito-900"
                AppLook.LAMP -> "literata-500"
                AppLook.WOOD -> "bitter-800"
            },
            weight = FontWeight.SemiBold,
        ),
    )
    fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = text) =
        TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFeatureSettings = "lnum")
    val streak = when (look) {
        AppLook.SOFT -> 34
        AppLook.LAMP -> 56
        AppLook.WOOD -> 42
    }
    return Typography(
        headlineLarge = style(streak, streak + 4, FontWeight.SemiBold, headings),
        headlineSmall = style(24, 30, FontWeight.SemiBold),
        headlineMedium = style(25, 31, FontWeight.SemiBold, headings),
        titleLarge = style(22, 28, FontWeight.SemiBold, headings),
        titleMedium = style(18, 24, FontWeight.SemiBold, headings),
        titleSmall = style(15, 20, FontWeight.Medium),
        bodyLarge = style(16, 22),
        bodyMedium = style(15, 22),
        bodySmall = style(13, 18),
        labelLarge = style(15, 20, FontWeight.Medium),
        labelMedium = style(14, 20),
        labelSmall = style(12, 16),
    )
}

private fun scheme(accents: Accents, page: PageColors?): ColorScheme {
    val paper = accents.paper
    val ink = accents.ink
    return (if (accents.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = accents.main,
        onPrimary = accents.onMain,
        primaryContainer = accents.edge,
        onPrimaryContainer = ink,
        secondary = accents.main,
        onSecondary = accents.onMain,
        secondaryContainer = accents.edge,
        onSecondaryContainer = ink,
        background = page?.let { Color(it.background.toColorInt()) } ?: paper,
        onBackground = page?.let { Color(it.text.toColorInt()) } ?: ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = accents.panel,
        onSurfaceVariant = accents.muted,
        surfaceTint = paper,
        surfaceContainerLowest = accents.panel,
        surfaceContainerLow = accents.panel,
        surfaceContainer = accents.panel,
        surfaceContainerHigh = accents.panel,
        surfaceContainerHighest = accents.edge,
        outline = accents.muted,
        outlineVariant = accents.edge,
    )
}
