package com.ann.ebookreader.book

import java.io.File

/** Finds out which file on the phone Android's own file picker means, from what it calls a file. */
object DocumentFile {

    const val STORAGE = "com.android.externalstorage.documents"
    private const val DOWNLOADS = "com.android.providers.downloads.documents"
    private const val MEDIA = "com.android.providers.media.documents"

    /** [storage] is the phone's own storage. Null when the [id] does not hold a path. */
    fun path(authority: String?, id: String, storage: File): File? {
        val root = id.substringBefore(':', "")
        val rest = id.substringAfter(':')
        return when {
            root.isEmpty() || rest.isEmpty() -> null
            authority == DOWNLOADS -> if (root == "raw") File(rest) else null
            authority != STORAGE -> null
            root == "primary" -> File(storage, rest)
            root == "home" -> File(storage, "Documents/$rest")
            // A memory card.
            else -> File("/storage/$root", rest)
        }
    }

    /** Like [path], for a folder that was chosen as a whole. It may be a memory card itself. */
    fun folder(authority: String?, id: String, storage: File): File? = when {
        authority != STORAGE || !id.endsWith(':') -> path(authority, id, storage)
        id == "primary:" -> storage
        id == "home:" -> File(storage, "Documents")
        else -> File("/storage/${id.dropLast(1)}")
    }

    /** What Android calls something inside of the folder with the [id], given its path from there. */
    fun inside(id: String, path: String): String = when {
        path.isEmpty() -> id
        id.endsWith(':') -> id + path
        else -> "$id/$path"
    }

    /** What Android's own file picker calls a folder of the phone. Null when it lies elsewhere. */
    fun idOf(folder: File, storage: File): String? {
        if (folder.startsWith(storage)) return "primary:" + folder.relativeTo(storage).path
        val parts = folder.path.split('/').filter(String::isNotEmpty)
        return if (parts.size < 2 || parts[0] != "storage") null else parts[1] + ":" + parts.drop(2).joinToString("/")
    }

    /** The number of the file in the list that Android keeps of all files, see MediaStore. */
    fun mediaId(authority: String?, id: String): Long? = when (authority) {
        DOWNLOADS -> id.removePrefix("msf:").takeIf { it != id }?.toLongOrNull()
        MEDIA -> id.substringAfter(':').toLongOrNull()
        else -> null
    }
}
