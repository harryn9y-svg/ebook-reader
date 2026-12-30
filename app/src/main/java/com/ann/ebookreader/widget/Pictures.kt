package com.ann.ebookreader.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import com.ann.ebookreader.book.StoredBook
import com.ann.ebookreader.ui.home.cardColors

/** Launchers show finished pictures only, so what the screens of the app draw for themselves is drawn here. */
object Pictures {

    /** In dp. */
    private const val WIDTH = 100
    private const val HEIGHT = 147
    private const val CORNER = 4f

    /** A cover with round corners, or a plain card with the title when there is no [picture]. */
    fun cover(context: Context, book: StoredBook, picture: Bitmap?): Bitmap {
        val density = context.resources.displayMetrics.density
        val cover = createBitmap((WIDTH * density).toInt(), (HEIGHT * density).toInt())
        val canvas = Canvas(cover)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val (paper, ink) = cardColors(book.title)
        if (picture == null) {
            paint.color = paper.toArgb()
        } else {
            paint.shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(filling(picture, cover.width.toFloat(), cover.height.toFloat()))
            }
        }
        canvas.drawRoundRect(0f, 0f, cover.width.toFloat(), cover.height.toFloat(), CORNER * density, CORNER * density, paint)
        if (picture == null) {
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.toArgb()
                textSize = 14 * density
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val edge = 10 * density
            val title = StaticLayout.Builder.obtain(book.title, 0, book.title.length, text, (cover.width - 2 * edge).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(4)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            canvas.withTranslation(edge, edge) { title.draw(this) }
        }
        return cover
    }

    /** Scales [picture] so that nothing of the room stays empty, and centers it. */
    private fun filling(picture: Bitmap, width: Float, height: Float) = Matrix().apply {
        val scale = maxOf(width / picture.width, height / picture.height)
        setScale(scale, scale)
        postTranslate((width - picture.width * scale) / 2, (height - picture.height * scale) / 2)
    }

    /** An icon of the app on its dark green. */
    fun icon(context: Context, @DrawableRes icon: Int): Icon = onGreen(context) { density ->
        val drawable = context.getDrawable(icon) ?: return@onGreen
        val edge = ((ICON - 32) / 2 * density).toInt()
        drawable.mutate().setTint(ON_MOSS)
        drawable.setBounds(edge, edge, width - edge, height - edge)
        drawable.draw(this)
    }

    /** The upper part of a [cover], rising from the lower edge. */
    fun icon(context: Context, cover: Bitmap): Icon = onGreen(context) { density ->
        val left = (ICON - 40) / 2 * density
        val top = 32 * density
        val scale = 40 * density / cover.width
        withClip(0f, top, width.toFloat(), height.toFloat()) {
            drawBitmap(cover, Matrix().apply { setScale(scale, scale); postTranslate(left, top) }, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    /** The color of the app's icon and of its widget, whatever look the app has. */
    private const val MOSS = 0xFF24443A.toInt()
    private const val ON_MOSS = 0xFFFAF6EC.toInt()

    /** An adaptive icon in dp. The launcher cuts its own shape, at least 66 across, out of the middle. */
    private const val ICON = 108f

    private fun onGreen(context: Context, draw: Canvas.(density: Float) -> Unit): Icon {
        val density = context.resources.displayMetrics.density
        val size = (ICON * density).toInt()
        val bitmap = createBitmap(size, size)
        Canvas(bitmap).apply { drawColor(MOSS) }.draw(density)
        return Icon.createWithAdaptiveBitmap(bitmap)
    }
}
