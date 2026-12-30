package com.ann.ebookreader.reader

import com.ann.ebookreader.R
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.HighlightColor
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.storage.Saved
import com.ann.ebookreader.storage.TableFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RemovalsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val bookmarks by lazy { Saved(emptyList(), TableFile(folder.root.resolve("b"), Bookmarks::rows, Bookmarks::of), scope) }
    private val highlights by lazy { Saved(emptyList(), TableFile(folder.root.resolve("h"), Highlights::rows, Highlights::of), scope) }
    private val marked = List(3) { Highlight("x", it, 10, 5, HighlightColor.entries[it], "Chữ $it", it + 1, null, 100L - it) }
    private val places = List(3) { Bookmark("x", "$it", it + 1, createdAt = 100L - it) }

    private fun removals(time: Long = 60_000): Removals {
        bookmarks.change { places }
        highlights.change { marked }
        return Removals(bookmarks, highlights, scope, time)
    }

    @After
    fun end() = scope.cancel()

    @Test
    fun bringsBackExactlyWhatWasRemoved() = runBlocking {
        val removals = removals()
        removals.removeHighlight(marked[1])
        assertEquals(listOf(marked[0], marked[2]), highlights.get())
        assertEquals(R.string.highlight_removed, removals.last.value?.text)
        removals.undo()
        assertEquals(marked, highlights.get())
        assertNull(removals.last.value)
        // A second tap on the button.
        removals.undo()
        assertEquals(marked, highlights.get())
    }

    @Test
    fun onlyTheLastOneComesBack() = runBlocking {
        val removals = removals()
        removals.removeHighlight(marked[0])
        removals.removeBookmark(places[0])
        assertEquals(R.string.bookmark_removed, removals.last.value?.text)
        removals.undo()
        assertEquals(places, bookmarks.get())
        assertEquals(marked.drop(1), highlights.get())
    }

    @Test
    fun theColorIsTheOneItHadLast() = runBlocking {
        val removals = removals()
        highlights.change { Highlights.recolor(it, marked[1].key, HighlightColor.PURPLE) }
        removals.removeHighlight(marked[1])
        removals.undo()
        assertEquals(HighlightColor.PURPLE, highlights.get()[1].color)
    }

    @Test
    fun theOfferEnds() = runBlocking {
        val removals = removals(time = 50)
        removals.removeBookmark(places[2])
        withTimeout(5_000) { removals.last.first { it == null } }
        removals.undo()
        assertEquals(places.dropLast(1), bookmarks.get())
    }
}
