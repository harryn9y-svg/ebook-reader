package com.ann.ebookreader.fonts

import com.ann.ebookreader.book.NaturalOrder
import java.io.File
import kotlin.math.abs

data class FontFile(val file: File, val info: FontInfo)

/** All styles of one font. [id] is what the settings remember. */
data class FontFamily(val id: String, val name: String, val files: List<FontFile>) {

    val vietnamese: Boolean get() = files.all { it.info.vietnamese }

    /** The file that shows best what the font looks like. */
    val regular: FontFile
        get() = files.minWith(compareBy({ it.info.italic }, { abs(400.coerceIn(it.info.weights) - 400) }))

    /** Upright text has more weights than regular and bold. */
    val hasWeights: Boolean get() = files.any { !it.info.italic && it.info.weights.first < it.info.weights.last }

    /** A name for CSS of its own, so that no font inside a book is taken for it. */
    val css: String get() = "ebk-font-" + Integer.toHexString(id.hashCode())

    /** Tells the page where to load the files from; it asks BookServer for them by number. */
    fun faces(): String = files.withIndex().joinToString("\n") { (i, file) ->
        val weights = file.info.weights.let { if (it.first == it.last) "${it.first}" else "${it.first} ${it.last}" }
        "@font-face { font-family: $css; font-style: ${if (file.info.italic) "italic" else "normal"}; " +
            "font-weight: $weights; font-display: block; src: url(/font/$css/$i); }"
    }
}

object FontFamilies {

    const val PHONE = "phone:"
    const val ADDED = "added:"

    fun group(prefix: String, files: List<FontFile>): List<FontFamily> = files
        .groupBy { it.info.family }
        .map { (name, all) -> FontFamily(idOf(prefix, name), name, all.distinctBy { it.info.weights to it.info.italic }) }
        .sortedWith(compareBy(NaturalOrder) { it.name })

    /** Settings are kept as lists divided by these signs. */
    fun idOf(prefix: String, name: String) = prefix + name.replace(Regex("[;=\\s]+"), " ")

    fun isId(id: String) = id.startsWith(PHONE) || id.startsWith(ADDED)
}
