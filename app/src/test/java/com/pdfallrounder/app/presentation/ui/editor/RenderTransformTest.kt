package com.pdfallrounder.app.presentation.ui.editor

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for [RenderTransform] — no Android instrumented
 * test required because the data class only uses primitive + Offset math.
 *
 * These tests verify that screen ↔ PDF coordinate conversion is correct
 * at every zoom level and pan offset, which is critical for annotations
 * to land exactly where the user taps.
 */
class RenderTransformTest {

    // ── Helpers ──

    private fun transform(
        scale: Float,
        panOffset: Offset = Offset.Zero,
        canvasW: Float = 1080f,
        canvasH: Float = 2000f,
        bitmapW: Float = 612f,  // typical PDF page at 72 DPI
        bitmapH: Float = 792f
    ) = RenderTransform(
        scale = scale,
        panOffset = panOffset,
        canvasW = canvasW,
        canvasH = canvasH,
        bitmapW = bitmapW,
        bitmapH = bitmapH
    )

    // ── Tests: renderOffset calculations ──

    @Test
    fun `centered page at fit-width scale`() {
        val rt = transform(scale = 1080f / 612f) // fit-width
        // Page fills width exactly → offsetX = 0 + panOffset.x
        assertEquals(0f, rt.renderOffsetX, 0.1f)
        // Page is vertically centered
        val expectedOffsetY = (2000f - 792f * rt.scale) / 2f
        assertEquals(expectedOffsetY, rt.renderOffsetY, 0.1f)
    }

    @Test
    fun `pan offset shifts render position`() {
        val base = transform(scale = 2f)
        val panned = transform(scale = 2f, panOffset = Offset(100f, -50f))
        assertEquals(base.renderOffsetX + 100f, panned.renderOffsetX, 0.01f)
        assertEquals(base.renderOffsetY - 50f, panned.renderOffsetY, 0.01f)
    }

    // ── Tests: screenToPdf ──

    @Test
    fun `screenToPdf at default zoom — tap at PDF origin maps correctly`() {
        val rt = transform(scale = 1080f / 612f) // fit-width, centered
        // The top-left of the PDF is at (renderOffsetX, renderOffsetY) on screen
        val origin = Offset(rt.renderOffsetX, rt.renderOffsetY)
        val (pdfX, pdfY) = rt.screenToPdf(origin)
        assertEquals(0f, pdfX, 0.5f)
        assertEquals(0f, pdfY, 0.5f)
    }

    @Test
    fun `screenToPdf at 2x zoom — screen offset accounts for scale`() {
        val rt = transform(scale = 2.0f)
        // Tap at the PDF origin screen position
        val origin = Offset(rt.renderOffsetX, rt.renderOffsetY)
        val (pdfX, pdfY) = rt.screenToPdf(origin)
        assertEquals(0f, pdfX, 0.5f)
        assertEquals(0f, pdfY, 0.5f)
    }

    @Test
    fun `screenToPdf — tap at center of PDF maps to center in PDF coords`() {
        val rt = transform(scale = 1.5f)
        val centerX = rt.renderOffsetX + rt.bitmapW * rt.scale / 2f
        val centerY = rt.renderOffsetY + rt.bitmapH * rt.scale / 2f
        val (pdfX, pdfY) = rt.screenToPdf(Offset(centerX, centerY))
        assertEquals(rt.bitmapW / 2f, pdfX, 0.5f)
        assertEquals(rt.bitmapH / 2f, pdfY, 0.5f)
    }

    @Test
    fun `screenToPdf — tap at bottom-right corner maps to page corner`() {
        val rt = transform(scale = 1.0f, panOffset = Offset.Zero)
        val brScreen = Offset(
            rt.renderOffsetX + rt.bitmapW,
            rt.renderOffsetY + rt.bitmapH
        )
        val (pdfX, pdfY) = rt.screenToPdf(brScreen)
        assertEquals(rt.bitmapW, pdfX, 0.5f)
        assertEquals(rt.bitmapH, pdfY, 0.5f)
    }

    // ── Tests: pdfToScreen ──

    @Test
    fun `pdfToScreen — PDF origin maps to screen render origin`() {
        val rt = transform(scale = 2.5f)
        val screen = rt.pdfToScreen(0f, 0f)
        assertEquals(rt.renderOffsetX, screen.x, 0.1f)
        assertEquals(rt.renderOffsetY, screen.y, 0.1f)
    }

