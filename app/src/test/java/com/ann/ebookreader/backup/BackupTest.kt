package com.ann.ebookreader.backup

import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.library.BookCollection
import com.ann.ebookreader.library.BookName
import com.ann.ebookreader.library.CollectionData
import com.ann.ebookreader.library.GoneFolder
import com.ann.ebookreader.progress.BookList
import com.ann.ebookreader.progress.ReadingLog
import com.ann.ebookreader.progress.ReadingPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {

    private val backup = Backup(
        bookmarks = listOf(Bookmark("id1", "{\"c\":1,\"e\":3,\"f\":0.5}", 4, "Mưa", 99)),
        places = mapOf(
            "id1" to ReadingPlace("{\"c\":1}", 0, 0f, 0.25f, 1_800_000_000_000, "Chương 2"),
            "id2" to ReadingPlace(null, 12, 0.4f, null, 5),
        ),
        log = ReadingLog().read(20446, "id1", "Tên sách", 600).copy(finished = mapOf("id1" to 20446L)).takeOff(BookList.READING, "id1", 9),
        names = mapOf("id1" to BookName("Tên\tmới", "Tác giả"), "id2" to BookName("Không rõ ai viết", null)),
        highlights = listOf(Highlight("id1", 1, 20, 7, HighlightColor.BLUE, "Mưa rơi", 4, "Chương 2", 100)),
        settings = mapOf("fontSize" to "22"),
        collections = CollectionData(
            listOf(BookCollection("Tự xếp", false, listOf("id1")), BookCollection("Bộ", true, listOf("a", "b"), "/storage/emulated/0/Bộ", true, listOf("b"))),
            loose = setOf("id2"),
            gone = setOf(GoneFolder("/storage/emulated/0/Cũ", true)),
        ),
        folders = listOf("/storage/emulated/0/Sách", "/storage/emulated/0/Truyện"),
        bookSettings = mapOf("id1" to "fontSize=30;font=A=B"),
    )

    @Test
    fun bringsEverythingBack() {
        assertEquals(backup, Backup.decode(backup.encode()))
        assertEquals(backup, Backup.decode("\uFEFF" + backup.encode().replace("\n", "\r\n")))
    }

    @Test
    fun backupsFromBeforeBooksHadNamesStillWork() {
        val old = backup.encode().lines().filterNot { it.startsWith("name\t") }.joinToString("\n")
        assertEquals(backup.copy(names = emptyMap()), Backup.decode(old))
    }

    @Test
    fun backupsFromBeforeCollectionsWereKeptStillWork() {
        val new = listOf("collection\t", "folder\t", "book settings\t")
        val old = backup.encode().lines().filterNot { line -> new.any(line::startsWith) }.joinToString("\n")
        assertEquals(backup.copy(collections = CollectionData(), folders = emptyList(), bookSettings = emptyMap()), Backup.decode(old))
    }

    @Test
    fun otherFilesAreRefused() {
        assertNull(Backup.decode(""))
        assertNull(Backup.decode("không phải bản sao lưu"))
    }

    @Test
    fun damagedUnknownAndOldRowsAreSkipped() {
        val text = backup.encode() + "word\nword\tquiet\tyên\tSách\ten\ncard\tquiet\t2\t20446\nplace\tx\nlog\ttime\tx\nlog\ttime\nnew thing\t1\nbookmark\ta\tb\nname\tid3\nname\tid3\t\tA\nhighlight\tid1\t1\ncollection\ttext\nfolder\tkhông phải đường dẫn\nbook settings\tid9\n"
        assertEquals(backup, Backup.decode(text))
    }
}
