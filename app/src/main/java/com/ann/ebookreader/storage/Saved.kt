package com.ann.ebookreader.storage

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/** A value in memory that follows its file. One instance for each file in the whole app. */
class Saved<T>(empty: T, private val file: TableFile<T>, private val scope: CoroutineScope) {

    private val _value = MutableStateFlow(empty)
    val value: StateFlow<T> = _value.asStateFlow()

    /** Fair, so changes happen in the order they were asked for, after the file was read. */
    private val lock = Mutex()
    private var readable = false

    init {
        scope.launch {
            lock.withLock {
                try {
                    _value.value = withContext(Dispatchers.IO) { file.read() }
                    readable = true
                } catch (e: IOException) {
                    Log.w("Saved", e)
                }
            }
        }
    }

    /** The value once the file has been read and every change asked for until now was made. */
    suspend fun get(): T = lock.withLock { _value.value }

    /** With [write] false the change waits in memory for the next one that is written. */
    fun change(write: Boolean = true, edit: (T) -> T) {
        scope.launch {
            lock.withLock {
                val new = edit(_value.value)
                _value.value = new
                // Never replaces a file that could not be read.
                if (write && readable) {
                    try {
                        withContext(Dispatchers.IO) { file.write(new) }
                    } catch (e: IOException) {
                        Log.w("Saved", e)
                    }
                }
            }
        }
    }
}
