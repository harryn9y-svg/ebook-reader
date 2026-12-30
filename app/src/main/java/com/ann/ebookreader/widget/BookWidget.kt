package com.ann.ebookreader.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.ann.ebookreader.EbookReaderApp
import com.ann.ebookreader.R

/** The books being read, on the home screen of the phone. One widget that shows more the larger it is made. */
class BookWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == NEW_DAY) update(context, anew = false)
    }

    /** Added, or the phone was started or got another version of the app. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context, anew = true)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        // From Android 12 on the launcher has every size already.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) update(context, anew = true)
    }

    private fun update(context: Context, anew: Boolean) {
        val app = context.applicationContext as? EbookReaderApp ?: return
        // Keeps the process until it is done. Null when it is not called by a broadcast.
        val pending: PendingResult? = goAsync()
        app.atHome.update(anew).invokeOnCompletion { pending?.finish() }
    }

    companion object {
        private const val NEW_DAY = "com.harryn9y.ebookreader.NEW_DAY"

        fun newDay(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, BookWidget::class.java).setAction(NEW_DAY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
            ?.getAppWidgetIds(ComponentName(context, BookWidget::class.java)) ?: IntArray(0)

        fun isUsed(context: Context) = ids(context).isNotEmpty()

        fun show(context: Context, now: ReadingNow, covers: Map<String, Bitmap>) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val views = WidgetSize.entries.associateWith { WidgetViews(context, now, covers).of(it) }
            for (id in ids(context)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.updateAppWidget(id, RemoteViews(views.mapKeys { (size, _) -> SizeF(size.width.toFloat(), size.height.toFloat()) }))
                } else {
                    // How it is when the phone is held upright.
                    val options = manager.getAppWidgetOptions(id)
                    val size = WidgetSize.of(
                        width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WidgetSize.WIDE.width),
                        height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, WidgetSize.WIDE.height),
                    )
                    manager.updateAppWidget(id, views.getValue(size))
                }
            }
        }
    }
}

/** What a launcher shows for the widget, which it draws by itself from the layouts of the app. */
class WidgetViews(private val context: Context, private val now: ReadingNow, private val covers: Map<String, Bitmap>) {

    fun of(size: WidgetSize): RemoteViews {
        val last = now.books.firstOrNull()
        return when {
            last == null -> layout(if (size == WidgetSize.SMALL) R.layout.widget_empty_small else R.layout.widget_empty).apply {
                opens(ROOT, Door.LIBRARY)
            }
            size == WidgetSize.SMALL -> small(last)
            size == WidgetSize.WIDE -> wide(last)
            else -> large()
        }
    }

    private fun small(book: BookNow) = layout(R.layout.widget_small).apply {
        setBook(ROOT, book)
        setTextViewText(R.id.widget_percent, context.getString(R.string.percent, book.percent))
    }

    private fun wide(book: BookNow) = layout(R.layout.widget_wide).apply {
        setBook(ROOT, book)
        setTextViewText(R.id.widget_title, book.title)
        val place = placeOf(book)
        setTextViewText(R.id.widget_place, place)
        setViewVisibility(R.id.widget_place, if (place.isEmpty()) View.GONE else View.VISIBLE)
        setTextViewText(R.id.widget_percent, context.getString(R.string.percent, book.percent))
        setViewVisibility(R.id.widget_streak, if (now.streak > 0) View.VISIBLE else View.INVISIBLE)
        setTextViewText(R.id.widget_days, context.getString(R.string.days, now.streak))
        opens(R.id.widget_streak, Door.HOME)
        setViewVisibility(R.id.widget_listen, if (book.hasPages) View.GONE else View.VISIBLE)
        opens(R.id.widget_listen, Door.LISTEN, book.id)
    }

    private fun large() = layout(R.layout.widget_large).apply {
        setViewVisibility(R.id.widget_days, if (now.streak > 0) View.VISIBLE else View.GONE)
        setTextViewText(R.id.widget_days, context.getString(R.string.widget_streak, now.streak))
        opens(R.id.widget_header, Door.HOME)
        removeAllViews(R.id.widget_books)
        for (i in 0 until ReadingNow.MOST) {
            val row = layout(R.layout.widget_row)
            val book = now.books.getOrNull(i)
            // Fewer books stay at the top.
            if (book == null) row.setViewVisibility(R.id.widget_book, View.INVISIBLE) else {
                row.setBook(R.id.widget_book, book)
                row.setTextViewText(R.id.widget_title, book.title)
            }
            addView(R.id.widget_books, row)
        }
    }

    /** The parts that every size has. Touching [view] opens the book. */
    private fun RemoteViews.setBook(view: Int, book: BookNow) {
        covers[book.id]?.let { setImageViewBitmap(R.id.widget_cover, it) }
        setProgressBar(R.id.widget_progress, 100, book.percent, false)
        setContentDescription(view, context.getString(R.string.widget_go_on, book.title, book.percent))
        opens(view, Door.READ, book.id)
    }

    private fun placeOf(book: BookNow): String = when {
        !book.hasPages -> book.chapter.orEmpty()
        book.pageCount == null -> context.getString(R.string.page_number, book.page)
        else -> context.getString(R.string.widget_page, book.page, book.pageCount)
    }

    private fun RemoteViews.opens(view: Int, door: Door, book: String? = null) = setOnClickPendingIntent(
        view,
        PendingIntent.getActivity(context, 0, door.intent(context, book), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    )

    private fun layout(id: Int) = RemoteViews(context.packageName, id)

    private companion object {
        /** The name by which Android knows what to round and to let grow into the app. */
        const val ROOT = android.R.id.background
    }
}
