package com.ann.ebookreader.reader

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs

/** The WebView that shows the text. One instance per open book. While it [drifts], it scrolls by itself with [speed], in pixels per second. */
@Composable
fun BookPage(reader: TextReader, turner: PageTurner, background: Color, auto: AutoRun, drifts: Boolean, speed: Float, modifier: Modifier = Modifier) {
    var generation by remember(reader) { mutableIntStateOf(0) }
    key(reader, generation) {
        var page by remember { mutableStateOf<WebView?>(null) }
        var ready by remember { mutableStateOf(false) }
        AndroidView(
            modifier = modifier,
            factory = { context ->
                createPage(context, reader, turner, background, onReady = { ready = true }, onLost = {
                    if (reader.onPageLost()) generation++
                }).also { page = it }
            },
            onRelease = { it.destroy() },
        )
        LaunchedEffect(page, ready) {
            val view = page ?: return@LaunchedEffect
            if (ready) reader.commands.collect { view.evaluateJavascript(it, null) }
        }
        DisposableEffect(page, ready) {
            turner.attach(page.takeIf { ready })
            onDispose { turner.attach(null) }
        }
        LaunchedEffect(page, ready) {
            if (ready) reader.turns.collect(turner::turn)
        }
        val pace by rememberUpdatedState(speed)
        LaunchedEffect(page, ready, drifts) {
            val view = page ?: return@LaunchedEffect
            if (!ready || !drifts) return@LaunchedEffect
            reader.setDrifting(true)
            try {
                drift(view, auto) { pace }
            } finally {
                reader.setDrifting(false)
            }
        }
    }
}

/** The view is moved and not the text inside of it, which knows only whole CSS pixels: about three of the screen, too rough to look at when slow. */
private suspend fun drift(view: WebView, auto: AutoRun, speed: () -> Float) {
    var left = view.scrollY
    auto.drift(
        speed = speed,
        isBusy = {
            // Thrown by a finger, or held in place by the browser as something above changed its height.
            (abs(view.scrollY - left) > ROUNDING).also { left = view.scrollY }
        },
        move = { pixels ->
            view.canScrollVertically(1).also {
                if (it) view.scrollBy(0, pixels)
                left = view.scrollY
            }
        },
    )
}

private const val ROUNDING = 2

@SuppressLint("SetJavaScriptEnabled")
private fun createPage(
    context: Context,
    reader: TextReader,
    turner: PageTurner,
    background: Color,
    onReady: () -> Unit,
    onLost: () -> Unit,
) =
    SelectableWebView(context, onTranslate = { reader.translate(context, it) }, onHighlight = reader::highlight).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(background.toArgb())
        isVerticalScrollBarEnabled = false
        overScrollMode = WebView.OVER_SCROLL_NEVER
        settings.apply {
            // Only the app's own reader.js can run, see the policy in BookServer.
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            textZoom = 100
        }
        addJavascriptInterface(PageBridge(this, reader, turner, onReady), "Host")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                return reader.server?.respond(url.host, url.path.orEmpty(), url::getQueryParameter)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            override fun onPageFinished(view: WebView, url: String) {
                // A WebView from long ago cannot run the reader and would only show an empty page.
                view.evaluateJavascript("typeof Reader") { if (it != "\"object\"") reader.onPageUnsupported() }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onLost()
                return true
            }
        }
        loadUrl(if (reader.light) BookServer.URL + "?light" else BookServer.URL)
    }

/** Called by reader.js on a background thread; everything is passed on to the main thread. */
private class PageBridge(private val view: WebView, private val reader: TextReader, private val turner: PageTurner, private val ready: () -> Unit) {

    @JavascriptInterface
    fun onReady() = post { ready() }

    @JavascriptInterface
    fun onTap(x: Double, y: Double) = post { reader.onTap(x.toFloat(), y.toFloat()) }

    @JavascriptInterface
    fun onSwipe(forward: Boolean) = post { reader.turn(forward) }

    @JavascriptInterface
    fun onTurned(id: Int, moved: Boolean) = post { turner.onTurned(id, moved) }

    @JavascriptInterface
    fun onPlace(place: String, progress: Double, right: Double) = post { reader.onPlace(place, progress.toFloat(), right.toFloat()) }

    @JavascriptInterface
    fun onJumped(left: String, progress: Double) = post { reader.onJumped(left, progress.toFloat()) }

    @JavascriptInterface
    fun onSentences(chapter: Int, from: Int, json: String, starts: String) = post { reader.onSentences(chapter, from, json, starts) }

    @JavascriptInterface
    fun onBookmark(place: String, text: String) = post { reader.onBookmark(place, text) }

    @JavascriptInterface
    fun onHighlight(id: String) = post { reader.chooseHighlight(id) }

    @JavascriptInterface
    fun onFound(search: Int, json: String) = post { reader.onFound(search, json) }

    @JavascriptInterface
    fun onSearched(search: Int, more: Boolean) = post { reader.onSearched(search, more) }

    @JavascriptInterface
    fun onError(message: String) {
        android.util.Log.w("BookPage", message)
    }

    private fun post(block: () -> Unit) {
        view.post(block)
    }
}
