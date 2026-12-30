package com.ann.ebookreader.storage

import java.io.File
import java.io.IOException

/** Rows of text, one line each with tabs between the fields. */
object TextTable {

    fun encode(rows: List<List<String>>): String = buildString {
        for (row in rows) {
            row.forEachIndexed { i, field ->
                if (i > 0) append('\t')
                append(field.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", ""))
            }
            append('\n')
        }
    }

    fun decode(text: String): List<List<String>> = text.lineSequence().filter(String::isNotEmpty).map { line ->
        line.split('\t').map { field ->
            if ('\\' !in field) field else escaped.replace(field) { if (it.value == "\\t") "\t" else if (it.value == "\\n") "\n" else "\\" }
        }
    }.toList()

    private val escaped = Regex("""\\[tn\\]""")
}

/** A value kept in a file as a table. Blocking: call from a background thread. */
class TableFile<T>(
    private val file: File,
    private val encode: (T) -> List<List<String>>,
    private val decode: (List<List<String>>) -> T,
) {
    @Throws(IOException::class)
    fun read(): T = decode(if (file.exists()) TextTable.decode(file.readText()) else emptyList())

    /** The old file stays untouched until the new one is complete. */
    @Throws(IOException::class)
    fun write(value: T) {
        val temp = File(file.path + ".tmp")
        temp.writeText(TextTable.encode(encode(value)))
        if (!temp.renameTo(file)) throw IOException("rename")
    }
}
