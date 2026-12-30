package com.ann.ebookreader.fonts

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.SystemFonts
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** What happened to the fonts last, to be told once. */
sealed interface FontNews {
    /** [names] of the fonts that are new, [known] of those that were there before, [failed] files. */
    data class Added(val names: List<String>, val known: List<String>, val failed: List<String>) : FontNews
    data class Removed(val name: String) : FontNews
}

data class FontsState(
    /** Null until the files were looked at. */
    val added: List<FontFamily>? = null,
    val phone: List<FontFamily>? = null,
    val news: FontNews? = null,
)

/** The fonts of the phone and those the reader added. [scope] outlives every screen. */
class FontLibrary(context: Context, private val scope: CoroutineScope) {

    private val resolver = context.contentResolver
    private val dir = File(context.filesDir, "fonts")
    private val lock = Mutex()
    private val _state = MutableStateFlow(FontsState())
    val state: StateFlow<FontsState> = _state.asStateFlow()

    /** Out of sight, but its files stay until there is no more way back. */
    private var removed: FontFamily? = null

    /** The font called [id] in the settings, or null when it is gone. */
    suspend fun find(id: String): FontFamily? = when {
        id.startsWith(FontFamilies.ADDED) -> added().find { it.id == id }
        id.startsWith(FontFamilies.PHONE) -> phone().find { it.id == id }
        else -> null
    }

    /** Looks for the fonts when that was not done yet. */
    fun load() {
        scope.launch {
            added()
            phone()
        }
    }

    private suspend fun added(): List<FontFamily> {
        if (_state.value.added == null) lock.withLock { if (_state.value.added == null) listAdded() }
        return _state.first { it.added != null }.added.orEmpty()
    }

    private suspend fun listAdded() {
        val all = withContext(Dispatchers.IO) {
            FontFamilies.group(FontFamilies.ADDED, dir.listFiles().orEmpty().sorted().mapNotNull(::fontFile))
        }
        _state.update { state -> state.copy(added = all.filter { it.id != removed?.id }) }
    }

    private suspend fun phone(): List<FontFamily> {
        if (_state.value.phone == null) {
            lock.withLock {
                if (_state.value.phone == null) {
                    val all = withContext(Dispatchers.IO) {
                        // Fonts for other scripts and for symbols are of no use for reading.
                        FontFamilies.group(FontFamilies.PHONE, phoneFiles().mapNotNull(::fontFile).filter { it.info.vietnamese })
                    }
                    _state.update { it.copy(phone = all) }
                }
            }
        }
        return _state.value.phone.orEmpty()
    }

    private fun phoneFiles(): List<File> {
        val files = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            SystemFonts.getAvailableFonts().mapNotNull { it.file }
        } else {
            File("/system/fonts").listFiles().orEmpty().toList()
        }
        return files.distinct().sorted()
    }

    private fun fontFile(file: File): FontFile? = FontInfo.read(file)?.let { FontFile(file, it) }

    fun add(files: List<Uri>) {
        if (files.isEmpty()) return
        scope.launch {
            forgetRemoved()
            val names = LinkedHashSet<String>()
            val known = LinkedHashSet<String>()
            val failed = ArrayList<String>()
            lock.withLock {
                withContext(Dispatchers.IO) {
                    for (uri in files) {
                        val copied = runCatching { copy(uri) }.getOrNull()
                        when {
                            copied == null -> failed += runCatching { nameOf(uri) }.getOrNull() ?: "?"
                            copied.isNew -> names += copied.info.family
                            else -> known += copied.info.family
                        }
                    }
                }
                listAdded()
            }
            _state.update { it.copy(news = FontNews.Added(names.toList(), (known - names).toList(), failed)) }
        }
    }

    private class Copied(val info: FontInfo, val isNew: Boolean)

    /** Null when the file cannot be used as a font. A font that is there already is not kept twice. */
    private fun copy(uri: Uri): Copied? {
        dir.mkdirs()
        val temp = File(dir.parentFile, "font.new")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            (resolver.openInputStream(uri) ?: throw IOException()).use { input ->
                temp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        // A film or a book picked by mistake.
                        if (size > MAX_BYTES) return null
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                    }
                }
            }
            val info = FontInfo.read(temp) ?: return null
            if (Typeface.Builder(temp).build() == null) return null
            if (dir.listFiles().orEmpty().any { FontInfo.read(it) == info }) return Copied(info, isNew = false)
            val target = File(dir, digest.digest().take(12).joinToString("") { "%02x".format(it) })
            if (!temp.renameTo(target)) throw IOException()
            return Copied(info, isNew = true)
        } finally {
            temp.delete()
        }
    }

    private fun nameOf(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment

    /** Books that use it show their own font. [undoRemove] brings it back until [endNews]. */
    fun remove(family: FontFamily) {
        scope.launch {
            forgetRemoved()
            removed = family
            _state.update { state -> state.copy(added = state.added?.filter { it.id != family.id }, news = FontNews.Removed(family.name)) }
        }
    }

    fun undoRemove() {
        val family = removed ?: return
        removed = null
        _state.update { it.copy(added = (it.added.orEmpty() + family).sortedBy(FontFamily::name), news = null) }
    }

    /** The news were read or the list was closed. */
    fun endNews() {
        _state.update { it.copy(news = null) }
        scope.launch { forgetRemoved() }
    }

    private suspend fun forgetRemoved() {
        val family = removed ?: return
        removed = null
        withContext(Dispatchers.IO) { family.files.forEach { it.file.delete() } }
    }

    private companion object {
        const val MAX_BYTES = 40L * 1024 * 1024
    }
}
