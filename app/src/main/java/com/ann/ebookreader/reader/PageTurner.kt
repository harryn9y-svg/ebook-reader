package com.ann.ebookreader.reader

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import android.webkit.WebView
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ann.ebookreader.pages.Sheets
import com.ann.ebookreader.settings.FlipSpring
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Picture of the page that was just left, at its place in the window. [isOpenBook] when it shows two pages beside each other. */
class LeftPage(val image: ImageBitmap, val at: Offset, val forward: Boolean, val isOpenBook: Boolean) {
    /** What the leaf shows of the page below: the next left page on its back in an open book, or its own front when it comes back. */
    var other: CoveredPart? by mutableStateOf(null)
}

/** [at] counts from the place of the whole page. */
class CoveredPart(val image: ImageBitmap, val at: Offset)

/**
 * Turns the pages of a text book like paper. The WebView can only show one page, so it goes to the new
 * one at once, below a picture of the old one that is taken away as it rolls over. The paper waits a moment
 * for the new page, or text would flash up on an empty one. The picture lives no longer than that, and
 * without memory for it the page just changes.
 */
class PageTurner(private val reader: TextReader, private val scope: CoroutineScope, private val window: Window?, private val easing: Easing) {

    /** Drawn over the page while there is one. */
    var left: LeftPage? by mutableStateOf(null)
        private set

    /** How far the earlier one of the two pages is turned over. */
    var turned by mutableFloatStateOf(0f)
        private set

    /** How much blank paper hides the new page: 1 until the WebView shows it. */
    var blank by mutableFloatStateOf(1f)
        private set

    /** The leaf lies on the other side, and the picture on its back gives way to the page itself: 1 once it is gone. */
    var landed by mutableFloatStateOf(0f)
        private set

    private var view: WebView? = null
    private var running: Job? = null

    private var answers = 0
    private var answer: CompletableDeferred<Boolean>? = null

    // A finger: how far it pulled the page, and whether it let the page go on when it was lifted.
    private var pull = 0f
    private var held = false

    /** Turns asked for while paper was moving. */
    private val waiting = ArrayDeque<Boolean>()

    /** Somebody waits for the paper that is moving. */
    private val rushed = MutableStateFlow(false)

    /** A finger has taken the next page while the one before is still coming down. */
    private var overtaken = false
    private var following = false
    private var released = CompletableDeferred<Release>()

    /** A turn that was asked for and that the WebView does not know of yet. */
    private var owed: Boolean? = null

    /** The page is lying back down, so the WebView has to return as well. */
    private var returning = false

    /** The screen may still show a picture that was just dropped. */
    private var covered = false

    private val millis: Int get() = if (window != null && ValueAnimator.areAnimatorsEnabled()) reader.flipMillis else 0

    /** A finger may turn the page. Without the effect the page itself listens to swipes. */
    val followsFinger: Boolean get() = view != null && millis > 0 && reader.swipes

    fun attach(page: WebView?) {
        owed = null
        stop()
        view = page
    }

    fun turn(forward: Boolean) {
        val busy = running?.isActive == true
        // Who taps on while paper is moving does not want to wait for it, but a page that jumps looks like a flash.
        if (busy && millis > 0 && waiting.size < MOST_WAITING) {
            waiting += forward
            rushed.value = true
            return
        }
        if (busy || millis == 0) {
            stop()
            run("Reader.turn($forward)")
            return
        }
        running = scope.launch {
            turnOver(forward)
            turnWaiting()
        }
    }

    private suspend fun turnWaiting() {
        while (true) turnOver(waiting.removeFirstOrNull() ?: return)
    }

    private suspend fun turnOver(forward: Boolean) = coroutineScope {
        val time = millis
        rushed.value = overtaken || waiting.isNotEmpty()
        owed = forward
        if (!cover(forward)) {
            owed = null
            run("Reader.turn($forward)")
            return@coroutineScope
        }
        val below = async { changeBelow(forward, byHand = false) }
        // Null when that takes longer. False: this is the end of the book.
        if (withTimeoutOrNull(PATIENCE) { below.await() } != false) {
            val clearing = launch { clear(below) }
            if (goOn(below) { animate(0f, 1f, animationSpec = tween(time, easing = easing)) { value, _ -> show(value) } }) {
                clearing.join()
                land()
            }
        }
        drop()
    }

