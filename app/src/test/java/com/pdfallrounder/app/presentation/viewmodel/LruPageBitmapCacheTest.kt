package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class LruPageBitmapCacheTest {

    private fun bitmap(seed: Int): Bitmap =
        Bitmap.createBitmap(intArrayOf(seed), 1, 1, Bitmap.Config.ARGB_8888)

    @Test
    fun `evicts eldest beyond capacity and recycles it`() {
        val cache = LruPageBitmapCache(capacity = 2)
        val a = bitmap(1)
        val b = bitmap(2)
        val c = bitmap(3)
        cache.put(0, a)
        cache.put(1, b)
        cache.put(2, c)

        assertEquals(2, cache.size)
        assertTrue(a.isRecycled) // eldest evicted + recycled
        assertFalse(b.isRecycled)
        assertFalse(c.isRecycled)
        assertNull(cache.get(0))
    }

    @Test
    fun `duplicate put keeps one result and recycles the loser`() {
        val cache = LruPageBitmapCache(capacity = 5)
        val first = bitmap(1)
        val second = bitmap(2)
        cache.put(0, first)
        cache.put(0, second)

        assertEquals(1, cache.size)
        assertTrue(first.isRecycled) // loser recycled
        assertFalse(second.isRecycled)
    }

    @Test
    fun `displayed bitmap is never recycled on eviction or duplicate put`() {
        val cache = LruPageBitmapCache(capacity = 2)
        val shown = bitmap(1)
        val other = bitmap(2)
        cache.put(0, shown)
        cache.markDisplayed(shown)

        cache.put(1, other)
        cache.put(2, bitmap(3)) // would evict page 0 (displayed)
        assertFalse(shown.isRecycled)

        val duplicate = bitmap(4)
        cache.put(0, duplicate) // duplicate-put path also protects the frame
        assertFalse(shown.isRecycled)
    }

    @Test
    fun `displayed put survives a later stale duplicate put`() {
        val cache = LruPageBitmapCache(capacity = 5)
        val shown = bitmap(1)
        val duplicate = bitmap(2)
        cache.put(0, shown, display = true) // renderCurrentPage publishes the frame
        cache.put(0, duplicate) // stale preloader finishing late for the same page

        assertFalse(shown.isRecycled) // atomic display-mark protects the frame
        assertFalse(duplicate.isRecycled)
    }

    @Test
    fun `access refreshes recency so a viewed page is not the eldest`() {
        val cache = LruPageBitmapCache(capacity = 2)
        val a = bitmap(1)
        val b = bitmap(2)
        val c = bitmap(3)
        cache.put(0, a)
        cache.put(1, b)
        cache.get(0) // refresh recency of page 0
        cache.put(2, c) // evicts page 1, not page 0

        assertFalse(a.isRecycled)
        assertTrue(b.isRecycled)
    }

    @Test
    fun `clear recycles everything`() {
        val cache = LruPageBitmapCache(capacity = 5)
        val a = bitmap(1)
        val b = bitmap(2)
        cache.put(0, a)
        cache.put(1, b)
        cache.clear()

        assertEquals(0, cache.size)
        assertTrue(a.isRecycled)
        assertTrue(b.isRecycled)
    }

    @Test
    fun `concurrent access keeps cache bounded and consistent`() {
        val cache = LruPageBitmapCache(capacity = 5)
        val threads = (0 until 8).map { t ->
            Thread {
                repeat(200) { i ->
                    val page = (t * 200 + i) % 50
                    cache.put(page, bitmap(page))
                    cache.get(page)
                    cache.contains(page)
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        assertTrue(cache.size <= 5)
    }
}
