package com.pdfallrounder.app.data.tools

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class OutlineWriterTest {

    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    private fun makePdf(pages: Int): File {
        val f = tmp.newFile()
        PDDocument().use { doc ->
            repeat(pages) { doc.addPage(PDPage()) }
            doc.save(f)
        }
        return f
    }

    private fun e(title: String, page: Int, depth: Int) = OutlineEntry(0, title, page, depth)

    private fun plain(l: List<OutlineEntry>) = l.map { Triple(it.title, it.pageIndex, it.depth) }

    @Test fun roundTripKeepsTitlesPagesAndDepth() {
        val input = makePdf(3)
        val output = tmp.newFile()
        val entries = listOf(e("Intro", 0, 0), e("Part", 1, 0), e("Detail", 2, 1))
        OutlineWriter.write(input, output, null, entries)
        assertEquals(plain(entries), plain(readOutline(output, null)))
    }

    @Test fun emptyTitleBecomesUntitled() {
        val input = makePdf(2)
        val output = tmp.newFile()
        OutlineWriter.write(input, output, null, listOf(e("   ", 0, 0)))
        assertEquals("Untitled", readOutline(output, null).single().title)
    }

    @Test fun pageIndexClampedToLastPage() {
        val input = makePdf(2)
        val output = tmp.newFile()
        OutlineWriter.write(input, output, null, listOf(e("Far", 50, 0), e("Neg", -3, 0)))
        assertEquals(listOf(1, 0), readOutline(output, null).map { it.pageIndex })
    }

    @Test fun writeKeepsInputUntouched() {
        val input = makePdf(2)
        val before = input.readBytes()
        OutlineWriter.write(input, tmp.newFile(), null, listOf(e("A", 0, 0)))
        assertArrayEquals(before, input.readBytes())
    }
}
