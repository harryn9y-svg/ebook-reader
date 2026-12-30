package com.ann.ebookreader.book

/** Recognises the lines that begin a chapter in a text that does not mark them. */
internal object ChapterLines {

    const val PART = 0
    const val CHAPTER = 1

    private const val LONGEST = 120
    private const val NUMBER_WORD = "một|hai|ba|bốn|tư|năm|sáu|bảy|bẩy|tám|chín|mười|mươi|mốt|lăm|trăm|linh|lẻ|nhất|nhì|cuối|" +
        "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty"
    private val line = Regex(
        "^(chương|chapter|hồi|quyển|phần|tập|part|book|volume)\\s+(?:thứ\\s+)?" +
            "(?:(\\d{1,5}|[ivxlc]{1,8})|(?:$NUMBER_WORD)(?:[\\s\\-]+(?:$NUMBER_WORD))*)(?![\\p{L}\\p{N}])\\s*([.:|)\\]\\-–—]*)\\s*(.*)$",
        RegexOption.IGNORE_CASE,
    )
    private val alone = setOf(
        "lời nói đầu", "lời mở đầu", "lời giới thiệu", "lời tựa", "lời bạt", "lời kết", "mở đầu", "vĩ thanh", "ngoại truyện", "phiên ngoại",
        "prologue", "epilogue", "introduction", "preface", "foreword",
    )

    /** [PART] or [CHAPTER], or null for any other line. */
    fun rank(text: String): Int? {
        if (text.isEmpty() || text.length > LONGEST) return null
        if (text.lowercase().trimEnd('.', ':') in alone) return CHAPTER
        val match = line.find(text) ?: return null
        val (kind, digits, sign, rest) = match.destructured
        val isChapter = kind.lowercase().let { it == "chương" || it == "chapter" }
        if (rest.isNotEmpty() && sign.isEmpty()) {
            // Could be a sentence: "Hồi hai mươi tuổi, ...", "Phần 2 của cuốn sách kể về ...".
            val isSentence = rest.last() in ".,;" && !rest.endsWith("...")
            if (rest[0] in ",;" || isSentence) return null
            if ((digits.isEmpty() || !isChapter) && !rest.first { !it.isWhitespace() }.isTitleStart()) return null
        }
        return if (isChapter || kind.lowercase() == "hồi") CHAPTER else PART
    }

    private fun Char.isTitleStart() = isUpperCase() || !isLetterOrDigit()
}
