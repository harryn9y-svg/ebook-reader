package com.ann.ebookreader.ui.home

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.system.Os
import androidx.core.content.edit
import androidx.core.net.toUri
import com.ann.ebookreader.book.ChosenFolders
import com.ann.ebookreader.book.DocumentFile
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.PhoneItem
import java.io.File
import java.io.FileInputStream

/** How much of the phone the app may see. */
enum class AccessMode { FOLDERS, ALL }

/**
 * Keeps to what the reader allowed. With [AccessMode.FOLDERS] the app asks Android for nothing but the folders
 * and files that were chosen in Android's own picker, and reads nothing else even if it could.
 */
class PhoneAccess(private val context: Context) : ChosenFolders {

    private class Granted(val folders: List<Pair<File, Uri>>, val files: Map<File, Uri>)

    private val resolver get() = context.contentResolver
    private val prefs by lazy { context.getSharedPreferences("access", Context.MODE_PRIVATE) }

    /** The name Android has for each file that was picked by itself. */
    private val picked by lazy { context.getSharedPreferences("picked_files", Context.MODE_PRIVATE) }
    private val storage by lazy { Environment.getExternalStorageDirectory() }

    @Volatile
    private var granted: Granted? = null

    /** Null until the reader has chosen. Whoever allowed everything to an earlier version chose that. */
    var mode: AccessMode?
        get() = prefs.getString(MODE, null).let { name -> AccessMode.entries.firstOrNull { it.name == name } }
            ?: AccessMode.ALL.takeIf { PhoneFiles.isAllowed(context) }
        set(value) = prefs.edit { putString(MODE, value?.name) }

    override fun isNeeded(file: File) =
        file.path.startsWith(SHARED) && (mode != AccessMode.ALL || !PhoneFiles.isAllowed(context))

    override fun covers(file: File) = documentOf(file) != null

    override fun find(file: File): PhoneItem? = documentOf(file)?.let { uri ->
        query(uri) { if (it.moveToFirst()) it.item(file) else null }
    }

    override fun list(folder: File): List<PhoneItem>? {
        val (root, tree) = folderAround(folder) ?: return null
        val id = DocumentFile.inside(DocumentsContract.getTreeDocumentId(tree), folder.relativeTo(root).path)
        return query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)) { row ->
            buildList {
                while (row.moveToNext()) {
                    val name = row.getString(0).removePrefix(id).removePrefix("/")
                    if (name.isNotEmpty() && '/' !in name) add(row.item(File(folder, name)))
                }
            }
        }
    }

    override fun open(file: File): FileInputStream? = documentOf(file)
        ?.let { resolver.openFileDescriptor(it, "r") }
        ?.let(ParcelFileDescriptor::AutoCloseInputStream)

    /** Keeps the access to a folder chosen in Android's picker. Null when it is not one of the phone's own. */
    fun take(tree: Uri): File? {
        val folder = DocumentFile.folder(tree.authority, DocumentsContract.getTreeDocumentId(tree), storage) ?: return null
        if (!keep(tree)) return null
        return folder
    }

    /** The place on the phone of a file handed to the app, when it may be read there from now on. */
    fun fileOf(uri: Uri): File? =
        // The same storage has several names, such as /sdcard, but books are known by just one.
        sequenceOf(::named, ::listed, ::opened)
            .mapNotNull { find -> runCatching { find(uri)?.canonicalFile }.getOrNull() }
            .firstOrNull { file ->
                if (!file.path.startsWith(SHARED)) return@firstOrNull false
                if (Phone.isClosed(file) && keep(uri)) {
                    picked.edit { putString(file.path, uri.toString()) }
                    granted = null
                }
                Phone.find(file)?.isFolder == false
            }

    /** Gives back what is not used any more. */
    fun keepOnly(folders: List<File>, files: Set<File>) {
        val now = granted()
        val unused = now.folders.filter { it.first !in folders } + now.files.toList().filter { it.first !in files }
        for ((file, uri) in unused) {
            runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            picked.edit { remove(file.path) }
        }
        granted = null
    }

    /** Access may have been taken back in Android's settings. */
    fun refresh() {
        granted = null
    }

    /** Where Android's picker begins. */
    fun startOf(folder: File?): Uri? =
        DocumentFile.idOf(folder ?: File(storage, Environment.DIRECTORY_DOWNLOADS), storage)
            ?.let { DocumentsContract.buildDocumentUri(DocumentFile.STORAGE, it) }

    private fun keep(uri: Uri): Boolean =
        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess.also { granted = null }

    private fun granted(): Granted = granted ?: run {
        val uris = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()
        Granted(
            folders = uris.filter(DocumentsContract::isTreeUri).mapNotNull { uri ->
                DocumentFile.folder(uri.authority, DocumentsContract.getTreeDocumentId(uri), storage)?.let { it to uri }
            },
            files = picked.all.mapNotNull { (path, uri) -> (uri as? String)?.toUri()?.takeIf(uris::contains)?.let { File(path) to it } }.toMap(),
        )
    }.also { granted = it }

    private fun folderAround(file: File) = granted().folders.firstOrNull { file.startsWith(it.first) }

    private fun documentOf(file: File): Uri? {
        val (root, tree) = folderAround(file) ?: return granted().files[file]
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentFile.inside(DocumentsContract.getTreeDocumentId(tree), file.relativeTo(root).path))
    }

    /** Null when Android says that there is no such thing. */
    private fun <T> query(uri: Uri, read: (Cursor) -> T?): T? =
        runCatching { resolver.query(uri, COLUMNS, null, null, null)?.use(read) }.getOrNull()

    private fun Cursor.item(file: File) =
        PhoneItem(file, isFolder = getString(1) == Document.MIME_TYPE_DIR, size = getLong(2), modified = getLong(3))

    private fun named(uri: Uri): File? = when {
        uri.scheme == "file" -> uri.path?.let(::File)
        DocumentsContract.isDocumentUri(context, uri) -> DocumentFile.path(uri.authority, DocumentsContract.getDocumentId(uri), storage)
        else -> null
    }

    private fun listed(uri: Uri): File? {
        if (!DocumentsContract.isDocumentUri(context, uri)) return null
        val id = DocumentFile.mediaId(uri.authority, DocumentsContract.getDocumentId(uri)) ?: return null
        return resolver.query(MediaStore.Files.getContentUri("external", id), arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0)?.let(::File) else null }
    }

    private fun opened(uri: Uri): File? = resolver.openFileDescriptor(uri, "r")?.use { File(Os.readlink("/proc/self/fd/${it.fd}")) }

    private companion object {
        const val MODE = "mode"
        const val SHARED = "/storage/"
        val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
    }
}