    fun grab(forward: Boolean) {
        val before = running?.takeIf { it.isActive }
        overtaken = before != null
        rushed.value = overtaken
        val time = millis
        pull = 0f
        held = true
        val end = CompletableDeferred<Release>().also { released = it }
        running = scope.launch {
            // What was moving comes down first, quickly.
            before?.join()
            following = false
            overtaken = false
            rushed.value = false
            if (!cover(forward)) {
                if (end.await().goesOn) run("Reader.turn($forward)")
                return@launch
            }
            val below = async { changeBelow(forward, byHand = true) }
            val clearing = launch { clear(below) }
            // No page there: the paper falls back out of the hand.
            launch { if (below.await() == false) end.complete(Release(false, 0f)) }
            val catchUp = if (held) {
                launch {
                    // The finger moved on while the picture was taken.
                    if (pull > 0f) animate(0f, 1f, animationSpec = tween(CATCH_UP, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) { part, _ -> show(pull * part) }
                    following = true
                    show(pull)
                }
            } else {
                null
            }
            val release = end.await()
            catchUp?.cancelAndJoin()
            following = false
            val stiffness = FlipSpring.stiffness(time)
            val omega = kotlin.math.sqrt(stiffness)
            val spring = spring<Float>(stiffness = stiffness, visibilityThreshold = 0.002f)
            if (release.goesOn) {
                // On a quick flick where paper hasn't moved yet, let WebView finish preparing the next page before curling so the motion never stutters mid-flight.
                if (part <= 0.02f) {
                    if (withTimeoutOrNull(PATIENCE) { below.await() } == false) {
                        drop()
                        turnWaiting()
                        return@launch
                    }
                }
                val maxPace = (omega * (1f - part)).coerceAtMost(FASTEST)
                if (goOn(below) { animate(part, 1f, release.pace.coerceIn(0f, maxPace), spring) { value, _ -> show(value) } }) {
                    clearing.join()
                    land()
                }
            } else {
                val there = below.await() != false
                returning = there
                val maxBack = (omega * part).coerceAtMost(FASTEST)
                reach(0f) { animate(part, 0f, release.pace.coerceIn(-maxBack, 0f), spring) { value, _ -> show(value) } }
                returning = false
                if (there) ask("Reader.unturn")
            }
            drop()
            turnWaiting()
        }
    }

    /** Lets the paper move on its way, or back when it turns out that there is no page below it. Then false. */
    private suspend fun goOn(below: Deferred<Boolean?>, motion: suspend () -> Unit): Boolean = coroutineScope {
        val moving = launch { reach(1f, motion) }
        if (below.await() == false) {
            moving.cancelAndJoin()
            animate(part, 0f, animationSpec = tween(CATCH_UP)) { value, _ -> show(value) }
            false
        } else {
            moving.join()
            true
        }
    }

    /** Lets [motion] bring the paper to [target], or does so quickly once somebody waits for it. */
    private suspend fun reach(target: Float, motion: suspend () -> Unit) = coroutineScope {
        val moving = launch { motion() }
        val hurry = launch {
            rushed.first { it }
            moving.cancelAndJoin()
            animate(part, target, animationSpec = tween(RUSH, easing = easing)) { value, _ -> show(value) }
        }
        moving.join()
        if (moving.isCancelled) hurry.join() else hurry.cancel()
    }

    /** Takes the blank paper off the new page: at once while nothing of it is seen, else softly. */
    private suspend fun clear(below: Deferred<Boolean?>) {
        if (below.await() == false) return
        if (part <= 0f) blank = 0f else animate(blank, 0f, animationSpec = tween(CLEARING)) { value, _ -> blank = value }
    }

    /** The picture on the back of the leaf is not drawn quite like the page: one goes over into the other. */
    private suspend fun land() {
        if (left?.let { it.forward && it.other != null } == true) animate(0f, 1f, animationSpec = tween(CLEARING)) { value, _ -> landed = value }
    }

    /** [part] of the width, in the direction the page turns. */
    fun drag(part: Float) {
        if (!held) return
        pull = part.coerceIn(0f, 1f)
        if (following) show(pull)
    }

    /** [pace] is how fast the finger was, in widths per second and in the direction the page turns. */
    fun release(goesOn: Boolean, pace: Float = 0f) {
        held = false
        released.complete(Release(goesOn, pace))
    }

    /** From the page: whether it could be turned. */
    fun onTurned(id: Int, moved: Boolean) {
        if (id == answers) answer?.complete(moved)
    }

    /** Ends what is moving, with the page where it was going. */
    private fun stop() {
        running?.cancel()
        running = null
        held = false
        following = false
        overtaken = false
        rushed.value = false
        if (returning) {
            returning = false
            run("Reader.unturn(0)")
        }
        drop()
        // Stopped too early: the page has to turn all the same.
        owed?.let { run("Reader.turn($it)") }
        owed = null
        waiting.forEach { run("Reader.turn($it)") }
        waiting.clear()
    }

    /** Takes the picture away. As large as the screen, it does not wait for the garbage collector: a few turns in a row would pile up. */
    private fun drop() {
        val page = left ?: return
        left = null
        covered = true
        scope.launch {
            // One frame removes the layer from screen; a second lets the GPU finish before recycling.
            withFrameNanos { }
            covered = false
            withFrameNanos { }
            page.image.asAndroidBitmap().recycle()
            page.other?.image?.asAndroidBitmap()?.recycle()
        }
    }

    /** How far the paper is on its way, whichever way that is. */
    private var part: Float
        get() = if (left?.forward == false) 1 - turned else turned
        set(value) {
            turned = if (left?.forward == false) 1 - value else value
        }

    private fun show(value: Float) {
        part = value.coerceIn(0f, 1f)
    }

    /** Puts the picture of this page over the WebView. False when there can be none. */
    private suspend fun cover(forward: Boolean): Boolean {
        if (covered) {
            // Or the paper that was still moving would be in the picture.
            withFrameNanos { }
        }
        val page = picture(forward) ?: return false
        blank = 1f
        landed = 0f
        turned = if (forward) 0f else 1f
        left = page
        return true
    }

    /** Turns the page below the picture. False when there is none to turn to, null when that takes too long to know. */
    private suspend fun changeBelow(forward: Boolean, byHand: Boolean): Boolean? {
        // One frame puts the picture on screen before anything below it changes.
        withFrameNanos { }
        owed = null
        val moved = ask("Reader.flip", "$forward, $byHand")
        val page = left
        if (moved != false && page != null && (page.isOpenBook || !forward)) page.other = covered(forward, page.isOpenBook)
        return moved
    }

    /** Picture of what the WebView shows, though it is covered on the screen. Of two pages only the one on the leaf. */
    private suspend fun covered(forward: Boolean, isOpenBook: Boolean): CoveredPart? {
        val page = view ?: return null
        val width = if (isOpenBook) page.width / 2 else page.width
        val from = if (isOpenBook && !forward) page.width - width else 0
        val image = try {
            Bitmap.createBitmap(width.coerceAtLeast(1), page.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }
        page.draw(Canvas(image).apply { translate(-page.scrollX.toFloat() - from, -page.scrollY.toFloat()) })
        return CoveredPart(withContext(Dispatchers.Default) { onGpu(image) }.asImageBitmap(), Offset(from.toFloat(), 0f))
    }

    /** Calls a function of the page and waits until the screen shows what it did. */
    private suspend fun ask(function: String, arguments: String? = null): Boolean? {
        val page = view ?: return null
        val wait = CompletableDeferred<Boolean>().also { answer = it }
        run("$function(${listOfNotNull("${++answers}", arguments).joinToString()})")
        return withTimeoutOrNull(LONGEST) {
            wait.await().also { moved ->
                if (moved) {
                    suspendCancellableCoroutine { shown ->
                        page.postVisualStateCallback(answers.toLong(), object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                if (shown.isActive) shown.resume(Unit)
                            }
                        })
                    }
                }
            }
        }
    }

