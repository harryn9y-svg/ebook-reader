package com.ann.ebookreader.ui.home

import android.content.Context
import android.os.Environment
import java.io.File

/** Storage roots of the phone, used to show short folder paths and ignore top-level Download/Documents when grouping. */
object PhoneFiles {

    /** The phone's own storage, then memory cards. */
    fun roots(context: Context): List<File> {
        val cards = context.getExternalFilesDirs(null).filterNotNull()
            .map { File(it.path.substringBefore("/Android/data")) }
        return (listOf(Environment.getExternalStorageDirectory()) + cards).distinct()
    }
}
