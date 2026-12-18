package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CropMathTest {

    private fun assertBox(e: PdfBox, a: PdfBox) {
        assertEquals(e.left, a.left, 0.01f)
        assertEquals(e.bottom, a.bottom, 0.01f)
        assertEquals(e.right, a.right, 0.01f)
        assertEquals(e.top, a.top, 0.01f)
    }

    @Test fun zeroOriginPage() {
        val r = CropMath.cropRect(PdfBox(0f, 0f, 600f, 800f), 0, ViewBox(0.1f, 0.1f, 0.9f, 0.9f))
        assertBox(PdfBox(60f, 80f, 540f, 720f), r)
    }

    @Test fun nonZeroOriginIsOffset() {
        val r = CropMath.cropRect(PdfBox(100f, 50f, 700f, 850f), 0, ViewBox(0.1f, 0.1f, 0.9f, 0.9f))
        assertBox(PdfBox(160f, 130f, 640f, 770f), r)
    }

    @Test fun rotatedPageUsesUnrotatedBoxSize() {
        // 600x800 unrotated, /Rotate 90 -> displayed 800 wide x 600 tall.
        val r = CropMath.cropRect(PdfBox(0f, 0f, 600f, 800f), 90, ViewBox(0f, 0f, 0.5f, 0.5f))
        assertBox(PdfBox(0f, 0f, 300f, 400f), r)
    }

    @Test fun rotatedNonZeroOrigin() {
        val r = CropMath.cropRect(PdfBox(10f, 20f, 610f, 820f), 270, ViewBox(0f, 0f, 0.5f, 0.5f))
        assertBox(PdfBox(310f, 420f, 610f, 820f), r)
    }
}
