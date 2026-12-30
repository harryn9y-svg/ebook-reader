package com.ann.ebookreader.pages

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import com.ann.ebookreader.book.PdfOutline
import com.ann.ebookreader.book.Phone
import com.ann.ebookreader.book.TocEntry
import java.io.File
import kotlin.math.sqrt

/**
 * Uses the PDF renderer built into Android, so the app ships no PDF library. [known] are the ratios found
 * out when the file was opened before; no page is drawn with more than [mostPixels]. Throws [PdfLockedException]
 * when the file needs another [password].
 */
class PdfPages(
    private val file: File,
    known: List<Float>? = null,
    private val mostPixels: Long = 12_000_000L,
    password: String? = null,
) : PageSource {

    private val renderer = Phone.open(file).use { ParcelFileDescriptor.dup(it.fd) }.let { fd ->
        try {
            if (password != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                PdfRenderer(fd, LoadParams.Builder().setPassword(password).build())
            } else {
                PdfRenderer(fd)
            }
        } catch (e: SecurityException) {
            // The file itself is open by now, so this can only be about the password.
            fd.close()
            throw PdfLockedException(e)
        } catch (e: Exception) {
            fd.close()
            throw e
        }
    }

    override val ratios: List<Float> = known?.takeIf { it.size == renderer.pageCount } ?: List(renderer.pageCount) { i ->
        renderer.openPage(i).use { it.height.toFloat() / it.width.coerceAtLeast(1) }
    }

    override fun render(page: Int, width: Int, crop: Crop): Bitmap? {
        val (w, h) = size(width, crop.ratio(ratios[page]), mostPixels)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        renderer.openPage(page).use { open ->
            // Only what is shown is drawn, at its full size, so letters stay sharp.
            val shown = if (crop == Crop.NONE) null else Matrix().apply {
                val wide = w / crop.width
                val high = h / crop.height
                setScale(wide / open.width.coerceAtLeast(1), high / open.height.coerceAtLeast(1))
                postTranslate(-crop.left * wide, -crop.top * high)
            }
            open.render(bitmap, null, shown, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return bitmap
        // Handed to the GPU here and not while the list scrolls, where it would cost a frame.
        val drawn = bitmap.copy(Bitmap.Config.HARDWARE, false) ?: return bitmap
        bitmap.recycle()
        return drawn
    }

    override fun outline(): List<TocEntry> = PdfOutline.read(file)

    override val hasText get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    override fun text(page: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return ""
        return renderer.openPage(page).use { open -> open.textContents.joinToString("\n") { it.text } }
    }

    override fun close() = renderer.close()

    companion object {
        private const val MAX_HEIGHT = 8192

        /** Before Android 15 there is no way to hand over a password. */
        val takesPassword get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

        /** Width and height to draw a page with: [width] wide, or smaller when that takes too many pixels. */
        fun size(width: Int, ratio: Float, mostPixels: Long): Pair<Int, Int> {
            val pixels = width.toDouble() * width * ratio
            val fitted = if (pixels > mostPixels) (width * sqrt(mostPixels / pixels)).toInt().coerceAtLeast(1) else width
            return fitted to (fitted * ratio).toInt().coerceIn(1, MAX_HEIGHT)
        }
    }
}
