package com.ann.ebookreader.book

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentFileTest {

    private val storage = File("/storage/emulated/0")

    private fun path(provider: String, id: String) = DocumentFile.path("com.android.$provider.documents", id, storage)?.path

    @Test
    fun knowsWhereFilesOfThePhoneLie() {
        assertEquals("/storage/emulated/0/Download/Sách: tập 1.epub", path("externalstorage", "primary:Download/Sách: tập 1.epub"))
        assertEquals("/storage/emulated/0/Documents/a.pdf", path("externalstorage", "home:a.pdf"))
        assertEquals("/storage/1A2B-3C4D/Truyện/a.cbz", path("externalstorage", "1A2B-3C4D:Truyện/a.cbz"))
        assertEquals("/storage/emulated/0/Download/a.epub", path("providers.downloads", "raw:/storage/emulated/0/Download/a.epub"))
    }

    @Test
    fun filesOfOtherAppsHaveNoPath() {
        assertNull(path("providers.downloads", "msf:42"))
        assertNull(path("providers.downloads", "42"))
        assertNull(DocumentFile.path("com.google.android.apps.docs.storage", "acc=1;doc=encoded=x:y", storage))
        assertNull(DocumentFile.path(null, "primary:a.epub", storage))
    }

    @Test
    fun knowsChosenFolders() {
        fun folder(id: String) = DocumentFile.folder(DocumentFile.STORAGE, id, storage)?.path
        assertEquals("/storage/emulated/0/Download/Sách", folder("primary:Download/Sách"))
        assertEquals("/storage/emulated/0/Documents", folder("home:"))
        assertEquals("/storage/1A2B-3C4D", folder("1A2B-3C4D:"))
        assertNull(DocumentFile.folder("com.android.providers.downloads.documents", "msd:12", storage))

        assertEquals("primary:Sách/a/b.epub", DocumentFile.inside("primary:Sách", "a/b.epub"))
        assertEquals("1A2B-3C4D:a/b.epub", DocumentFile.inside("1A2B-3C4D:", "a/b.epub"))
        assertEquals("primary:Sách", DocumentFile.inside("primary:Sách", ""))

        assertEquals("primary:Download/Sách", DocumentFile.idOf(File(storage, "Download/Sách"), storage))
        assertEquals("1A2B-3C4D:Truyện", DocumentFile.idOf(File("/storage/1A2B-3C4D/Truyện"), storage))
        assertNull(DocumentFile.idOf(File("/data/x"), storage))
    }

    @Test
    fun knowsTheNumberOfListedFiles() {
        assertEquals(42L, DocumentFile.mediaId("com.android.providers.downloads.documents", "msf:42"))
        assertEquals(7L, DocumentFile.mediaId("com.android.providers.media.documents", "document:7"))
        // A number of the download list itself, which means another file there.
        assertNull(DocumentFile.mediaId("com.android.providers.downloads.documents", "42"))
        assertNull(DocumentFile.mediaId("com.example", "msf:42"))
    }
}
