package com.ann.ebookreader.pages

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import com.ann.ebookreader.book.BookFiles
import com.ann.ebookreader.book.ImageSize
import java.io.IOException
import kotlin.math.roundToInt

/** [known] are the ratios found out when the comic was opened before. */
class ComicPages(private val files: BookFiles, private val names: List<String>, known: List<Float>? = null) : PageSource {

    override val ratios: List<Float> = known?.takeIf { it.size == names.size } ?: names.map { name ->
        val size = runCatching { files.open(name)?.use(ImageSize::read) }.getOrNull()
        if (size != null) size.height.toFloat() / size.width else decodedRatio(name)
    }

    private fun decodedRatio(name: String): Float {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { files.open(name)?.use { BitmapFactory.decodeStream(it, null, options) } }
        return if (options.outWidth > 0 && options.outHeight > 0) options.outHeight.toFloat() / options.outWidth else 1.4f
    }

    override fun render(page: Int, width: Int, crop: Crop): Bitmap? {
        if (crop == Crop.NONE) return decode(names[page], width, onGpu = true)
        val whole = decode(names[page], (width / crop.width).roundToInt(), onGpu = false) ?: return null
        val shown = Bitmap.createBitmap(
            (whole.width * crop.width).roundToInt().coerceAtLeast(1),
            (whole.height * crop.height).roundToInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        shown.eraseColor(Color.WHITE)
        val left = -whole.width * crop.left
        val top = -whole.height * crop.top
        Canvas(shown).drawBitmap(whole, null, RectF(left, top, left + whole.width, top + whole.height), Paint(Paint.FILTER_BITMAP_FLAG))
        whole.recycle()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return shown
        val drawn = shown.copy(Bitmap.Config.HARDWARE, false) ?: return shown
        shown.recycle()
        return drawn
    }

    private class Open(val page: Int, val decoder: BitmapRegionDecoder)

    /** Those of the last two pages, as the end of one is often on screen together with the beginning of the next. Each holds its file in memory. */
    private val open = ArrayDeque<Open>()

    private fun decoder(page: Int): BitmapRegionDecoder? {
        open.firstOrNull { it.page == page }?.let { return it.decoder }
        @Suppress("DEPRECATION") // What replaces it needs Android 12.
        val new = try {
            files.open(names[page])?.use { BitmapRegionDecoder.newInstance(it, false) }
        } catch (_: IOException) {
            // Not every kind of picture can be read in parts.
            null
        } ?: return null
        if (open.size == 2) open.removeFirst().decoder.recycle()
        open += Open(page, new)
        return new
    }

    override fun hasParts(page: Int): Boolean = decoder(page) != null

    override fun renderPart(page: Int, width: Int, crop: Crop, strip: Strip, part: Int): Bitmap? {
        val decoder = decoder(page) ?: return null
        val top = strip.edge(part, decoder.height, crop)
        val area = Rect(
            (decoder.width * crop.left).roundToInt(),
            top,
            (decoder.width * (1 - crop.right)).roundToInt(),
            strip.edge(part + 1, decoder.height, crop).coerceAtLeast(top + 1),
        )
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(area.width(), area.height(), width) }
        val isGpu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        if (area.width() / options.inSampleSize <= width) {
            if (isGpu) {
                options.inPreferredConfig = Bitmap.Config.HARDWARE
                runCatching { decoder.decodeRegion(area, options) }.getOrNull()?.let { return it }
            }
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            return decoder.decodeRegion(area, options)
        }
        val large = decoder.decodeRegion(area, options) ?: return null
        val shown = Bitmap.createScaledBitmap(large, width, (width.toFloat() * large.height / large.width).roundToInt().coerceAtLeast(1), true)
        if (shown !== large) large.recycle()
        if (!isGpu) return shown
        val drawn = shown.copy(Bitmap.Config.HARDWARE, false) ?: return shown
        shown.recycle()
        return drawn
    }

    private fun decode(name: String, width: Int, onGpu: Boolean): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        files.open(name)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        options.inSampleSize = sampleSize(options.outWidth, options.outHeight, width)
        options.inJustDecodeBounds = false
        // The rest of the way down to the width on screen: samples are powers of two, which leaves up to 4 times the pixels.
        val sampled = options.outWidth / options.inSampleSize
        if (sampled > width) {
            options.inDensity = sampled
            options.inTargetDensity = width
        }
        // Pixels go straight to the GPU instead of living in memory twice. Android 8 did that badly.
        if (onGpu && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            options.inPreferredConfig = Bitmap.Config.HARDWARE
            files.open(name)?.use { BitmapFactory.decodeStream(it, null, options) }?.let { return it }
        }
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        return files.open(name)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    override fun close() {
        open.forEach { it.decoder.recycle() }
        open.clear()
        files.close()
    }

    companion object {
        private const val MAX_PIXELS = 16_000_000L
        private const val MAX_SIDE = 16_000

        /** Largest power of two that keeps the page sharp on screen and small enough to be drawn at all. */
        fun sampleSize(width: Int, height: Int, target: Int): Int {
            var sample = 1
            while (
                width / (sample * 2) >= target ||
                (width / sample).toLong() * (height / sample) > MAX_PIXELS ||
                height / sample > MAX_SIDE
            ) {
                sample *= 2
            }
            return sample
        }
    }
}
