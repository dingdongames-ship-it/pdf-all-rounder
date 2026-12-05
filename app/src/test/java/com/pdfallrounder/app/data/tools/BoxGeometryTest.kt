package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BoxGeometryTest {

    private fun assertBox(e: PdfBox, a: PdfBox) {
        assertEquals(e.left, a.left, 0.01f)
        assertEquals(e.bottom, a.bottom, 0.01f)
        assertEquals(e.right, a.right, 0.01f)
        assertEquals(e.top, a.top, 0.01f)
    }

    @Test fun noRotationFlipsY() {
        val b = BoxGeometry.viewToPdf(ViewBox(0.1f, 0.1f, 0.5f, 0.25f), 600f, 800f, 0)
        assertBox(PdfBox(60f, 600f, 300f, 720f), b)
    }

    // Corrected from the brief: clockwise 90 puts the unrotated bottom-left at displayed top-left.
    @Test fun rotated90BoxMapsToPdfSpace() {
        val b = BoxGeometry.viewToPdf(ViewBox(0f, 0f, 0.5f, 0.5f), 600f, 800f, 90)
        assertBox(PdfBox(0f, 0f, 300f, 400f), b)
    }

    @Test fun rotated270BoxMapsToPdfSpace() {
        val b = BoxGeometry.viewToPdf(ViewBox(0f, 0f, 0.5f, 0.5f), 600f, 800f, 270)
        assertBox(PdfBox(300f, 400f, 600f, 800f), b)
    }

    @Test fun rotated180BoxMapsToPdfSpace() {
        val b = BoxGeometry.viewToPdf(ViewBox(0f, 0f, 0.5f, 0.5f), 600f, 800f, 180)
        assertBox(PdfBox(300f, 0f, 600f, 400f), b)
    }

    @Test fun rotated180And270RoundTrip() {
        val vb = ViewBox(0.1f, 0.2f, 0.6f, 0.5f)
        for (rot in listOf(0, 90, 180, 270)) {
            val (bw, bh) = BoxGeometry.renderSize(600f, 800f, rot, dpi = 72)
            val pdf = BoxGeometry.viewToPdf(vb, 600f, 800f, rot)
            val r = BoxGeometry.pdfToBitmapRect(pdf, 600f, 800f, rot, bw, bh)
            assertEquals("l rot=$rot", vb.left * bw, r.left.toFloat(), 1f)
            assertEquals("t rot=$rot", vb.top * bh, r.top.toFloat(), 1f)
            assertEquals("r rot=$rot", vb.right * bw, r.right.toFloat(), 1f)
            assertEquals("b rot=$rot", vb.bottom * bh, r.bottom.toFloat(), 1f)
        }
    }

    @Test fun renderSizeAt200Dpi() {
        assertEquals(1700 to 2200, BoxGeometry.renderSize(612f, 792f, 0))
    }

    @Test fun renderSizeIsCappedAt4000() {
        val (w, h) = BoxGeometry.renderSize(2384f, 3370f, 0)
        assertEquals(4000, maxOf(w, h))
        assertEquals(2384f / 3370f, w.toFloat() / h, 0.002f)
    }

    @Test fun renderSizeSwapsForRotation() {
        assertEquals(2200 to 1700, BoxGeometry.renderSize(612f, 792f, 90))
    }

    @Test fun contentBoundsFindsInk() {
        val px = IntArray(100 * 100) { 0xFFFFFFFF.toInt() }
        for (y in 30..59) for (x in 20..39) px[y * 100 + x] = 0xFF000000.toInt()
        val v = BoxGeometry.contentBounds(px, 100, 100)!!
        assertEquals(0.18f, v.left, 0.011f)
        assertEquals(0.28f, v.top, 0.011f)
        assertEquals(0.42f, v.right, 0.011f)
        assertEquals(0.62f, v.bottom, 0.011f)
    }

    @Test fun contentBoundsNullWhenWhite() {
        assertNull(BoxGeometry.contentBounds(IntArray(100) { 0xFFFFFFFF.toInt() }, 10, 10))
    }
}
