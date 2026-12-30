package com.ann.ebookreader.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The settings for all books. One instance for the whole app. */
class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val books = context.getSharedPreferences("settings-books", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read(context))
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    fun set(new: ReaderSettings) {
        _settings.value = new
        prefs.edit { new.toMap().forEach { (key, value) -> putString(key, value) } }
    }

    /** Settings of one book, read when it is opened. */
    fun forBook(id: String): BookSettings = BookSettings(id, _settings.value, books) { change -> set(change(_settings.value)) }

    /** What was changed for single books, by their ids. */
    fun ofBooks(): Map<String, String> = books.all.mapNotNull { (id, own) -> (own as? String)?.let { id to it } }.toMap()

    /** Books that were changed here stay as they are. */
    fun addBooks(own: Map<String, String>) = books.edit { for ((id, changes) in own) if (!books.contains(id)) putString(id, changes) }

    fun forget(id: String) = books.edit { remove(id) }

    private fun read(context: Context): ReaderSettings {
        val saved = prefs.all.mapValues { it.value.toString() }
        return ReaderSettings.of(saved.ifEmpty { firstVersion(context) })
    }

    /** The first versions kept their settings elsewhere, with one margin and finer letter gaps. */
    private fun firstVersion(context: Context): Map<String, String> {
        val old = context.getSharedPreferences("reader", Context.MODE_PRIVATE).all.mapValues { it.value.toString() }
        return buildMap {
            for (key in listOf("font", "fontSize", "weight", "lineHeight", "paragraphGap", "pageGap", "rate")) {
                old[key]?.let { put(key, it) }
            }
            old["letterGap"]?.toIntOrNull()?.let { put("letterGap", "${it / 10}") }
            old["margin"]?.let { put("marginSides", it) }
            old["colors"]?.toIntOrNull()?.let(PageColors.entries::getOrNull)?.let { put("colors", it.name) }
        }
    }
}

/** What was changed while reading one book. It wins over the settings for all books, value by value. */
class BookSettings(
    private val id: String,
    private var general: ReaderSettings,
    private val prefs: SharedPreferences,
    private val onAllBooks: (change: (ReaderSettings) -> ReaderSettings) -> Unit,
) {

    private val _settings = MutableStateFlow(general.with(decode(prefs.getString(id, null).orEmpty())))
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    val isChanged: Boolean get() = _settings.value != general

    fun set(new: ReaderSettings) {
        _settings.value = new
        val own = new.differences(general)
        prefs.edit { if (own.isEmpty()) remove(id) else putString(id, encode(own)) }
    }

    fun reset() = set(general)

    fun toggleFullScreen() {
        val on = !_settings.value.fullScreen
        changeAll { it.copy(fullScreen = on) }
    }

    /** One step, see ReaderSettings.autoPace. */
    fun changeAutoPace(text: Boolean, faster: Boolean) {
        val pace = _settings.value.autoPace(text).step(faster)
        changeAll { it.withAutoPace(text, pace) }
    }

    fun setWarm(on: Boolean) = changeAll { it.copy(warm = on) }

    /** Whoever sets how warm the light is wants to see it. */
    fun setWarmth(percent: Int) = changeAll { it.copy(warm = true, warmth = ReaderSettings.WARMTH.clamp(percent)) }

    /** While reading, but for all books. */
    private fun changeAll(change: (ReaderSettings) -> ReaderSettings) {
        general = change(general)
        _settings.value = change(_settings.value)
        onAllBooks(change)
    }

    private fun encode(map: Map<String, String>) = map.entries.joinToString(";") { "${it.key}=${it.value}" }

    private fun decode(text: String) = text.split(';').filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
}
