package com.ann.ebookreader.pages

import java.io.File

/** Keeps the shape of every page beside the book: finding it out means looking at all of them. [version] changes with the book. */
class SavedRatios(private val file: File, private val version: String) {

    fun read(): List<Float>? = runCatching {
        val lines = file.readLines()
        if (lines.first() == version) lines.drop(1).map(String::toFloat) else null
    }.getOrNull()

    fun write(ratios: List<Float>) {
        runCatching {
            val temp = File(file.path + ".new")
            temp.writeText((listOf(version) + ratios).joinToString("\n"))
            temp.renameTo(file)
        }
    }
}
