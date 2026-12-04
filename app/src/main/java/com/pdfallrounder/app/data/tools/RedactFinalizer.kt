package com.pdfallrounder.app.data.tools

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNull
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.IdentityHashMap

/**
 * The last pass of [RedactTool], done with pdfbox on the PDFium output. It makes sure nothing of a
 * replaced page can be recovered from the file:
 * - Only objects reachable from the trailer are written (pdfbox's full save), so the replaced
 *   page dictionaries, content streams and annotations PDFium keeps as unreferenced objects are gone.
 * - References that still lead to a replaced page or to one of its annotations (a link destination
 *   on another page, a reply comment's /IRT, a radio group's /Kids) are cut, so those objects are
 *   unreachable too.
 * - /Parent, /Prev and /First entries inside kept pages, which PDFium copies with stale object
 *   numbers, are removed (see [scrubStaleLinks]).
 * - The document Info dictionary and the catalog's XMP /Metadata are removed.
 * Requires PDFBoxResourceLoader.init to have run.
 */
object RedactFinalizer {

    private val INFO_KEYS = listOf("Title", "Author", "Subject", "Keywords", "Creator", "Producer")

    private val ANNOT_SUBTYPES = setOf(
        "Text", "Link", "FreeText", "Line", "Square", "Circle", "Polygon", "PolyLine", "Highlight",
        "Underline", "Squiggly", "StrikeOut", "Stamp", "Caret", "Ink", "Popup", "FileAttachment",
        "Sound", "Movie", "Widget", "Screen", "PrinterMark", "TrapNet", "Watermark", "3D", "Redact",
        "Projection", "RichMedia",
    )

    /** Writes [input] to [output] with [outline] (if any), no metadata and no detached objects, then verifies it. */
    fun finish(input: File, output: File, outline: List<OutlineEntry>) {
        PDDocument.load(input).use { doc ->
            scrubStaleLinks(doc)
            if (outline.isNotEmpty()) OutlineWriter.applyOutline(doc, outline)
            stripMetadata(doc)
            dropDetached(doc)
            doc.isAllSecurityToBeRemoved = true
            doc.save(output)
        }
        verify(output)
    }

    private val PREV = COSName.getPDFName("Prev")
    private val FIRST = COSName.getPDFName("First")
    private val POPUP_KEY = COSName.getPDFName("Popup")
    private val IRT = COSName.getPDFName("IRT")