    private fun run(script: String) {
        view?.evaluateJavascript(script, null)
    }

    private suspend fun picture(forward: Boolean): LeftPage? {
        val page = view ?: return null
        val target = window ?: return null
        if (page.width <= 0 || page.height <= 0) return null
        val at = IntArray(2).also(page::getLocationInWindow)
        val width = page.width
        val height = page.height
        val image = withContext(Dispatchers.Default) {
            try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (_: OutOfMemoryError) {
                null
            }
        } ?: return null
        val copied = suspendCancellableCoroutine { done ->
            val area = Rect(at[0], at[1], at[0] + width, at[1] + height)
            try {
                PixelCopy.request(target, area, image, { if (done.isActive) done.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            } catch (_: IllegalArgumentException) {
                // The window is not on screen.
                done.resume(false)
            }
        }
        if (!copied) return null
        // Handed to the GPU here: as part of the first picture of the motion it would hold that up.
        val drawn = withContext(Dispatchers.Default) { onGpu(image) }
        val density = page.resources.displayMetrics.density
        return LeftPage(drawn.asImageBitmap(), Offset(at[0].toFloat(), at[1].toFloat()), forward, Sheets.fit(width / density, height / density))
    }

    private fun onGpu(image: Bitmap): Bitmap = image.copy(Bitmap.Config.HARDWARE, false)?.also { image.recycle() } ?: image

    private class Release(val goesOn: Boolean, val pace: Float)

    private companion object {
        const val CATCH_UP = 60
        const val RUSH = 160
        const val CLEARING = 80

        /** Taps ahead of the paper. Whoever is further ahead gets there at once. */
        const val MOST_WAITING = 3

        /** Longer than a page or chapter turn usually takes, prioritizing a stutter-free curl over starting early. */
        const val PATIENCE = 350L

        /** Widths per second. */
        const val FASTEST = 6f

        /** A chapter that takes longer to load is shown when it is there. */
        const val LONGEST = 1_500L
    }
}
