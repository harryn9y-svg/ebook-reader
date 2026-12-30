package com.ann.ebookreader.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.net.toUri
import java.io.File

/** Access to all files of the phone, for readers who prefer that to single folders. */
object PhoneFiles {

    fun isAllowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    /** The system screens where access is given and taken back, the most direct one first. For Android 11 and later. */
    private fun settings(context: Context): List<Intent> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:${context.packageName}".toUri()),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            )
        } else {
            emptyList()
        }

    fun openSettings(context: Context) = settings(context).any { runCatching { context.startActivity(it) }.isSuccess }

    /** The phone's own storage, then memory cards. */
    fun roots(context: Context): List<File> {
        val cards = context.getExternalFilesDirs(null).filterNotNull()
            .map { File(it.path.substringBefore("/Android/data")) }
        return (listOf(Environment.getExternalStorageDirectory()) + cards).distinct()
    }
}
