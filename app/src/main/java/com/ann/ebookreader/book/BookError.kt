package com.ann.ebookreader.book

enum class BookError {
    DRM,
    KFX,
    ENCRYPTED_ARCHIVE,
    CORRUPT,
    UNSUPPORTED,
    EMPTY,
    IO,
    MISSING,

    /** The reader took back the access to the folder it lies in. */
    CLOSED,
}

class BookException(val error: BookError, cause: Throwable? = null) : Exception(error.name, cause)
