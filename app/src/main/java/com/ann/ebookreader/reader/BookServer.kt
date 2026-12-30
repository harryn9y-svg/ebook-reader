package com.ann.ebookreader.reader

import android.content.res.AssetManager
import android.webkit.WebResourceResponse
import com.ann.ebookreader.book.ImageSize
import com.ann.ebookreader.book.TextBook
import com.ann.ebookreader.fonts.FontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** Answers every request of the reader page from the book and the app's assets. Nothing reaches a network. */
class BookServer(
    private val assets: AssetManager,
    private val book: TextBook,
    /** The font in use when it is one of the phone or an added one. */
    private val font: () -> FontFamily?,
    private val start: () -> JSONObject,
) {

    fun respond(host: String?, path: String, query: (String) -> String?): WebResourceResponse {
        if (host != HOST) return notFound()
        return try {
            when {
                path == "/reader.html" -> ok("text/html", assets.open("reader/reader.html"))
                path == "/reader.js" -> ok("text/javascript", assets.open("reader/reader.js"))
                path.startsWith("/fonts/") -> ok(mimeType(path), assets.open("fonts/" + path.substringAfterLast('/')))
                path.startsWith("/font/") -> fontFile(path)?.let { ok("font/ttf", it.inputStream()) } ?: notFound()
                path == "/book.json" -> ok("application/json", json(bookJson()))
                path == "/sizes" -> ok("application/json", json(sizes(query("p").orEmpty())))
                path.startsWith("/b/") -> {
                    val name = path.removePrefix("/b/")
                    book.files.open(name)?.let { ok(mimeType(name), CarefulStream(it)) } ?: notFound()
                }
                else -> notFound()
            }
        } catch (_: Exception) {
            // Runs on a WebView thread: a damaged entry must not take the app down.
            notFound()
        }
    }

    /** Only by the name and number that FontFamily.faces gave out, so that no page can ask for any other file. */
    private fun fontFile(path: String): File? {
        val family = font() ?: return null
        return family.files.withIndex().firstOrNull { (i, _) -> path == "/font/${family.css}/$i" }?.value?.file
    }

    private fun bookJson(): String = start()
        .put("chapters", JSONArray(book.chapters.map { JSONObject().put("p", it.path).put("s", it.size) }))
        // Where the entries of the table of contents begin in each file, for reading aloud to the end of one.
        .put(
            "starts",
            JSONObject().apply {
                for ((chapter, entries) in book.toc.groupBy { it.chapter }) put("$chapter", JSONArray(entries.map { it.fragment }))
            },
        )
        .toString()

    private fun sizes(paths: String): String {
        val list = JSONArray(paths)
        val out = JSONArray()
        for (i in 0 until list.length()) {
            val size = runCatching { book.files.open(list.getString(i))?.use(ImageSize::read) }.getOrNull()
            out.put(size?.let { JSONArray(listOf(it.width, it.height)) } ?: JSONObject.NULL)
        }
        return out.toString()
    }

    private fun json(s: String): InputStream = ByteArrayInputStream(s.toByteArray())

    private fun ok(mime: String, data: InputStream) =
        WebResourceResponse(mime, if (mime == "text/html") "utf-8" else null, 200, "OK", HEADERS, data)

    private fun notFound() =
        WebResourceResponse("text/plain", null, 404, "Not Found", HEADERS, ByteArrayInputStream(ByteArray(0)))

    private fun mimeType(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "html", "xhtml", "htm", "xml" -> "text/plain" // fetched as bytes, the page decodes it itself
        "css" -> "text/css"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "svg" -> "image/svg+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    companion object {
        const val HOST = "book.local"
        const val URL = "https://$HOST/reader.html"

        /** Scripts inside books never run. */
        private val HEADERS = mapOf(
            "Content-Security-Policy" to "default-src 'self' data:; script-src 'self'; style-src 'self' 'unsafe-inline'",
            "Cache-Control" to "no-store",
        )
    }
}

/**
 * Leaving a book closes its file, maybe while the WebView still reads a picture from it. The WebView
 * expects an IOException then; anything else would take the app down.
 */
private class CarefulStream(stream: InputStream) : FilterInputStream(stream) {
    override fun read(): Int = careful { super.read() }
    override fun read(b: ByteArray, off: Int, len: Int): Int = careful { super.read(b, off, len) }
    override fun skip(n: Long): Long = careful { super.skip(n) }
    override fun available(): Int = careful { super.available() }

    private inline fun <T> careful(read: () -> T): T = try {
        read()
    } catch (e: RuntimeException) {
        throw IOException(e)
    }
}
