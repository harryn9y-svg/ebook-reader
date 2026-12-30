package com.ann.ebookreader.translate

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Hands text to Google Translate, which is not part of this app. */
object GoogleTranslate {

    private const val APP = "com.google.android.apps.translate"

    /**
     * The app of Google Translate shows the translation over the book, or else its page opens in the browser.
     * False when the phone has neither. [context] is the screen being read.
     */
    fun open(context: Context, text: String, target: String): Boolean {
        val app = Intent(Intent.ACTION_PROCESS_TEXT)
            .setPackage(APP)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        return context.start(app) || context.start(Intent(Intent.ACTION_VIEW, page(text, target)))
    }

    private fun page(text: String, target: String): Uri = Uri.Builder().scheme("https").authority("translate.google.com").path("/")
        .appendQueryParameter("sl", "auto")
        .appendQueryParameter("tl", target)
        .appendQueryParameter("op", "translate")
        .appendQueryParameter("text", text)
        .build()

    private fun Context.start(intent: Intent) = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
