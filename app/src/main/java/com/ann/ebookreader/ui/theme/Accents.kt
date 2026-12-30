package com.ann.ebookreader.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ann.ebookreader.settings.AppLook

/** The color of a small label and of the words on it. */
class LabelColors(val paper: Color, val ink: Color)

/** All colors of a look by day or by night. The page of a book has its own, see PageColors. */
class Accents(
    val look: AppLook,
    val dark: Boolean,
    val paper: Color,
    val ink: Color,
    val muted: Color,
    /** Sheets, menus and cards. */
    val panel: Color,
    /** Hairlines, and what is quietly chosen. */
    val edge: Color,
    /** Outlines, in looks that draw them. */
    val line: Color,
    /** Buttons and how far a book was read. */
    val main: Color,
    val onMain: Color,
    /** The part of a bar of progress that is still to come. */
    val track: Color,
    /** The top of a screen. */
    val block: Color,
    val onBlock: Color,
    val onBlockMuted: Color,
    /** Something to write in, and an empty day, on the block. */
    val field: Color,
    /** Asks to be seen on the block. */
    val spark: Color,
    /** A day without enough reading. */
    val faint: Color,
    /** Behind the numbers of books. */
    val reading: Color,
    val finished: Color,
    val all: Color,
    val onCount: Color,
    /** The bar that leads back into a book. */
    val goOn: Color,
    val onGoOn: Color,
    val goOnSpark: Color,
    /** The light of the lamp, its inner part second. */
    val light: Pair<Color, Color>? = null,
    val readingLabel: LabelColors,
    val finishedLabel: LabelColors,
    val unreadLabel: LabelColors,
) {
    val blockLine = onBlockMuted.copy(alpha = 0.35f)

    /** Words about something that does not work, or cannot be undone. */
    val warning = if (dark) Color(0xFFF0A29B) else Color(0xFFA8322A)

    /** Whether the clock stands on something dark while the top of a screen is behind it. */
    val isTopDark = dark || look != AppLook.SOFT

    companion object {
        fun of(look: AppLook, dark: Boolean): Accents = when (look) {
            AppLook.SOFT -> if (dark) SOFT_NIGHT else SOFT_DAY
            AppLook.LAMP -> if (dark) LAMP_NIGHT else LAMP_DAY
            AppLook.WOOD -> if (dark) WOOD_NIGHT else WOOD_DAY
        }
    }
}

/** The ink of the wood cuts, on their colors by day and by night. */
val WOOD_INK = Color(0xFF231A14)

private val MINT = Color(0xFFBDEBD3)
private val BUTTER = Color(0xFFFFE08A)
private val ROSE = Color(0xFFFFC6D4)
private val GRAPE = Color(0xFF2E1F47)

private val SOFT_DAY = Accents(
    look = AppLook.SOFT,
    dark = false,
    paper = Color(0xFFF3ECFB),
    ink = GRAPE,
    muted = Color(0xFF665680),
    panel = Color.White,
    edge = Color(0xFFE4D8F5),
    line = Color(0xFFE4D8F5),
    main = Color(0xFF7A4FD0),
    onMain = Color.White,
    track = Color(0xFFE4D8F5),
    block = Color(0xFFD3BFF7),
    onBlock = GRAPE,
    onBlockMuted = Color(0xFF4F3D70),
    field = Color(0xFFEFE6FD),
    spark = Color(0xFFC43A1B),
    faint = Color(0xFFEFE6FD),
    reading = MINT,
    finished = BUTTER,
    all = ROSE,
    onCount = GRAPE,
    goOn = Color(0xFF7A4FD0),
    onGoOn = Color.White,
    goOnSpark = BUTTER,
    readingLabel = LabelColors(BUTTER, GRAPE),
    finishedLabel = LabelColors(MINT, GRAPE),
    unreadLabel = LabelColors(Color(0xFFE4D8F5), GRAPE),
)

private val SOFT_NIGHT = Accents(
    look = AppLook.SOFT,
    dark = true,
    paper = Color(0xFF1B142B),
    ink = Color(0xFFF3ECFB),
    muted = Color(0xFFB5A6CF),
    panel = Color(0xFF281E3E),
    edge = Color(0xFF3B2E56),
    line = Color(0xFF3B2E56),
    main = Color(0xFFBFA0FF),
    onMain = Color(0xFF281E3E),
    track = Color(0xFF3B2E56),
    block = Color(0xFF43306B),
    onBlock = Color(0xFFF3ECFB),
    onBlockMuted = Color(0xFFCDBFE6),
    field = Color(0xFF58438A),
    spark = Color(0xFFFF9D80),
    faint = Color(0xFF58438A),
    reading = MINT,
    finished = BUTTER,
    all = ROSE,
    onCount = GRAPE,
    goOn = Color(0xFF7A4FD0),
    onGoOn = Color.White,
    goOnSpark = BUTTER,
    readingLabel = LabelColors(BUTTER, GRAPE),
    finishedLabel = LabelColors(MINT, GRAPE),
    unreadLabel = LabelColors(Color(0xFF3B2E56), Color(0xFFF3ECFB)),
)

private val AMBER = Color(0xFFFFB84D)
private val MIDNIGHT = Color(0xFF171C38)

