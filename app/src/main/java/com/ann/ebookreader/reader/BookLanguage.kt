package com.ann.ebookreader.reader

import com.ann.ebookreader.book.TextBook
import java.io.Reader
import java.util.Locale

/** Decides which language a book is read aloud in. */
object BookLanguage {

    private const val VIETNAMESE = "ăđĩũơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ"
    private val tag = Regex("<[^>]*>")
    private const val ENOUGH = 64 * 1024

    /**
     * The text itself counts more than what the file says: converters often mark Vietnamese books as
     * English, and an English voice cannot read them.
     */
    fun of(book: TextBook): Locale = known(book) ?: Locale.ENGLISH

    /** Null when neither the text nor the file tells. */
    fun known(book: TextBook): Locale? {
        val sample = StringBuilder()
        for (chapter in book.chapters.drop(book.chapters.size / 4)) {
            book.files.open(chapter.path)?.use { sample.append(it.reader().readText(ENOUGH).replace(tag, "")) }
            if (sample.length > 4000) break
        }
        return if (isVietnamese(sample)) Locale.forLanguageTag("vi") else declared(book.language)
    }

    /** The first [most] letters: one file may hold a whole book. */
    private fun Reader.readText(most: Int): String {
        val letters = CharArray(most)
        var size = 0
        while (size < most) size += read(letters, size, most - size).takeIf { it > 0 } ?: break
        return String(letters, 0, size)
    }

    /**
     * The language to pronounce a few words in: that of the [book] they are from, unless the words
     * themselves show another one, like an English name in a Vietnamese book.
     */
    fun ofWords(words: String, book: Locale): Locale {
        val scripts = words.filter(Char::isLetter).map { Character.UnicodeScript.of(it.code) }.toSet()
        val code = when {
            Character.UnicodeScript.HIRAGANA in scripts || Character.UnicodeScript.KATAKANA in scripts -> "ja"
            Character.UnicodeScript.HANGUL in scripts -> "ko"
            Character.UnicodeScript.HAN in scripts -> if (book.language in setOf("ja", "zh")) return book else "zh"
            isVietnamese(words) -> "vi"
            book.language == "vi" && !couldBeVietnamese(words) -> "en"
            else -> return book
        }
        return Locale.forLanguageTag(code)
    }

    /** Vietnamese is written in syllables of up to seven letters and does without f, j, w and z. */
    private fun couldBeVietnamese(words: String) =
        words.lowercase().split(Regex("\\P{L}+")).all { word -> word.length <= 7 && word.none { it in "fjwz" } }

    fun isVietnamese(text: CharSequence): Boolean {
        val letters = text.count(Char::isLetter)
        return letters > 0 && text.count { it.lowercaseChar() in VIETNAMESE } > letters / 25
    }

    /** "vi", "vi-VN", "vi_VN" and the three-letter "vie" all mean the same. */
    fun declared(language: String?): Locale? {
        val code = language.orEmpty().trim().split('-', '_').first().lowercase()
        if (code.isEmpty() || code == "und") return null
        if (code.length == 2) return Locale.forLanguageTag(code)
        return Locale.getISOLanguages().map(Locale::forLanguageTag)
            .firstOrNull { runCatching { it.isO3Language }.getOrNull() == code }
    }
}
