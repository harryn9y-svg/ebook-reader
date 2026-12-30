package com.ann.ebookreader.book

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Read-only access to the files inside a book, by '/'-separated path. */
interface BookFiles : Closeable {
    val names: List<String>
    fun exists(path: String): Boolean
    fun size(path: String): Long
    fun open(path: String): InputStream?
}

/** Reads entries straight from the archive, nothing is extracted to storage. */
class ZipBookFiles(file: File) : BookFiles {

    private val zip = try {
        val input = Phone.open(file)
        try {
            ZipIndex(input)
        } catch (e: Throwable) {
            input.close()
            throw e
        }
    } catch (e: IOException) {
        throw BookException(BookError.CORRUPT, e)
    }

    override val names: List<String> get() = zip.entries.keys.filterNot { it.endsWith('/') }

    override fun exists(path: String) = path in zip.entries
    override fun size(path: String) = zip.entries[path]?.size ?: 0
    override fun open(path: String): InputStream? = zip.entries[path]?.let(zip::open)
    override fun close() = zip.close()
}

class DirBookFiles(private val dir: File) : BookFiles {

    private val root = dir.canonicalPath + File.separator

    override val names: List<String> get() = dir.list()?.sorted().orEmpty()
    override fun exists(path: String) = resolve(path) != null
    override fun size(path: String) = resolve(path)?.length() ?: 0
    override fun open(path: String): InputStream? = resolve(path)?.inputStream()
    override fun close() = Unit

    private fun resolve(path: String): File? =
        File(dir, path).takeIf { it.canonicalPath.startsWith(root) && it.isFile }
}
