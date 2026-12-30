package com.ann.ebookreader.settings

import com.ann.ebookreader.fonts.FontFamilies
import com.ann.ebookreader.fonts.FontFamily

/** Colours of the page of a book, whatever the [AppLook] around it. New ones go to the end: the first versions saved the number. */
enum class PageColors(
    val background: String,
    val text: String,
    val muted: String,
    val link: String,
    val dark: Boolean,
) {
    /** Cream. */
    LIGHT("#faf6ec", "#1b1b1b", "#666055", "#0b57d0", false),
    SEPIA("#efdfc0", "#43341f", "#6b5736", "#8a4b08", false),
    DARK("#121212", "#d6d6d6", "#9a9a9a", "#8ab4f8", true),
    WHITE("#ffffff", "#1b1b1b", "#6b6b6b", "#0b57d0", false),
    GREEN("#dde8d6", "#1e2a1f", "#4f6150", "#0b4fb8", false),
    BLUE("#11152b", "#d9d8d2", "#a3a8c4", "#8ab4f8", true);

    companion object {
        /** From the lightest to the darkest. */
        val SHOWN = listOf(WHITE, LIGHT, SEPIA, GREEN, BLUE, DARK)
    }
}

/** The fonts that are always there. [family] is a CSS font family; the bundled ones are declared in reader.html. */
enum class ReaderFont(val family: String?, val bundled: Boolean) {
    BOOK(null, false),
    LITERATA("Literata", true),
    LORA("Lora", true),
    INTER("Inter", true),
    NUNITO("Nunito", true),
    SYSTEM("sans-serif", false),
}

/** How the page gets a font chosen in the settings. */
class PageFont(
    /** CSS font family, null to leave every text the font the book gives it. */
    val family: String?,
    /** The page must load it before it is used. */
    val loaded: Boolean,
    /** False when the font has no weights between regular and bold, so strokes are thickened instead. */
    val hasWeights: Boolean,
    /** CSS that says where its files are. */
    val faces: String = "",
) {
    companion object {
        val BOOK = of(ReaderFont.BOOK)

        fun of(font: ReaderFont) = PageFont(font.family, font.bundled, hasWeights = font != ReaderFont.BOOK)

        fun of(family: FontFamily) = PageFont(family.css, loaded = true, family.hasWeights, family.faces())
    }
}

/** BOOK leaves every paragraph as the book has it. */
enum class TextAlign(val css: String?) {
    BOOK(null),
    LEFT("left"),
    CENTER("center"),
    RIGHT("right"),
    JUSTIFY("justify"),
}

/** One adjustable number of the settings. */
class Scale(val range: IntRange, val step: Int) {
    val values: IntProgression get() = range step step

    fun clamp(value: Int) = value.coerceIn(range)

    /** The nearest step to a place between 0 and 1 along the scale. */
    fun at(along: Float): Int {
        val steps = (range.last - range.first) / step
        return range.first + Math.round(along.coerceIn(0f, 1f) * steps) * step
    }

    fun along(value: Int): Float = (clamp(value) - range.first) / (range.last - range.first).toFloat()
}

