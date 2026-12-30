package com.ann.ebookreader.ui.reader

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.ann.ebookreader.pages.Sheets

/** A place among pages of fixed shape: [index] counts from 0, [offset] is the part of that page above the screen. */
data class PagePlace(val index: Int, val offset: Float = 0f)

/** Where the reader is, whichever way the pages are shown. */
sealed interface PagePosition {
    /** The page being read, from 1. */
    val page: Int

    /** That page and the one beside it, from 1. */
    val pages: IntRange get() = page..page
    val place: PagePlace
    val atEnd: Boolean

    /** False until the pages were laid out for the first time; nothing else here can be trusted before. */
    val ready: Boolean

    /** Under a finger, or on the way by itself. */
    val moving: Boolean
    suspend fun go(place: PagePlace)

    /** To the next page or the one before, in [millis]; pages below each other move by a screen. */
    suspend fun turn(forward: Boolean, millis: Int)

    /** Always by whole pages. */
    suspend fun step(forward: Boolean, millis: Int) = turn(forward, millis)
}

/** Pages below each other, as wide as the screen. */
class ScrolledPages(val list: LazyListState, private val ratiosNow: () -> List<Float>) : PagePosition {

    private val ratios get() = ratiosNow()

    override val page: Int
        get() {
            val info = list.layoutInfo
            if (info.totalItemsCount == 0) return list.firstVisibleItemIndex + 1
            if (atEnd) return ratios.size
            // The page under a line one third down the screen.
            val line = info.viewportStartOffset + (info.viewportEndOffset - info.viewportStartOffset) / 3
            return (info.visibleItemsInfo.lastOrNull { it.offset <= line }?.index ?: list.firstVisibleItemIndex) + 1
        }

    override val place: PagePlace
        get() {
            val index = list.firstVisibleItemIndex
            // Below the last page the next volume is offered.
            if (index >= ratios.size) return PagePlace(ratios.size - 1, 1f)
            val height = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size ?: 0
            return PagePlace(index, if (height > 0) (list.firstVisibleItemScrollOffset.toFloat() / height).coerceIn(0f, 1f) else 0f)
        }

    override val atEnd get() = !list.canScrollForward || (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= ratios.size
    override val ready get() = list.layoutInfo.totalItemsCount > 0
    override val moving get() = list.isScrollInProgress

    override suspend fun go(place: PagePlace) =
        list.scrollToItem(place.index, (place.offset * list.layoutInfo.viewportSize.width * (ratios.getOrNull(place.index) ?: 0f)).toInt())

    override suspend fun turn(forward: Boolean, millis: Int) {
        // A strip stays in sight, so that the eye finds where it was.
        list.animateScrollBy((if (forward) 0.88f else -0.88f) * list.layoutInfo.viewportSize.height)
    }

    override suspend fun step(forward: Boolean, millis: Int) {
        val top = place
        // At the end of the book the last page is the one being read, though others may be above it on the screen.
        val target = if (forward) page else minOf(page - 2, if (top.offset > 0) top.index else top.index - 1)
        go(PagePlace(target.coerceIn(0, (ratios.size - 1).coerceAtLeast(0))))
    }
}

/** One of the [sheets] at a time, beginning with the one of page [start]. After the last one the pager may have one more, which offers the next volume. */
class TurnedPages(val pager: PagerState, val sheets: Sheets, start: Int) : PagePosition {

    /** Asked for by its number. It stays the page being read while its sheet is shown, also when that begins with another one. */
    private var asked by mutableIntStateOf(start)

    private val shown: IntRange
        get() = if (sheets.size == 0) 0..0 else sheets[pager.currentPage.coerceIn(0, sheets.size - 1)]

    override val page get() = place.index + 1
    override val pages get() = shown.first + 1..shown.last + 1
    override val place get() = shown.let { PagePlace(if (asked in it) asked else it.first) }
    override val atEnd get() = pager.currentPage >= sheets.size - 1
    override val ready get() = true
    override val moving get() = pager.isScrollInProgress

    override suspend fun go(place: PagePlace) {
        asked = place.index
        pager.scrollToPage(sheets.of(place.index))
    }

    override suspend fun turn(forward: Boolean, millis: Int) {
        val moving = pager.isScrollInProgress
        val target = (if (moving) pager.targetPage else pager.currentPage) + if (forward) 1 else -1
        if (target !in 0 until pager.pageCount) return
        if (millis == 0) {
            pager.scrollToPage(target)
            return
        }
        // Who taps on while a page is turning does not want to wait for it, but a page that jumps looks like a flash.
        if (moving) {
            pager.animateScrollToPage(target, animationSpec = tween(minOf(millis, RUSH), easing = LinearOutSlowInEasing))
            return
        }
        // The first step makes the pager prepare one more page, which can cost a frame: before the paper moves, nobody sees that.
        pager.scrollBy(if (forward) 1f else -1f)
        withFrameNanos { }
        withFrameNanos { }
        pager.animateScrollToPage(target, animationSpec = tween(millis, easing = FLIP_EASING))
    }
}

private const val RUSH = 200
