package com.pdfallrounder.app.data.tools

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDDestinationNameTreeNode
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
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

    @Test fun encryptedInputRoundTrips() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            repeat(3) { doc.addPage(PDPage()) }
            val policy = StandardProtectionPolicy("pw", "pw", AccessPermission()).apply { encryptionKeyLength = 256 }
            doc.protect(policy)
            doc.save(input)
        }
        val output = tmp.newFile()
        val entries = listOf(e("One", 2, 0), e("Sub", 1, 1))
        OutlineWriter.write(input, output, "pw", entries)
        assertEquals(plain(entries), plain(readOutline(output, null)))
    }

    @Test fun existingOutlineIsReplaced() {
        val input = makePdf(3)
        val mid = tmp.newFile()
        OutlineWriter.write(input, mid, null, listOf(e("Old1", 0, 0), e("Old2", 1, 0)))
        val output = tmp.newFile()
        OutlineWriter.write(mid, output, null, listOf(e("New", 2, 0)))
        assertEquals(listOf(Triple("New", 2, 0)), plain(readOutline(output, null)))
    }

    @Test fun depthJumpAndDeepNesting() {
        val input = makePdf(3)
        val output = tmp.newFile()
        // 0 -> 2 jump is clamped to depth 1 (no gaps in the tree); a proper chain keeps its depth.
        val jump = listOf(e("A", 0, 0), e("Jump", 1, 2))
        OutlineWriter.write(input, output, null, jump)
        assertEquals(listOf(Triple("A", 0, 0), Triple("Jump", 1, 1)), plain(readOutline(output, null)))
        val chain = (0..9).map { e("L$it", it % 3, it) }
        OutlineWriter.write(input, output, null, chain)
        assertEquals(plain(chain), plain(readOutline(output, null)))
    }

    @Test fun namedDestinationsAreResolved() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            repeat(3) { doc.addPage(PDPage()) }
            val dests = PDDestinationNameTreeNode()
            val dest = PDPageFitDestination().apply { page = doc.getPage(2) }
            dests.names = mapOf("chap3" to dest)
            val names = PDDocumentNameDictionary(doc.documentCatalog).apply { this.dests = dests }
            doc.documentCatalog.names = names
            val outline = PDDocumentOutline()
            outline.addLast(PDOutlineItem().apply {
                title = "Named"
                destination = PDNamedDestination("chap3")
            })
            outline.addLast(PDOutlineItem().apply {
                title = "ViaAction"
                action = PDActionGoTo().apply { destination = PDNamedDestination("chap3") }
            })
            doc.documentCatalog.documentOutline = outline
            doc.save(input)
        }
        assertEquals(listOf(2, 2), readOutline(input, null).map { it.pageIndex })
    }

    @Test fun cyclicOutlineTerminates() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            doc.addPage(PDPage())
            val outline = PDDocumentOutline()
            val a = PDOutlineItem().apply { title = "A" }
            outline.addLast(a)
            // A's next sibling is itself.
            a.cosObject.setItem(COSName.NEXT, a.cosObject)
            doc.documentCatalog.documentOutline = outline
            doc.save(input)
        }
        assertEquals(listOf("A"), readOutline(input, null).map { it.title })
    }

    @Test fun writeKeepsInputUntouched() {
        val input = makePdf(2)
        val before = input.readBytes()
        OutlineWriter.write(input, tmp.newFile(), null, listOf(e("A", 0, 0)))
        assertArrayEquals(before, input.readBytes())
    }
}
