package com.ann.ebookreader.book

import android.util.Log
import com.ann.ebookreader.storage.TableFile
import java.io.File
import java.io.IOException

/**
 * The books the reader removed by hand, kept in one [file], so that no scan brings them back. They are known by what is
 * in their files, not by where those lie: a file that was moved or renamed is still the same book.
 */
internal class RemovedBooks(file: File) {

    /** The print of the archive around each book, empty for one that does not lie in an archive. */
    private val table = TableFile<Map<String, String>>(
        file,
        encode = { books -> books.map { (id, archive) -> listOf(id, archive) } },
        decode = { rows -> rows.filter { it.size == 2 }.associate { (id, archive) -> id to archive } },
    )

    /** In memory, as a scan asks for every file. */
    var books: Map<String, String> = emptyMap()
        @Synchronized get() {
            if (!isRead) {
                isRead = true
                field = try {
                    table.read()
                } catch (e: IOException) {
                    Log.w("RemovedBooks", e)
                    emptyMap()
                }
            }
            return field
        }
        @Synchronized set(new) {
            if (new == books) return
            field = new
            try {
                table.write(new)
            } catch (e: IOException) {
                Log.w("RemovedBooks", e)
            }
        }
    private var isRead = false

    operator fun contains(id: String) = id in books
}