    /**
     * PDFium's page import (CPDF_PageOrganizer::UpdateReference) copies /Parent, /Prev and /First
     * inside every nested dictionary with the SOURCE object number unchanged. In the new document
     * that number can name any object, including a content stream or image of a replaced page that
     * PDFium still writes. So, from each page (never its own /Parent, never into the page tree or
     * other pages), every /Parent, /Prev and /First is removed, except a Popup's /Parent that is an
     * annotation of the same page. /Popup and /IRT are kept only if they lead to an annotation of
     * the same page. The output has no /AcroForm, so a widget's /Parent always goes.
     * @return the number of entries removed.
     */
    internal fun scrubStaleLinks(doc: PDDocument): Int {
        val pages = identitySet()
        for (page in doc.pages) pages.add(page.cosObject)
        var cut = 0
        for (page in doc.pages) {
            val pageDict = page.cosObject
            val annots = identitySet()
            (pageDict.getDictionaryObject(COSName.ANNOTS) as? COSArray)?.let { list ->
                for (i in 0 until list.size()) (resolve(list.get(i)) as? COSDictionary)?.let { annots.add(it) }
            }
            fun leadsToOwnAnnot(d: COSDictionary, key: COSName) = resolve(d.getItem(key)).let { it is COSDictionary && it in annots }

            val visited = identitySet()
            visited.add(pageDict)
            val stack = ArrayDeque<COSBase>()
            for (key in pageDict.keySet().toList()) {
                if (key != COSName.PARENT) resolve(pageDict.getItem(key))?.let { stack.add(it) }
            }
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                if (!visited.add(node)) continue
                when (node) {
                    is COSDictionary -> {
                        // Other pages are scrubbed in their own turn; the page tree is left alone.
                        if (node in pages || node.getCOSName(COSName.TYPE) == COSName.PAGES) continue
                        for (key in node.keySet().toList()) {
                            val keep = when (key) {
                                COSName.PARENT -> node in annots &&
                                    node.getCOSName(COSName.SUBTYPE)?.name == "Popup" &&
                                    leadsToOwnAnnot(node, COSName.PARENT)
                                PREV, FIRST -> false
                                POPUP_KEY, IRT -> leadsToOwnAnnot(node, key)
                                else -> true
                            }
                            if (!keep) {
                                node.removeItem(key)
                                cut++
                            } else {
                                resolve(node.getItem(key))?.let { stack.add(it) }
                            }
                        }
                    }
                    is COSArray -> for (i in 0 until node.size()) resolve(node.get(i))?.let { stack.add(it) }
                }
            }
        }
        return cut
    }

    /** Never call doc.documentInformation here: pdfbox creates an Info dictionary on read. */
    internal fun stripMetadata(doc: PDDocument) {
        doc.document.trailer.removeItem(COSName.INFO)
        doc.documentCatalog.cosObject.removeItem(COSName.METADATA)
    }

    /**
     * Walks everything reachable from the trailer and cuts each reference to a page dictionary
     * that is not in the page tree, or to an annotation that is not in a current page's /Annots.
     * @return the number of references cut.
     */
    internal fun dropDetached(doc: PDDocument): Int {
        val pages = identitySet()
        val annots = identitySet()
        for (page in doc.pages) {
            pages.add(page.cosObject)
            val list = page.cosObject.getDictionaryObject(COSName.ANNOTS) as? COSArray ?: continue
            for (i in 0 until list.size()) {
                (resolve(list.get(i)) as? COSDictionary)?.let { annots.add(it) }
            }
        }

        fun detached(target: COSBase?): Boolean {
            if (target !is COSDictionary) return false
            val type = target.getCOSName(COSName.TYPE)
            if (type == COSName.PAGE) return target !in pages
            val isAnnot = type == COSName.ANNOT ||
                (target.getCOSName(COSName.SUBTYPE)?.name in ANNOT_SUBTYPES && target.containsKey(COSName.RECT))
            return isAnnot && target !in annots
        }

        var cut = 0
        val visited = identitySet()
        val stack = ArrayDeque<COSBase>()
        stack.add(doc.document.trailer)
        while (stack.isNotEmpty()) {
            val node = stack.removeLast()
            if (!visited.add(node)) continue
            when (node) {
                is COSDictionary -> for (key in node.keySet().toList()) {
                    val target = resolve(node.getItem(key))
                    if (detached(target)) {
                        node.removeItem(key)
                        cut++
                    } else if (target != null) {
                        stack.add(target)
                    }
                }
                is COSArray -> for (i in 0 until node.size()) {
                    val target = resolve(node.get(i))
                    if (detached(target)) {
                        node.set(i, COSNull.NULL)
                        cut++
                    } else if (target != null) {
                        stack.add(target)
                    }
                }
            }
        }
        return cut
    }

    /** Fails the run rather than ship a file that still carries document metadata. */
    private fun verify(output: File) {
        PDDocument.load(output).use { doc ->
            val info = doc.document.trailer.getDictionaryObject(COSName.INFO) as? COSDictionary
            if (info != null && INFO_KEYS.any { info.containsKey(COSName.getPDFName(it)) }) {
                throw IOException("Redacted output still has document info")
            }
            if (doc.documentCatalog.cosObject.containsKey(COSName.METADATA)) {
                throw IOException("Redacted output still has XMP metadata")
            }
        }
    }

    private fun resolve(b: COSBase?): COSBase? = if (b is COSObject) b.getObject() else b

    private fun identitySet(): MutableSet<COSBase> = Collections.newSetFromMap(IdentityHashMap())
}
