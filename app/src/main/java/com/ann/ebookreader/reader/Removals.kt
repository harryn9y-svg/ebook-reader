package com.ann.ebookreader.reader

import androidx.annotation.StringRes
import com.ann.ebookreader.R
import com.ann.ebookreader.bookmarks.Bookmark
import com.ann.ebookreader.bookmarks.Bookmarks
import com.ann.ebookreader.highlights.Highlight
import com.ann.ebookreader.highlights.Highlights
import com.ann.ebookreader.storage.Saved
import com.ann.ebookreader.ui.common.UNDO_TIME
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Takes highlights and bookmarks of the open book away. The last one can be brought back for a moment. */
class Removals(
    private val bookmarks: Saved<List<Bookmark>>,
    private val highlights: Saved<List<Highlight>>,
    private val scope: CoroutineScope,
    private val time: Long = UNDO_TIME,
) {
    /** [text] says what was taken away. */
    class Removed(@param:StringRes val text: Int, val putBack: () -> Unit)

    private val _last = MutableStateFlow<Removed?>(null)

    /** Null when nothing can be brought back. */
    val last: StateFlow<Removed?> = _last.asStateFlow()

    private var ending: Job? = null

    fun removeBookmark(bookmark: Bookmark) = remove(bookmarks, R.string.bookmark_removed, { it == bookmark }, Bookmarks::putBack)

    fun removeHighlight(highlight: Highlight) = remove(highlights, R.string.highlight_removed, { it.key == highlight.key }, Highlights::putBack)

    private fun <T : Any> remove(from: Saved<List<T>>, text: Int, isIt: (T) -> Boolean, putBack: (List<T>, T, Int) -> List<T>) {
        // Known once the change is made, which is before the one that brings it back.
        var taken: T? = null
        var index = -1
        from.change { list ->
            index = list.indexOfFirst(isIt)
            taken = list.getOrNull(index)
            list.filterIndexed { i, _ -> i != index }
        }
        val removed = Removed(text) { from.change { list -> taken?.let { putBack(list, it, index) } ?: list } }
        ending?.cancel()
        _last.value = removed
        ending = scope.launch {
            delay(time)
            _last.value = null
        }
    }

    fun undo() {
        val removed = _last.value ?: return
        forget()
        removed.putBack()
    }

    /** Something new took its place. */
    fun forget() {
        ending?.cancel()
        _last.value = null
    }
}
