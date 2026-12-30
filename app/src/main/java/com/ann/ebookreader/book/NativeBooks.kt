package com.ann.ebookreader.book

import android.os.ParcelFileDescriptor
import java.io.File
import java.util.function.Predicate

/** Kindle, RAR and 7Z unpacking, implemented in C (see src/main/cpp). Blocking: call from a background thread. */
object NativeBooks {

    init {
        System.loadLibrary("ebooknative")
    }

    /** Returns a code from books.h, 0 on success. */
    fun unpackKindle(file: File, outDir: File): Int = opened(file) { unpackKindle(it, outDir.path) }

    /**
     * Goes through a RAR or 7Z archive. The files that [wants] agrees to, given their names in raw bytes,
     * are written as "0", "1", ... in the order they were asked for.
     */
    fun unpackArchive(file: File, outDir: File, wants: Predicate<ByteArray>): Int =
        opened(file) { unpackArchive(it, outDir.path, wants) }

    private fun opened(file: File, read: (Int) -> Int): Int =
        Phone.open(file).use { input -> ParcelFileDescriptor.dup(input.fd).use { read(it.fd) } }

    /** [fd] stays open. */
    private external fun unpackKindle(fd: Int, outDir: String): Int

    private external fun unpackArchive(fd: Int, outDir: String, wants: Predicate<ByteArray>): Int
}
