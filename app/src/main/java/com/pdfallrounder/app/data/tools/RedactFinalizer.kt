package com.pdfallrounder.app.data.tools

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNull
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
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
 * - Every page gets its own /Resources holding only what its content draws, and so does every
 *   Form XObject, pattern, Type 3 font and annotation appearance it uses (see [pruneResources]).
 *   A dictionary shared between pages can therefore no longer keep an image that was drawn
 *   only on a replaced page.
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
            pruneResources(doc)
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
                // The page dictionary itself gets stale /Prev and /First copied onto it as well.
                if (key == PREV || key == FIRST) {
                    pageDict.removeItem(key)
                    cut++
                } else if (key != COSName.PARENT) {
                    resolve(pageDict.getItem(key))?.let { stack.add(it) }
                }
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

    private val PATTERN_TYPE = COSName.getPDFName("PatternType")
    private val CHAR_PROCS = COSName.getPDFName("CharProcs")
    private val TYPE3 = COSName.getPDFName("Type3")

    /** Resource names a content stream uses, by the operator that uses them. */
    private class UsedNames {
        val xobject = HashSet<COSName>()
        val font = HashSet<COSName>()
        val extGState = HashSet<COSName>()
        val pattern = HashSet<COSName>()
        val shading = HashSet<COSName>()

        fun addAll(other: UsedNames) {
            xobject += other.xobject
            font += other.font
            extGState += other.extGState
            pattern += other.pattern
            shading += other.shading
        }

        /** The names used from resource category [key], or null for a category that is copied whole. */
        fun forCategory(key: COSName): Set<COSName>? = when (key) {
            COSName.XOBJECT -> xobject
            COSName.FONT -> font
            COSName.EXT_G_STATE -> extGState
            COSName.PATTERN -> pattern
            COSName.SHADING -> shading
            else -> null
        }
    }

    /**
     * PDFium's page import copies a /Resources dictionary that several source pages share (one
     * object, or inherited from /Pages) once, and every copied page keeps pointing at it. So an
     * image drawn only on a page that was replaced by a picture would still be reachable from the
     * kept pages and be saved. Each page therefore gets a fresh /Resources that keeps, per
     * category, only the names its content uses (XObject by Do, Font by Tf, ExtGState by gs,
     * Pattern by scn/SCN, Shading by sh; other categories are copied as they are). Form XObjects,
     * tiling patterns, Type 3 fonts, soft-mask groups and annotation appearances that are kept get
     * the same treatment against their own content. /Resources is then removed from the page tree.
     * Pruning every page, the picture pages included, is safe: only unused names are dropped.
     * @throws IOException if a content stream can't be parsed; better to fail than to leak.
     */
    internal fun pruneResources(doc: PDDocument) {
        val done = identitySet()
        for (page in doc.pages) {
            val dict = page.cosObject
            // PDPage.resources follows /Resources inherited from the page tree.
            val inherited = page.resources?.cosObject
            val used = UsedNames()
            for (stream in contentStreams(dict.getDictionaryObject(COSName.CONTENTS))) used.addAll(namesUsed(stream))
            dict.setItem(COSName.RESOURCES, prunedCopy(inherited, used, done))

            val annots = dict.getDictionaryObject(COSName.ANNOTS) as? COSArray ?: continue
            for (i in 0 until annots.size()) {
                val annot = resolve(annots.get(i)) as? COSDictionary ?: continue
                val ap = annot.getDictionaryObject(COSName.AP) as? COSDictionary ?: continue
                for (key in ap.keySet().toList()) {
                    when (val v = resolve(ap.getItem(key))) {
                        is COSStream -> pruneOwnResources(v, done)
                        is COSDictionary -> for (state in v.keySet().toList()) {
                            (resolve(v.getItem(state)) as? COSStream)?.let { pruneOwnResources(it, done) }
                        }
                    }
                }
            }
        }
        removeInheritedResources(doc.documentCatalog.cosObject.getDictionaryObject(COSName.PAGES), identitySet())
    }

    private fun removeInheritedResources(node: COSBase?, seen: MutableSet<COSBase>) {
        val dict = resolve(node) as? COSDictionary ?: return
        if (!seen.add(dict) || dict.getCOSName(COSName.TYPE) == COSName.PAGE) return
        dict.removeItem(COSName.RESOURCES)
        val kids = dict.getDictionaryObject(COSName.KIDS) as? COSArray ?: return
        for (i in 0 until kids.size()) removeInheritedResources(kids.get(i), seen)
    }

    private fun contentStreams(contents: COSBase?): List<COSStream> = when (val c = resolve(contents)) {
        is COSStream -> listOf(c)
        is COSArray -> (0 until c.size()).mapNotNull { resolve(c.get(it)) as? COSStream }
        else -> emptyList()
    }

    /** Gives [stream] (a form, tiling pattern or appearance) its own /Resources, pruned to its content. */
    private fun pruneOwnResources(stream: COSStream, done: MutableSet<COSBase>) {
        if (!done.add(stream)) return
        val own = stream.getDictionaryObject(COSName.RESOURCES) as? COSDictionary ?: return
        stream.setItem(COSName.RESOURCES, prunedCopy(own, namesUsed(stream), done))
    }

    /** A Type 3 font draws its glyphs with content streams that use the font's own resources. */
    private fun pruneType3(font: COSDictionary, done: MutableSet<COSBase>) {
        if (!done.add(font)) return
        val own = font.getDictionaryObject(COSName.RESOURCES) as? COSDictionary ?: return
        font.setItem(COSName.RESOURCES, prunedCopy(own, type3Used(font), done))
    }

    private fun type3Used(font: COSDictionary): UsedNames {
        val used = UsedNames()
        val procs = font.getDictionaryObject(CHAR_PROCS) as? COSDictionary ?: return used
        for (key in procs.keySet()) (resolve(procs.getItem(key)) as? COSStream)?.let { used.addAll(namesUsed(it)) }
        return used
    }

    /**
     * A new resources dictionary with only the [used] names of [src]. A kept form, tiling pattern
     * or Type 3 font with no /Resources of its own draws with these resources, so its names are
     * added to [used] first.
     */
    private fun prunedCopy(src: COSDictionary?, used: UsedNames, done: MutableSet<COSBase>): COSDictionary {
        val out = COSDictionary()
        if (src == null) return out
        inheritNamesOfResourcelessChildren(src, used)
        for (key in src.keySet()) {
            val keep = used.forCategory(key)
            if (keep == null) {
                out.setItem(key, src.getItem(key))
                continue
            }
            val category = src.getDictionaryObject(key) as? COSDictionary ?: continue
            val copy = COSDictionary()
            for (name in category.keySet()) {
                if (name !in keep) continue
                val ref = category.getItem(name)
                copy.setItem(name, ref)
                pruneChild(key, resolve(ref), done)
            }
            out.setItem(key, copy)
        }
        return out
    }

    private fun pruneChild(category: COSName, child: COSBase?, done: MutableSet<COSBase>) {
        when (category) {
            COSName.XOBJECT -> if (child is COSStream && child.getCOSName(COSName.SUBTYPE) == COSName.FORM) {
                pruneOwnResources(child, done)
            }
            COSName.PATTERN -> if (child is COSStream && child.getInt(PATTERN_TYPE) == 1) pruneOwnResources(child, done)
            COSName.FONT -> if (child is COSDictionary && child.getCOSName(COSName.SUBTYPE) == TYPE3) pruneType3(child, done)
            COSName.EXT_G_STATE -> {
                val smask = (child as? COSDictionary)?.getDictionaryObject(COSName.SMASK) as? COSDictionary
                (smask?.getDictionaryObject(COSName.G) as? COSStream)?.let { pruneOwnResources(it, done) }
            }
        }
    }

    private fun inheritNamesOfResourcelessChildren(src: COSDictionary, used: UsedNames) {
        val seen = identitySet()
        var grew = true
        while (grew) {
            grew = false
            val more = UsedNames()
            val xobjects = src.getDictionaryObject(COSName.XOBJECT) as? COSDictionary
            for (name in used.xobject.toList()) {
                val x = resolve(xobjects?.getItem(name)) as? COSStream ?: continue
                if (x.getCOSName(COSName.SUBTYPE) == COSName.FORM && !x.containsKey(COSName.RESOURCES) && seen.add(x)) {
                    more.addAll(namesUsed(x))
                }
            }
            val patterns = src.getDictionaryObject(COSName.PATTERN) as? COSDictionary
            for (name in used.pattern.toList()) {
                val pat = resolve(patterns?.getItem(name)) as? COSStream ?: continue
                if (pat.getInt(PATTERN_TYPE) == 1 && !pat.containsKey(COSName.RESOURCES) && seen.add(pat)) {
                    more.addAll(namesUsed(pat))
                }
            }
            val fonts = src.getDictionaryObject(COSName.FONT) as? COSDictionary
            for (name in used.font.toList()) {
                val f = resolve(fonts?.getItem(name)) as? COSDictionary ?: continue
                if (f.getCOSName(COSName.SUBTYPE) == TYPE3 && !f.containsKey(COSName.RESOURCES) && seen.add(f)) {
                    more.addAll(type3Used(f))
                }
            }
            val before = used.xobject.size + used.font.size + used.extGState.size + used.pattern.size + used.shading.size
            used.addAll(more)
            grew = used.xobject.size + used.font.size + used.extGState.size + used.pattern.size + used.shading.size > before
        }
    }

    /** The resource names [stream]'s content uses. */
    private fun namesUsed(stream: COSStream): UsedNames {
        val bytes = stream.createInputStream().use { it.readBytes() }
        val used = UsedNames()
        val parser = PDFStreamParser(bytes)
        val operands = ArrayList<Any>()
        while (true) {
            val token = parser.parseNextToken() ?: break
            if (token !is Operator) {
                operands.add(token)
                continue
            }
            val names = operands.filterIsInstance<COSName>()
            when (token.name) {
                "Do" -> names.lastOrNull()?.let { used.xobject += it }
                "Tf" -> names.firstOrNull()?.let { used.font += it }
                "gs" -> names.lastOrNull()?.let { used.extGState += it }
                "sh" -> names.lastOrNull()?.let { used.shading += it }
                "scn", "SCN" -> names.lastOrNull()?.let { used.pattern += it }
            }
            operands.clear()
        }
        return used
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
