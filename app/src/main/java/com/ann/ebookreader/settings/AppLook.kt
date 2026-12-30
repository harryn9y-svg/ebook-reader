package com.ann.ebookreader.settings

/** The themes of the app: colors, shapes and fonts of everything around the page of a book. */
enum class AppLook(
    /** By day or by night, as long as the reader has not chosen. */
    val startsDark: Boolean,
) {
    SOFT(false),
    LAMP(true),
    WOOD(false),
}
