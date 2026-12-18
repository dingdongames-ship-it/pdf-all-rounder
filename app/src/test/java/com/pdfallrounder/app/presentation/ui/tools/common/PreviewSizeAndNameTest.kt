package com.pdfallrounder.app.presentation.ui.tools.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewSizeAndNameTest {

    @Test
    fun previewFitsTheLongestSide() {
        assertEquals(834 to 1080, previewSize(612, 792, 1080)) // portrait letter
        assertEquals(1080 to 834, previewSize(792, 612, 1080)) // landscape
    }

    @Test
    fun aVeryTallPageIsCappedToo() {
        // A 1:50 strip: width-based sizing would ask for a 50000 px tall bitmap.
        val (w, h) = previewSize(100, 5000, 1080)
        assertEquals(1080, h)
        assertEquals(21, w)
    }

    @Test
    fun aDegenerateSizeStillGivesOnePixel() {
        assertEquals(1080 to 1, previewSize(100000, 1, 1080))
    }

    @Test
    fun fileNamesLoseCharactersThatAreIllegalOrMakePaths() {
        assertEquals("primary_Download_report.pdf", safeFileName("primary:Download/report.pdf"))
        assertEquals("a_b_c_d_e_f_g_h_i.pdf", safeFileName("a\\b*c?d\"e<f>g|h\u0001i.pdf"))
        assertEquals("_.._x.pdf", safeFileName("/../x.pdf"))
    }

    @Test
    fun aBlankNameFallsBack() {
        assertEquals("document.pdf", safeFileName("   "))
        assertEquals("document.pdf", safeFileName(""))
    }

    @Test
    fun anOrdinaryNameIsKept() {
        assertEquals("Invoice (March).pdf", safeFileName("Invoice (March).pdf"))
    }
}
