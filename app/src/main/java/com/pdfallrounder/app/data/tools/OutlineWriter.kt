package com.pdfallrounder.app.data.tools

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PageMode
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import java.io.File

/** Writes a bookmark tree into a copy of a PDF. Requires PDFBoxResourceLoader.init to have run. */
object OutlineWriter {

    /**
     * Saves [input] to [output] with its outline replaced by [entries]. Encryption is dropped from
     * the copy so [PasswordCarrier.reapply] can re-protect it cleanly. [input] is never modified.
     */
    fun write(
        input: File,
        output: File,
        password: String?,
        entries: List<OutlineEntry>,
        untitledTitle: String = "Untitled",
    ) {
        PDDocument.load(input, password ?: "").use { doc ->
            applyOutline(doc, entries, untitledTitle)
            doc.isAllSecurityToBeRemoved = true
            doc.save(output)
        }
    }

    /** Replaces [doc]'s outline with [entries] (pages clamped to the document) and opens it on launch. */
    internal fun applyOutline(doc: PDDocument, entries: List<OutlineEntry>, untitledTitle: String = "Untitled") {
        val lastPage = (doc.numberOfPages - 1).coerceAtLeast(0)
        val outline = PDDocumentOutline()
        // stack[0] is the outline root; stack[d + 1] is the latest item at depth d.
        val stack = ArrayList<PDOutlineNode>().apply { add(outline) }
        for (entry in entries) {
            val depth = entry.depth.coerceIn(0, stack.size - 1)
            while (stack.size > depth + 1) stack.removeAt(stack.size - 1)
            val item = PDOutlineItem().apply {
                title = entry.title.trim().ifEmpty { untitledTitle }
                destination = PDPageFitDestination().apply {
                    page = doc.getPage(entry.pageIndex.coerceIn(0, lastPage))
                }
            }
            stack.last().addLast(item)
            stack.add(item)
        }
        outline.openNode()
        doc.documentCatalog.documentOutline = outline
        doc.documentCatalog.pageMode = PageMode.USE_OUTLINES
    }
}

class EditBookmarksOptions(val entries: List<OutlineEntry>, val untitledTitle: String = "Untitled")

/** Saves an edited bookmark tree into a copy of the PDF. */
object EditBookmarksTool : PdfTool<EditBookmarksOptions> {

    override suspend fun run(input: StagedInput, options: EditBookmarksOptions, ctx: ToolContext): ToolResult {
        ctx.ensureActive()
        val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "bookmarks")
        var pages = 0
        ToolOutputWriter.writeAtomically(target) { tmp ->
            OutlineWriter.write(input.file, tmp, input.password, options.entries, options.untitledTitle)
            pages = PDDocument.load(tmp).use { it.numberOfPages }
        }
        PasswordCarrier.reapply(target, input.password)
        ctx.reportProgress(1f)
        return ToolResult(listOf(target), pages)
    }
}

private const val MAX_OUTLINE_DEPTH = 64

/** Reads a PDF's bookmarks as a flat list in display order (unresolvable destinations become page 0). */
fun readOutline(file: File, password: String?): List<OutlineEntry> {
    PDDocument.load(file, password ?: "").use { doc ->
        val root = doc.documentCatalog.documentOutline ?: return emptyList()
        val out = ArrayList<OutlineEntry>()
        var nextId = 1L

        fun pageOf(item: PDOutlineItem): Int {
            var dest = item.destination ?: (item.action as? PDActionGoTo)?.destination
            if (dest is PDNamedDestination) dest = doc.documentCatalog.findNamedDestinationPage(dest)
            if (dest !is PDPageDestination) return 0
            val page = dest.page
            if (page != null) {
                val idx = doc.pages.indexOf(page)
                if (idx >= 0) return idx
            }
            return dest.pageNumber.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
        }

        // Malformed files can loop through /Next or /First; visit each item once and cap the depth.
        val visited = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())

        fun walk(node: PDOutlineNode, depth: Int) {
            if (depth > MAX_OUTLINE_DEPTH) return
            var item = node.firstChild
            while (item != null) {
                if (!visited.add(item.cosObject)) return
                out.add(OutlineEntry(nextId++, item.title ?: "", pageOf(item), depth))
                walk(item, depth + 1)
                item = item.nextSibling
            }
        }
        walk(root, 0)
        return out
    }
}
