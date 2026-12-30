package com.ann.ebookreader.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.ann.ebookreader.AppData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

data class BackupState(
    val working: Boolean = false,
    /** Milliseconds since 1970, 0 when there never was a backup. */
    val savedAt: Long = 0,
    val justSaved: Boolean = false,
    val saveFailed: Boolean = false,
    val restored: AppData.Restored? = null,
    val notABackup: Boolean = false,
)

/** Writes backups to files the reader picks and reads them back. [scope] outlives every screen. */
class Backups(context: Context, private val data: AppData, private val scope: CoroutineScope) {

    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(BackupState(savedAt = prefs.getLong("savedAt", 0)))
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun save(file: Uri) = work {
        val text = data.backup().encode()
        val written = withContext(Dispatchers.IO) {
            runCatching {
                (resolver.openOutputStream(file, "wt") ?: throw IOException()).use { it.write(text.toByteArray()) }
            }.isSuccess
        }
        val now = System.currentTimeMillis()
        if (written) prefs.edit { putLong("savedAt", now) }
        _state.update { if (written) it.copy(savedAt = now, justSaved = true) else it.copy(saveFailed = true) }
    }

    fun restore(file: Uri) = work {
        val backup = withContext(Dispatchers.IO) {
            runCatching { resolver.openInputStream(file)?.use(::textOf) }.getOrNull()?.let(Backup::decode)
        }
        val restored = backup?.let { data.restore(it) }
        _state.update { it.copy(restored = restored, notABackup = restored == null) }
    }

    /** Null for files far too large to be a backup, such as a book picked by mistake. */
    private fun textOf(input: InputStream): String? {
        val bytes = input.readUpTo(MAX_BYTES + 1)
        return if (bytes.size > MAX_BYTES) null else String(bytes)
    }

    private fun InputStream.readUpTo(count: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < count) {
            val read = read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun work(block: suspend () -> Unit) {
        if (_state.value.working) return
        _state.update { BackupState(working = true, savedAt = it.savedAt) }
        scope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(working = false) }
            }
        }
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
