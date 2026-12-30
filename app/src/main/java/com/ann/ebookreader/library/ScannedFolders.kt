package com.ann.ebookreader.library

import android.content.Context
import androidx.core.content.edit
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The folders of the phone that every scan goes through. One instance for the whole app. */
class ScannedFolders(context: Context) {

    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val _folders = MutableStateFlow(read())
    val folders: StateFlow<List<File>> = _folders.asStateFlow()

    fun set(folders: List<File>) {
        prefs.edit { putString("folders", folders.joinToString("\n") { it.path }) }
        _folders.value = folders
    }

    /** Those lying in a folder that is here already come with it. */
    fun add(folders: List<File>) = set(merge(_folders.value, folders))

    private fun read(): List<File> =
        // The first versions knew one folder only.
        (prefs.getString("folders", null) ?: prefs.getString("folder", null)).orEmpty()
            .split('\n').filter(String::isNotEmpty).map(::File)

    companion object {
        fun merge(folders: List<File>, more: List<File>): List<File> =
            more.fold(folders) { all, new -> if (all.any(new::startsWith)) all else all.filterNot { it.startsWith(new) } + new }
    }
}