/** Everything the reader can adjust. Whole numbers only, so steps never drift. */
data class ReaderSettings(
    /** Name of a [ReaderFont] or id of a [FontFamily]. */
    val font: String = ReaderFont.BOOK.name,
    /** CSS pixels. */
    val fontSize: Int = 19,
    /** CSS font weight of normal text. */
    val weight: Int = 400,
    /** Percent of the font size, like [wordGap]. */
    val letterGap: Int = 0,
    val wordGap: Int = 0,
    val align: TextAlign = TextAlign.BOOK,
    /** Percent of the font size. */
    val lineHeight: Int = 160,
    /** Percent of the font size, or below zero to leave it to the book. */
    val paragraphGap: Int = PARAGRAPH_GAP.range.first,
    /** Of the first line of each paragraph, in tenths of the font size. */
    val indent: Int = 15,
    /** CSS pixels around the text. */
    val marginSides: Int = 24,
    val marginTop: Int = 32,
    val marginBottom: Int = 32,
    val colors: PageColors = PageColors.LIGHT,
    /** The paper that comes back when the dark one is switched off. The same as [colors] while that is not dark. */
    val day: PageColors = colors.takeUnless { it.dark } ?: PageColors.LIGHT,
    /** Gap between the pages of comics and PDFs, in dp. */
    val pageGap: Int = 4,
    /** Percent of the voice's own speed. */
    val rate: Int = 100,
    /** Turning pages instead of scrolling. */
    val pagedText: Boolean = false,
    val pagedComic: Boolean = false,
    val flipText: PageFlip = PageFlip.NORMAL,
    val flipComic: PageFlip = PageFlip.NORMAL,
    /** For comics whose pages are turned. */
    val ratio: PageRatio = PageRatio.ORIGINAL,
    /** Leaves out the white margins of comics and PDFs. */
    val crop: Boolean = false,
    /** Pages of comics follow each other from right to left, as in manga. Matters when they are turned. */
    val rightToLeft: Boolean = false,
    val taps: TapGrid = TapGrid.DEFAULT,
    /** What a finger does that stays in one place. */
    val holds: TapGrid = TapGrid.HOLD_DEFAULT,
    /** Turned pages also follow a swipe. */
    val swipe: Boolean = true,
    /** Reading without the status bar and the navigation bar of the phone. The same for all books. */
    val fullScreen: Boolean = false,
    /** The volume keys turn the pages. */
    val volumeKeys: Boolean = false,
    /** How fast books go on by themselves, see [AutoPace]. The same for all books of a kind. */
    val autoSpeedText: Int = 4,
    val autoSpeedComic: Int = 4,
    val autoSecondsText: Int = 15,
    val autoSecondsComic: Int = 15,
    /** Light without much blue for reading at night, as strong as [warmth] in percent. The same for all books. */
    val warm: Boolean = false,
    val warmth: Int = 30,
    /** The dark paper that is switched on, as [day] is for the light one. */
    val night: PageColors = colors.takeIf { it.dark } ?: PageColors.DARK,
    /** How the app looks around the books. Never differs from book to book. */
    val look: AppLook = AppLook.WOOD,
    /** Null until the reader chooses: then it is as the [look] starts. */
    val appDark: Boolean? = null,
) {
    val isAppDark: Boolean get() = appDark ?: look.startsDark


    /** For a text book, or else for a comic or PDF, in the way its pages are shown. */
    fun autoPace(text: Boolean): AutoPace = when {
        text -> if (pagedText) AutoPace(autoSecondsText, true) else AutoPace(autoSpeedText, false)
        else -> if (pagedComic) AutoPace(autoSecondsComic, true) else AutoPace(autoSpeedComic, false)
    }

    fun withAutoPace(text: Boolean, pace: AutoPace) = when {
        text -> if (pace.isSeconds) copy(autoSecondsText = pace.value) else copy(autoSpeedText = pace.value)
        else -> if (pace.isSeconds) copy(autoSecondsComic = pace.value) else copy(autoSpeedComic = pace.value)
    }

    fun withColors(new: PageColors) = copy(colors = new, day = if (new.dark) day else new, night = if (new.dark) new else night)

    /** From the light paper to the dark one, or back. */
    fun toggleNight() = withColors(if (colors.dark) day else night)

    /** Styles that win over the book's own; empty for whatever is left as the book has it. */
    fun css(font: PageFont): String = buildString {
        font.family?.let {
            append(".ebk-body, .ebk-body :not(pre, pre *, code, code *, kbd, samp) { font-family: $it, sans-serif !important; }\n")
        }
        if (!font.hasWeights && weight > NORMAL_WEIGHT) {
            append(".ebk-body { -webkit-text-stroke-width: ${(weight - NORMAL_WEIGHT) / 10_000f}em; }\n")
        }
        if (paragraphGap >= 0) {
            append(".ebk-body p { margin-top: 0 !important; margin-bottom: ${paragraphGap / 100f}em !important; }\n")
        }
        align.css?.let { append(".ebk-body.ebk-t, .ebk-body .ebk-t { text-align: $it !important; }\n") }
        append(indentCss())
        if (letterGap != 0) append(".ebk-body, .ebk-body * { letter-spacing: ${letterGap / 100f}em !important; }\n")
        if (wordGap != 0) append(".ebk-body, .ebk-body * { word-spacing: ${wordGap / 100f}em !important; }\n")
    }

    /** The classes come from reader.js, which knows what a paragraph is in each book. */
    private fun indentCss(): String {
        val width = "${indent / 10f}em"
        // Lines that the book centres keep their place, unless the reader chose where all lines go.
        val lines = if (align == TextAlign.BOOK) ".ebk-p:not(.ebk-mid)" else ".ebk-p"
        // Flush right, the straight edge is the right one: the first line stands back from there.
        return if (align == TextAlign.RIGHT) {
            "$lines { text-indent: 0 !important; }\n" +
                "$lines::before, $lines > .ebk-br::after, $lines > .ebk-in::after { content: '' !important; width: $width; float: right !important; height: 1em; }\n"
        } else {
            "$lines { text-indent: $width !important; }\n$lines > .ebk-br::after, $lines > .ebk-in::after { content: ''; padding-left: $width; }\n"
        }
    }

    /** Weight for CSS. A font without weights only gets heavier through [css]. */
    fun cssWeight(font: PageFont): Int = if (font.hasWeights) weight else NORMAL_WEIGHT

    fun toMap(): Map<String, String> = mapOf(
        "font" to font,
        "fontSize" to "$fontSize",
        "weight" to "$weight",
        "letterGap" to "$letterGap",
        "wordGap" to "$wordGap",
        "align" to align.name,
        "lineHeight" to "$lineHeight",
        "paragraphGap" to "$paragraphGap",
        "indent" to "$indent",
        "marginSides" to "$marginSides",
        "marginTop" to "$marginTop",
        "marginBottom" to "$marginBottom",
        "colors" to colors.name,
        "day" to day.name,
        "pageGap" to "$pageGap",
        "rate" to "$rate",
        "pagedText" to "$pagedText",
        "pagedComic" to "$pagedComic",
        "flipText" to flipText.name,
        "flipComic" to flipComic.name,
        "ratio" to ratio.name,
        "crop" to "$crop",
        "rightToLeft" to "$rightToLeft",
        "taps" to "$taps",
        "holds" to "$holds",
        "swipe" to "$swipe",
        "fullScreen" to "$fullScreen",
        "volumeKeys" to "$volumeKeys",
        "autoSpeedText" to "$autoSpeedText",
        "autoSpeedComic" to "$autoSpeedComic",
        "autoSecondsText" to "$autoSecondsText",
        "autoSecondsComic" to "$autoSecondsComic",
        "warm" to "$warm",
        "warmth" to "$warmth",
        "night" to night.name,
        "look" to look.name,
        "appDark" to appDark?.toString().orEmpty(),
    )

    /** These settings with the values of [map] laid over them; anything unreadable is left out. */
    fun with(map: Map<String, String>): ReaderSettings {
        fun number(key: String, scale: Scale, now: Int) = map[key]?.toIntOrNull()?.let(scale::clamp) ?: now
        fun oneOf(key: String, values: List<Int>, now: Int) = map[key]?.toIntOrNull()?.takeIf { it in values } ?: now
        fun flag(key: String, now: Boolean) = map[key]?.toBooleanStrictOrNull() ?: now
        val colors = PageColors.entries.find { it.name == map["colors"] } ?: colors
        return ReaderSettings(
            font = map["font"]?.takeIf { id -> FontFamilies.isId(id) || ReaderFont.entries.any { it.name == id } } ?: font,
            fontSize = number("fontSize", FONT_SIZE, fontSize),
            weight = number("weight", WEIGHT, weight),
            letterGap = number("letterGap", GAP, letterGap),
            wordGap = number("wordGap", GAP, wordGap),
            align = TextAlign.entries.find { it.name == map["align"] } ?: align,
            lineHeight = number("lineHeight", LINE_HEIGHT, lineHeight),
            paragraphGap = number("paragraphGap", PARAGRAPH_GAP, paragraphGap),
            // Below zero used to leave it to the book, which often has none.
            indent = map["indent"]?.toIntOrNull()?.takeIf { it >= 0 }?.let(INDENT::clamp) ?: indent,
            marginSides = number("marginSides", MARGIN, oldSides(map) ?: marginSides),
            marginTop = number("marginTop", MARGIN, marginTop),
            marginBottom = number("marginBottom", MARGIN, marginBottom),
            colors = colors,
            day = colors.takeUnless { it.dark } ?: PageColors.entries.find { it.name == map["day"] && !it.dark } ?: day,
            pageGap = number("pageGap", PAGE_GAP, pageGap),
            rate = map["rate"]?.let(::rateOf) ?: rate,
            pagedText = flag("pagedText", pagedText),
            pagedComic = flag("pagedComic", pagedComic),
            flipText = PageFlip.entries.find { it.name == map["flipText"] } ?: flipText,
            flipComic = PageFlip.entries.find { it.name == map["flipComic"] } ?: flipComic,
            ratio = PageRatio.entries.find { it.name == map["ratio"] } ?: ratio,
            crop = flag("crop", crop),
            rightToLeft = flag("rightToLeft", rightToLeft),
            taps = run {
                val parsedHolds = map["holds"]?.let { TapGrid.parse(it, needsMenu = false) } ?: holds
                val parsedTaps = map["taps"]?.let { TapGrid.parse(it, needsMenu = true, requireMenu = !parsedHolds.hasMenu) } ?: taps
                if (!parsedHolds.hasMenu && !parsedTaps.hasMenu) parsedTaps.with(TapGrid.CENTRE, TapAction.MENU, requireMenu = true) else parsedTaps
            },
            holds = map["holds"]?.let { TapGrid.parse(it, needsMenu = false) } ?: holds,
            swipe = flag("swipe", swipe),
            fullScreen = flag("fullScreen", fullScreen),
            volumeKeys = flag("volumeKeys", volumeKeys),
            autoSpeedText = oneOf("autoSpeedText", AutoPace.SPEEDS, autoSpeedText),
            autoSpeedComic = oneOf("autoSpeedComic", AutoPace.SPEEDS, autoSpeedComic),
            autoSecondsText = oneOf("autoSecondsText", AutoPace.SECONDS, autoSecondsText),
            autoSecondsComic = oneOf("autoSecondsComic", AutoPace.SECONDS, autoSecondsComic),
            warm = flag("warm", warm),
            warmth = number("warmth", WARMTH, warmth),
            night = colors.takeIf { it.dark } ?: PageColors.entries.find { it.name == map["night"] && it.dark } ?: night,
            look = AppLook.entries.find { it.name == map["look"] } ?: look,
            appDark = if ("appDark" in map) map["appDark"]?.toBooleanStrictOrNull() else appDark,
        )
    }

    /** The rate used to be a factor like 1.25; the nearest step takes its place. */
    private fun rateOf(value: String): Int? {
        val number = value.toFloatOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return null
        val percent = if (number <= MAX_FACTOR) number * 100 else number
        return RATE.clamp(Math.round(percent / RATE.step) * RATE.step)
    }

    /** Left and right used to be apart; what was chosen then becomes the step nearest to the middle of both. */
    private fun oldSides(map: Map<String, String>): Int? {
        val sides = listOf(map["marginLeft"], map["marginRight"]).map { it?.toIntOrNull()?.let(MARGIN::clamp) }
        if (sides.all { it == null }) return null
        return Math.round(sides.sumOf { it ?: marginSides } / 2f / MARGIN.step) * MARGIN.step
    }

    /** The values in which these settings differ from [general]. */
    fun differences(general: ReaderSettings): Map<String, String> {
        val other = general.toMap()
        return toMap().filter { (key, value) -> other[key] != value }
    }

    companion object {
        const val NORMAL_WEIGHT = 400

        /** The settings for all books as they were [saved]. Before there were looks, the whole app was as dark as the page. */
        fun of(saved: Map<String, String>): ReaderSettings {
            val settings = ReaderSettings().with(saved)
            return if ("look" !in saved && settings.colors.dark) settings.copy(appDark = true) else settings
        }

        val FONT_SIZE = Scale(12..40, 1)
        val WEIGHT = Scale(300..700, 50)

        /** Between letters, and between words. */
        val GAP = Scale(-3..5, 1)
        val LINE_HEIGHT = Scale(110..240, 10)
        val PARAGRAPH_GAP = Scale(-25..200, 25)
        val INDENT = Scale(0..40, 5)
        val MARGIN = Scale(0..80, 4)
        val PAGE_GAP = Scale(0..32, 4)
        val RATE = Scale(70..130, 5)
        val WARMTH = Scale(5..100, 5)
        private const val MAX_FACTOR = 4
    }
}
