package com.ann.ebookreader

import android.app.ActivityManager
import android.content.Context
import java.util.concurrent.CopyOnWriteArraySet

/** How much memory pages may take. Phones with little of it get less, so Android does not have to close the app. */
class DeviceMemory(context: Context) {

    private val manager = context.getSystemService(ActivityManager::class.java)
    private val total = ActivityManager.MemoryInfo().also(manager::getMemoryInfo).totalMem

    /** Phones sold with 3 GB or less. */
    val isSmall: Boolean = manager.isLowRamDevice || total < SMALL

    /** For the drawn pages of a PDF or comic that are kept. */
    val pageCacheBytes: Int get() = (if (isSmall) 24 else if (total < MIDDLE) 40 else 64) * 1024 * 1024

    /** For one page of a PDF, also when it is enlarged. */
    val mostPixels: Long get() = if (isSmall) 6_000_000L else 12_000_000L

    private companion object {
        const val SMALL = 3_200_000_000L

        /** Phones sold with 4 or 6 GB, as cheap ones are. */
        const val MIDDLE = 6_400_000_000L
    }
}

/** Those who hold memory that can be had again at any time, asked to let go of it when the app leaves the screen. */
object MemoryPressure {

    private val holders = CopyOnWriteArraySet<() -> Unit>()

    fun add(release: () -> Unit) {
        holders += release
    }

    fun remove(release: () -> Unit) {
        holders -= release
    }

    fun release() = holders.forEach { it() }
}