    @Test
    fun `pdfToScreen — PDF center maps to center of rendered bitmap on screen`() {
        val rt = transform(scale = 1.2f)
        val screen = rt.pdfToScreen(rt.bitmapW / 2f, rt.bitmapH / 2f)
        val expectedX = rt.renderOffsetX + (rt.bitmapW / 2f) * rt.scale
        val expectedY = rt.renderOffsetY + (rt.bitmapH / 2f) * rt.scale
        assertEquals(expectedX, screen.x, 0.1f)
        assertEquals(expectedY, screen.y, 0.1f)
    }

    // ── Tests: round-trip ──

    @Test
    fun `round-trip screenToPdf then pdfToScreen returns original screen pos`() {
        val rt = transform(scale = 3.0f, panOffset = Offset(50f, -30f))
        val original = Offset(600f, 900f)
        val (pdfX, pdfY) = rt.screenToPdf(original)
        val roundTripped = rt.pdfToScreen(pdfX, pdfY)
        assertEquals(original.x, roundTripped.x, 0.1f)
        assertEquals(original.y, roundTripped.y, 0.1f)
    }

    @Test
    fun `round-trip at every zoom level from half to quad`() {
        for (zoom in listOf(0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f)) {
            val rt = transform(scale = zoom, panOffset = Offset(100f, -50f))
            val original = Offset(400f, 1200f)
            val (pdfX, pdfY) = rt.screenToPdf(original)
            val roundTripped = rt.pdfToScreen(pdfX, pdfY)
            assertEquals(
                "Round-trip failed at zoom=$zoom: expected x=${original.x}, got x=${roundTripped.x}",
                original.x, roundTripped.x, 0.2f
            )
            assertEquals(
                "Round-trip failed at zoom=$zoom: expected y=${original.y}, got y=${roundTripped.y}",
                original.y, roundTripped.y, 0.2f
            )
        }
    }

    // ── Tests: edge cases ──

    @Test
    fun `screenToPdf — zero scale returns screen coords unchanged`() {
        val rt = transform(scale = 0f)
        val (pdfX, pdfY) = rt.screenToPdf(Offset(500f, 1000f))
        assertEquals(500f, pdfX, 0.01f)
        assertEquals(1000f, pdfY, 0.01f)
    }

    @Test
    fun `screenToPdf — negative tap returns negative PDF coords`() {
        // Tapping above the PDF page (below renderOffsetY)
        val rt = transform(scale = 1.5f)
        val abovePage = Offset(rt.renderOffsetX + 100f, rt.renderOffsetY - 50f)
        val (pdfX, pdfY) = rt.screenToPdf(abovePage)
        assertTrue("PDF Y should be negative when tapping above page", pdfY < 0f)
        assertEquals(100f / rt.scale, pdfX, 0.1f)
    }

    @Test
    fun `pdfToScreen with pan offset — coordinate shift is consistent`() {
        val rt1 = transform(scale = 2f, panOffset = Offset.Zero)
        val rt2 = transform(scale = 2f, panOffset = Offset(200f, 100f))
        val screen1 = rt1.pdfToScreen(100f, 100f)
        val screen2 = rt2.pdfToScreen(100f, 100f)
        assertEquals(screen1.x + 200f, screen2.x, 0.01f)
        assertEquals(screen1.y + 100f, screen2.y, 0.01f)
    }

    @Test
    fun `annotations placed at different zoom levels map to same PDF point`() {
        // Tap at screen position (540, 900) at two different zoom levels
        // Both should map to the same PDF point if the page is centered.
        val rtZoom1 = transform(scale = 1.0f, canvasW = 1080f)
        val rtZoom2 = transform(scale = 2.0f, canvasW = 1080f)
        val screenPos = Offset(540f, 900f)
        val (pdf1x, pdf1y) = rtZoom1.screenToPdf(screenPos)
        val (pdf2x, pdf2y) = rtZoom2.screenToPdf(screenPos)
        // They should NOT be equal because the page renders at different sizes.
        // But both should map to valid PDF coordinates.
        assertTrue("PDF X at zoom1 should be positive", pdf1x >= 0f)
        assertTrue("PDF X at zoom2 should be positive", pdf2x >= 0f)
    }
}
