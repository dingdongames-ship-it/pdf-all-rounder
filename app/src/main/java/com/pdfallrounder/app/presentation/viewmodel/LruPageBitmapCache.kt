package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import java.util.LinkedHashMap

/**
 * Shared synchronized LRU page-bitmap cache (spec 003 — preload contract).
 *
 * Single source of truth for full-res page bitmaps used by both
 * [PDFReaderViewModel] and [PDFEditorViewModel]. Guarantees:
 *
 *  - **I3** — the prepared set never exceeds [capacity] regardless of document
 *    length: the eldest (least-recently-used) entry is recycled on insert.
 *  - **I4** — the currently displayed frame is never recycled: mark it with
 *    [markDisplayed] immediately after publishing it to the UI state, and both
 *    the eviction path and the duplicate-put path skip it.
 *  - **I2** — a duplicate render of the same page (render vs. preloader race)
 *    keeps only one result and recycles the loser instead of leaking pixels.
 *
 * All map access is serialized on the internal map instance so the render
 * coroutine, the preloader coroutine and the UI thread can share it safely.
 */
class LruPageBitmapCache(private val capacity: Int = 5) {

    private val map = object : LinkedHashMap<Int, Bitmap>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean {
            if (size > capacity) {
                recycle(eldest.value)
                return true
            }
            return false
        }
    }

    @Volatile
    private var displayed: Bitmap? = null

    /** Bitmap currently drawn by Compose — must never be recycled by this cache. */
    fun markDisplayed(bitmap: Bitmap?) {
        displayed = bitmap
    }

    fun get(page: Int): Bitmap? = synchronized(map) { map[page] }

    fun contains(page: Int): Boolean = synchronized(map) { map.containsKey(page) }

    /**
     * Insert [bitmap] for [page], recycling any previous result for the same
     * page (the loser of a render race) unless it is the displayed frame.
     *
     * When [display] is true the bitmap is atomically marked as the displayed
     * frame *inside* the lock, closing the window where a stale preloader put
     * could recycle the very frame about to be published to the UI.
     */
    fun put(page: Int, bitmap: Bitmap, display: Boolean = false) {
        synchronized(map) {
            val replaced = map.put(page, bitmap)
            // A concurrent renderer may have put the same page first — recycle
            // the loser unless it is the frame currently on screen.
            if (replaced != null && replaced !== bitmap) {
                recycle(replaced)
            }
            if (display) {
                displayed = bitmap
            }
        }
    }

    fun clear() {
        synchronized(map) {
            map.values.forEach { recycle(it) }
            map.clear()
            displayed = null
        }
    }

    val size: Int
        get() = synchronized(map) { map.size }

    private fun recycle(bitmap: Bitmap) {
        if (bitmap !== displayed && !bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}