private val LAMP_NIGHT = Accents(
    look = AppLook.LAMP,
    dark = true,
    paper = Color(0xFF11152B),
    ink = Color(0xFFECE9DF),
    muted = Color(0xFFA3A8C4),
    panel = Color(0xFF1A2040),
    edge = Color(0xFF2A3157),
    line = Color(0xFF2A3157),
    main = AMBER,
    onMain = MIDNIGHT,
    track = Color(0xFF2A3157),
    block = Color(0xFF11152B),
    onBlock = Color(0xFFECE9DF),
    onBlockMuted = Color(0xFFA9AECA),
    field = Color(0xFF1F2546),
    spark = AMBER,
    faint = Color(0xFF5B6394),
    reading = Color.Transparent,
    finished = Color.Transparent,
    all = Color.Transparent,
    onCount = Color(0xFFECE9DF),
    goOn = Color(0xFF262D58),
    onGoOn = Color(0xFFECE9DF),
    goOnSpark = AMBER,
    light = Color(0xFF1B2145) to Color(0xFF262D58),
    readingLabel = LabelColors(AMBER, MIDNIGHT),
    finishedLabel = LabelColors(Color(0xFFECE9DF), MIDNIGHT),
    unreadLabel = LabelColors(Color(0xFF2A3157), Color(0xFFECE9DF)),
)

private val LAMP_DAY = Accents(
    look = AppLook.LAMP,
    dark = false,
    paper = Color(0xFFEDF0F8),
    ink = MIDNIGHT,
    muted = Color(0xFF565D80),
    panel = Color.White,
    edge = Color(0xFFD0D6E6),
    line = Color(0xFFC9D0E2),
    main = Color(0xFFA65A00),
    onMain = Color.White,
    track = Color(0xFFD0D6E6),
    block = MIDNIGHT,
    onBlock = Color(0xFFF1EEE4),
    onBlockMuted = Color(0xFFB4B9D4),
    field = Color(0xFF272E55),
    spark = AMBER,
    faint = Color(0xFF5B6394),
    reading = Color.Transparent,
    finished = Color.Transparent,
    all = Color.Transparent,
    onCount = MIDNIGHT,
    goOn = Color(0xFF262D58),
    onGoOn = Color(0xFFECE9DF),
    goOnSpark = AMBER,
    light = Color(0xFF222950) to Color(0xFF2E3667),
    readingLabel = LabelColors(AMBER, MIDNIGHT),
    finishedLabel = LabelColors(MIDNIGHT, Color(0xFFF1EEE4)),
    unreadLabel = LabelColors(Color(0xFFD0D6E6), MIDNIGHT),
)

private val LEAF = Color(0xFF8DB255)
private val YOLK = Color(0xFFFFC93C)
private val LAKE = Color(0xFF6FB0B8)

private val WOOD_DAY = Accents(
    look = AppLook.WOOD,
    dark = false,
    paper = Color(0xFFF5E6C8),
    ink = WOOD_INK,
    muted = Color(0xFF66523E),
    panel = Color(0xFFFFF4DC),
    edge = Color(0xFFE3D0A8),
    line = WOOD_INK,
    main = Color(0xFF1F5E6B),
    onMain = Color(0xFFFFF4DC),
    track = Color(0xFFFFF4DC),
    block = Color(0xFFB92F1B),
    onBlock = Color(0xFFFFF4DC),
    onBlockMuted = Color(0xFFFFE0C4),
    field = Color(0xFF98220F),
    spark = YOLK,
    faint = Color(0xFFF5E6C8),
    reading = LEAF,
    finished = YOLK,
    all = LAKE,
    onCount = WOOD_INK,
    goOn = Color(0xFFFFF4DC),
    onGoOn = WOOD_INK,
    goOnSpark = WOOD_INK,
    readingLabel = LabelColors(YOLK, WOOD_INK),
    finishedLabel = LabelColors(LEAF, WOOD_INK),
    unreadLabel = LabelColors(Color(0xFFFFF4DC), WOOD_INK),
)

private val WOOD_NIGHT = Accents(
    look = AppLook.WOOD,
    dark = true,
    paper = Color(0xFF1C1512),
    ink = Color(0xFFF5E6C8),
    muted = Color(0xFFC0AB8C),
    panel = Color(0xFF2A201A),
    edge = Color(0xFF46382C),
    line = Color(0xFFF5E6C8),
    main = LAKE,
    onMain = Color(0xFF1C1512),
    track = Color(0xFF33281F),
    block = Color(0xFF8E2212),
    onBlock = Color(0xFFFFF4DC),
    onBlockMuted = Color(0xFFF5CDB0),
    field = Color(0xFF6E1608),
    spark = YOLK,
    faint = Color(0xFFF5E6C8),
    reading = LEAF,
    finished = YOLK,
    all = LAKE,
    onCount = WOOD_INK,
    goOn = Color(0xFF2A201A),
    onGoOn = Color(0xFFF5E6C8),
    goOnSpark = Color(0xFFF5E6C8),
    readingLabel = LabelColors(YOLK, WOOD_INK),
    finishedLabel = LabelColors(LEAF, WOOD_INK),
    unreadLabel = LabelColors(Color(0xFFFFF4DC), WOOD_INK),
)

internal val LocalAccents = staticCompositionLocalOf { WOOD_DAY }

val accents: Accents
    @Composable @ReadOnlyComposable
    get() = LocalAccents.current

/** While this is shown the clock and the battery can be read on the top of the screen, which may be dark by day too. */
@Composable
fun BlockStatusBar(enabled: Boolean = true) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val colors = accents
    DisposableEffect(window, view, colors, enabled) {
        val bars = WindowCompat.getInsetsController(window, view)
        if (enabled) bars.isAppearanceLightStatusBars = !colors.isTopDark
        onDispose { bars.isAppearanceLightStatusBars = !colors.dark }
    }
}
