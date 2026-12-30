package com.ann.ebookreader.book

import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** A file or folder on the phone, as it was when it was looked at. */
class PhoneItem(val file: File, val isFolder: Boolean, val size: Long, val modified: Long)

/** The folders, and single files, that the reader opened for the app. Android lets it into them only in its own way. */
interface ChosenFolders {

    /** False for the app's own files, and while the app may read everything, which is quicker. */
    fun isNeeded(file: File): Boolean

    /** True when [file] was chosen or lies in a chosen folder. It may still be gone. */
    fun covers(file: File): Boolean

    /** Null when it is not there or was not chosen. */
    fun find(file: File): PhoneItem?
    fun list(folder: File): List<PhoneItem>?
    fun open(file: File): FileInputStream?
}

/**
 * The way to every book that lies on the phone. A book is known by its path, no matter how it is reached,
 * so it stays the same one when the reader gives or takes access.
 */
object Phone {

    /** Set when the app starts. */
    @Volatile
    var chosen: ChosenFolders? = null

    /** Null when it is not there or may not be read. */
    fun find(file: File): PhoneItem? {
        val chosen = needed(file) ?: return if (file.canRead()) item(file) else null
        return chosen.find(file)
    }

    /** Null when the folder is not there or may not be read. */
    fun list(folder: File): List<PhoneItem>? {
        val chosen = needed(folder) ?: return folder.listFiles()?.map(::item)
        return chosen.list(folder)
    }

    fun open(file: File): FileInputStream {
        val chosen = needed(file) ?: return FileInputStream(file)
        return chosen.open(file) ?: throw FileNotFoundException(file.path)
    }

    /** The reader has to open the way there first. */
    fun isClosed(file: File): Boolean = needed(file)?.covers(file) == false

    private fun needed(file: File) = chosen?.takeIf { it.isNeeded(file) }

    private fun item(file: File) = PhoneItem(file, file.isDirectory, file.length(), file.lastModified())
}

/** Some bytes from the middle of a file. Throws when it ends before. */
internal fun FileChannel.bytes(at: Long, count: Int): ByteArray {
    val bytes = ByteBuffer.allocate(count)
    while (bytes.hasRemaining()) if (read(bytes, at + bytes.position()) < 0) throw EOFException()
    return bytes.array()
}
