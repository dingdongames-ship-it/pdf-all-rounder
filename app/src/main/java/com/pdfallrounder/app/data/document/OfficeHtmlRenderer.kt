package com.pdfallrounder.app.data.document

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.TreeMap
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Converts Office / text documents into a self-contained HTML page that looks like the
 * document does in Microsoft Office, for display in a full-screen WebView.
 *
 *  - DOCX: page layout (page size + margins), headers/footers, fonts, sizes, bold/italic/
 *    underline/strike, colours, highlights, alignment, spacing, indents, numbered and
 *    bulleted lists, tables (column widths, merged cells, shading, borders), embedded images,
 *    text boxes and page breaks.
 *  - XLSX: a real spreadsheet grid — column letters, row numbers, gridlines, column widths,
 *    row heights, merged cells, fonts, fills, borders, alignment, number/date/percent formats,
 *    text overflow into empty neighbours, and Excel-style sheet tabs.
 *  - PPTX: one slide per card, with positioned text boxes, pictures, fills and tables.
 *  - CSV/TSV: rendered with the same spreadsheet grid.
 *  - TXT/MD/LOG/RTF: shown on a paper page.
 *  - Legacy binary DOC/XLS/PPT: text-only (no formatting is recoverable without a full
 *    OLE2 parser); a banner explains this.
 *
 * Pure JVM code (XmlPullParser + zip), safe to unit test. Call off the main thread.
 */
object OfficeHtmlRenderer {

    enum class Kind { PAGED, SPREADSHEET, SLIDES, TEXT }

    data class Result(val htmlFile: File, val kind: Kind, val sheetNames: List<String> = emptyList())

    private const val MAX_ROWS = 5000
    private const val MAX_COLS = 200
    private const val MAX_CELLS = 250_000

    /** Render [source] into [outDir]/index.html (+ extracted media). Null = unsupported/failed. */
    fun render(source: File, outDir: File): Result? {
        outDir.mkdirs()
        val ext = source.extension.lowercase()
        val (html, kind, sheets) = when (ext) {
            "docx" -> Triple(DocxRenderer(source, outDir).render(), Kind.PAGED, emptyList())
            "xlsx" -> XlsxRenderer(source).render().let { Triple(it.first, Kind.SPREADSHEET, it.second) }
            "pptx" -> Triple(PptxRenderer(source, outDir).render(), Kind.SLIDES, emptyList())
            "csv", "tsv" -> Triple(renderCsv(source), Kind.SPREADSHEET, listOf(source.nameWithoutExtension))
            "txt", "log", "md" -> Triple(renderText(readTextFile(source), source.name, null), Kind.TEXT, emptyList())
            "rtf" -> Triple(renderText(stripRtf(readTextFile(source)), source.name, null), Kind.TEXT, emptyList())
            "doc", "xls", "ppt" -> {
                val text = OfficeTextExtractor.extractText(source) ?: return null
                Triple(
                    renderText(
                        text, source.name,
                        "This is an older Microsoft Office file (.$ext). Only its text can be shown. " +
                            "Save it as .${ext}x in Office to see full formatting."
                    ),
                    Kind.TEXT, emptyList()
                )
            }
            else -> return null
        }
        val file = File(outDir, "index.html")
        file.writeText(html, Charsets.UTF_8)
        return Result(file, kind, sheets)
    }

    // ───────────────────────────── Shared helpers ─────────────────────────────

    internal fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (ch in s) when (ch) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            else -> sb.append(ch)
        }
        return sb.toString()
    }

    private fun cssFont(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val serif = Regex("(?i)times|cambria|georgia|garamond|serif|book|palatino|constantia").containsMatchIn(name)
        val mono = Regex("(?i)courier|consol|mono").containsMatchIn(name)
        val generic = when { mono -> "monospace"; serif -> "serif"; else -> "sans-serif" }
        val alias = when (name.lowercase()) {
            "calibri" -> ",'Carlito'"
            "cambria" -> ",'Caladea'"
            "arial" -> ",'Liberation Sans','Roboto'"
            "times new roman" -> ",'Liberation Serif','Noto Serif'"
            else -> ""
        }
        return "'${name.replace("'", "")}'$alias,$generic"
    }

    private fun hexColor(v: String?): String? {
        if (v.isNullOrBlank() || v.equals("auto", true)) return null
        val h = v.trim().removePrefix("#")
        return when (h.length) {
            6 -> "#$h"
            8 -> "#${h.substring(2)}" // ARGB
            else -> null
        }
    }

    private fun readTextFile(file: File): String {
        val bytes = file.readBytes()
        return when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }
    }

    private fun stripRtf(rtf: String): String {
        if (!rtf.trimStart().startsWith("{\\rtf")) return rtf
        var s = rtf
        // Drop destination groups such as {\*\generator ...}, font and colour tables.
        s = s.replace(Regex("\\{\\\\\\*[^{}]*\\}"), "")
        s = s.replace(Regex("\\{\\\\(fonttbl|colortbl|stylesheet|info)[^{}]*(\\{[^{}]*\\}[^{}]*)*\\}"), "")
        s = s.replace(Regex("\\\\par[d]?\\s?"), "\n")
        s = s.replace(Regex("\\\\line\\s?"), "\n")
        s = s.replace(Regex("\\\\tab\\s?"), "\t")
        s = s.replace(Regex("\\\\'([0-9a-fA-F]{2})")) { it.groupValues[1].toInt(16).toChar().toString() }
        s = s.replace(Regex("\\\\u(-?\\d+)\\??")) {
            val c = it.groupValues[1].toInt().let { v -> if (v < 0) v + 65536 else v }
            c.toChar().toString()
        }
        s = s.replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
        s = s.replace("{", "").replace("}", "").replace("\\\\", "\\")
        return s.trim()
    }

    private const val BASE_CSS = """
*{box-sizing:border-box}
html,body{margin:0;padding:0}
body{-webkit-text-size-adjust:none;text-size-adjust:none}
html.dark{filter:invert(0.92) hue-rotate(180deg)}
html.dark img,html.dark .keep{filter:invert(1) hue-rotate(180deg)}
"""

    private fun renderText(text: String, title: String, notice: String?): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
        sb.append("<meta name='viewport' content='width=device-width,initial-scale=1,minimum-scale=0.5,maximum-scale=6,user-scalable=yes'>")
        sb.append("<title>").append(esc(title)).append("</title><style>").append(BASE_CSS)
        sb.append(
            """
body{background:#e9e9ec;font-family:'Roboto',sans-serif}
.page{background:#fff;margin:0 auto;min-height:100vh;padding:20px 18px 96px;box-shadow:0 0 6px rgba(0,0,0,.15)}
pre{margin:0;white-space:pre-wrap;word-wrap:break-word;font-family:'Roboto Mono','Droid Sans Mono',monospace;font-size:13.5px;line-height:1.55;color:#202124}
.notice{background:#fff4e5;color:#663c00;border:1px solid #ffd8a8;border-radius:8px;padding:10px 12px;margin:0 0 14px;font-size:13px}
"""
        )
        sb.append("</style></head><body><div class='page'>")
        if (notice != null) sb.append("<div class='notice'>").append(esc(notice)).append("</div>")
        sb.append("<pre>").append(esc(text)).append("</pre></div></body></html>")
        return sb.toString()
    }

    // ───────────────────────────── Mini XML DOM ─────────────────────────────

    internal class XNode(val name: String, val attrs: Map<String, String>) {
        val children = ArrayList<XNode>(2)
        var text: StringBuilder? = null
        fun attr(n: String): String? = attrs[n]
        /** Relationship id (r:id / r:embed), falling back to the local name. */
        fun rel(n: String = "id"): String? = attrs["r:$n"] ?: attrs[n]
        fun child(n: String): XNode? = children.firstOrNull { it.name == n }
        fun kids(n: String): List<XNode> = children.filter { it.name == n }
        fun find(n: String): XNode? {
            for (c in children) {
                if (c.name == n) return c
                val f = c.find(n)
                if (f != null) return f
            }
            return null
        }
        fun findAll(n: String, out: MutableList<XNode> = ArrayList()): MutableList<XNode> {
            for (c in children) {
                if (c.name == n) out.add(c)
                c.findAll(n, out)
            }
            return out
        }
        val textValue: String get() = text?.toString() ?: ""
        fun deepText(): String {
            val sb = StringBuilder()
            fun walk(n: XNode) {
                if (n.name == "t") sb.append(n.textValue)
                n.children.forEach { walk(it) }
            }
            walk(this)
            return sb.toString()
        }
    }

    private fun newParser(input: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val p = factory.newPullParser()
        p.setInput(input, null)
        return p
    }

    private fun local(n: String?): String = n?.substringAfter(':') ?: ""

    internal fun parseXml(input: InputStream): XNode {
        val p = newParser(input)
        val root = XNode("#root", emptyMap())
        val stack = ArrayList<XNode>()
        stack.add(root)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    val attrs = HashMap<String, String>(p.attributeCount * 2)
                    for (i in 0 until p.attributeCount) {
                        val qName = p.getAttributeName(i) ?: continue
                        val key = local(qName)
                        // Keep the first one if two prefixes share a local name; the qualified
                        // name is always kept too (e.g. "r:id" next to a plain "id").
                        if (!attrs.containsKey(key)) attrs[key] = p.getAttributeValue(i)
                        if (qName != key) attrs[qName] = p.getAttributeValue(i)
                    }
                    val node = XNode(local(p.name), attrs)
                    stack.last().children.add(node)
                    stack.add(node)
                }
                XmlPullParser.TEXT -> {
                    val node = stack.last()
                    val t = p.text
                    if (t != null) (node.text ?: StringBuilder().also { node.text = it }).append(t)
                }
                XmlPullParser.END_TAG -> if (stack.size > 1) stack.removeAt(stack.lastIndex)
            }
            ev = p.next()
        }
        return root
    }

    private fun ZipFile.xml(name: String): XNode? {
        val e = getEntry(name) ?: return null
        // Return the document element itself (not the synthetic #root wrapper).
        return getInputStream(e).use { parseXml(it) }.let { it.children.firstOrNull() ?: it }
    }

    /** Parse a .rels part: id -> target (resolved relative to [baseDir]). */
    private fun ZipFile.rels(relsPath: String, baseDir: String): Map<String, String> {
        val root = xml(relsPath) ?: return emptyMap()
        val map = HashMap<String, String>()
        for (r in root.findAll("Relationship")) {
            val id = r.attr("Id") ?: continue
            val target = r.attr("Target") ?: continue
            if (r.attr("TargetMode") == "External") { map[id] = target; continue }
            map[id] = resolvePath(baseDir, target)
        }
        return map
    }

    private fun resolvePath(baseDir: String, target: String): String {
        if (target.startsWith("/")) return target.removePrefix("/")
        val parts = ArrayList(baseDir.split('/').filter { it.isNotEmpty() })
        for (seg in target.split('/')) {
            when (seg) {
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                ".", "" -> {}
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/")
    }

    /** Copy a media part out of the zip so the HTML can reference it. Returns relative src. */
    private fun extractMedia(zip: ZipFile, path: String, outDir: File, cache: MutableMap<String, String?>): String? {
        if (cache.containsKey(path)) return cache[path]
        val e = zip.getEntry(path)
        val ext = path.substringAfterLast('.', "").lowercase()
        val ok = e != null && ext in setOf("png", "jpg", "jpeg", "gif", "bmp", "webp", "svg")
        val src = if (ok) {
            val media = File(outDir, "media").apply { mkdirs() }
            val name = "m${cache.size}_${path.substringAfterLast('/')}"
            zip.getInputStream(e!!).use { input -> File(media, name).outputStream().use { input.copyTo(it) } }
            "media/$name"
        } else null
        cache[path] = src
        return src
    }

    private fun emuToPx(emu: String?): Float = (emu?.toLongOrNull() ?: 0L) / 9525f
    private fun twipToPx(tw: String?): Float? = tw?.toFloatOrNull()?.let { it / 15f }
    private fun twipToPt(tw: String?): Float? = tw?.toFloatOrNull()?.let { it / 20f }
    private fun fmt(f: Float): String = if (f == floor(f)) f.toInt().toString() else "%.2f".format(Locale.US, f)

    private fun onOff(n: XNode?): Boolean? {
        if (n == null) return null
        val v = n.attr("val") ?: return true
        return !(v == "0" || v.equals("false", true) || v.equals("off", true) || v == "none")
    }

    // ───────────────────────────── DOCX ─────────────────────────────

    private data class RunProps(
        var bold: Boolean? = null, var italic: Boolean? = null, var underline: Boolean? = null,
        var strike: Boolean? = null, var color: String? = null, var sizePt: Float? = null,
        var font: String? = null, var highlight: String? = null, var shade: String? = null,
        var vert: String? = null, var caps: Boolean? = null, var smallCaps: Boolean? = null,
        var hidden: Boolean? = null
    ) {
        fun merge(o: RunProps?): RunProps {
            if (o == null) return this.copy()
            return RunProps(
                o.bold ?: bold, o.italic ?: italic, o.underline ?: underline, o.strike ?: strike,
                o.color ?: color, o.sizePt ?: sizePt, o.font ?: font, o.highlight ?: highlight,
                o.shade ?: shade, o.vert ?: vert, o.caps ?: caps, o.smallCaps ?: smallCaps, o.hidden ?: hidden
            )
        }
        fun css(base: RunProps?): String {
            val sb = StringBuilder()
            fun diff(a: Any?, b: Any?) = a != null && a != b
            if (diff(bold, base?.bold)) sb.append(if (bold == true) "font-weight:bold;" else "font-weight:normal;")
            if (diff(italic, base?.italic)) sb.append(if (italic == true) "font-style:italic;" else "font-style:normal;")
            val deco = mutableListOf<String>()
            if (underline == true) deco.add("underline")
            if (strike == true) deco.add("line-through")
            if (deco.isNotEmpty()) sb.append("text-decoration:${deco.joinToString(" ")};")
            if (diff(color, base?.color)) sb.append("color:$color;")
            if (diff(sizePt, base?.sizePt)) sb.append("font-size:${fmt(sizePt!!)}pt;")
            if (diff(font, base?.font)) cssFont(font)?.let { sb.append("font-family:$it;") }
            val bg = highlight ?: shade
            if (bg != null) sb.append("background:$bg;")
            when (vert) {
                "superscript" -> sb.append("vertical-align:super;font-size:smaller;")
                "subscript" -> sb.append("vertical-align:sub;font-size:smaller;")
            }
            if (caps == true) sb.append("text-transform:uppercase;")
            if (smallCaps == true) sb.append("font-variant:small-caps;")
            return sb.toString()
        }
    }

    private data class ParaProps(
        var align: String? = null, var before: Float? = null, var after: Float? = null,
        var lineMul: Float? = null, var linePt: Float? = null, var indLeft: Float? = null,
        var indRight: Float? = null, var firstLine: Float? = null, var hanging: Float? = null,
        var shade: String? = null, var pageBreakBefore: Boolean? = null,
        var numId: String? = null, var ilvl: Int? = null, var borderBottom: String? = null
    ) {
        fun merge(o: ParaProps?): ParaProps {
            if (o == null) return this.copy()
            return ParaProps(
                o.align ?: align, o.before ?: before, o.after ?: after,
                if (o.linePt != null) null else (o.lineMul ?: lineMul),
                if (o.lineMul != null) null else (o.linePt ?: linePt),
                o.indLeft ?: indLeft, o.indRight ?: indRight,
                if (o.hanging != null) null else (o.firstLine ?: firstLine),
                if (o.firstLine != null) null else (o.hanging ?: hanging),
                o.shade ?: shade, o.pageBreakBefore ?: pageBreakBefore,
                o.numId ?: numId, o.ilvl ?: ilvl, o.borderBottom ?: borderBottom
            )
        }
    }

    private class StyleDef(val id: String, val type: String, val basedOn: String?, val p: ParaProps?, val r: RunProps?, val tblBorders: Boolean)

    private class NumLevel(val fmt: String, val text: String, val start: Int, val indLeft: Float?, val hanging: Float?, val font: String?)

    private class DocxRenderer(val source: File, val outDir: File) {
        lateinit var zip: ZipFile
        var rels: Map<String, String> = emptyMap()
        val media = HashMap<String, String?>()
        val styles = HashMap<String, StyleDef>()
        var defaultRun = RunProps(sizePt = 11f)
        var defaultPara = ParaProps()
        var defaultParaStyle: String? = null
        var defaultTableStyle: String? = null
        val abstractNums = HashMap<String, Map<Int, NumLevel>>()
        val numToAbstract = HashMap<String, String>()
        val counters = HashMap<String, IntArray>()
        var majorFont: String? = null
        var minorFont: String? = null
        // Page state
        val pages = ArrayList<String>()
        var cur = StringBuilder()
        var pendingPageBreak = false

        fun render(): String {
            zip = ZipFile(source)
            zip.use {
                rels = zip.rels("word/_rels/document.xml.rels", "word")
                loadTheme()
                loadStyles()
                loadNumbering()
                val doc = zip.xml("word/document.xml") ?: throw IllegalStateException("No document.xml")
                val body = doc.find("body") ?: throw IllegalStateException("No body")
                val sect = body.kids("sectPr").lastOrNull() ?: body.find("sectPr")

                // Page geometry (twips -> px at 96 dpi); defaults = US Letter, 1" margins.
                val pgSz = sect?.child("pgSz")
                val pgMar = sect?.child("pgMar")
                val pageW = twipToPx(pgSz?.attr("w")) ?: 816f
                val pageH = twipToPx(pgSz?.attr("h")) ?: 1056f
                val mt = twipToPx(pgMar?.attr("top"))?.let { abs(it) } ?: 96f
                val mb = twipToPx(pgMar?.attr("bottom"))?.let { abs(it) } ?: 96f
                val ml = twipToPx(pgMar?.attr("left")) ?: 96f
                val mr = twipToPx(pgMar?.attr("right")) ?: 96f

                val header = headerFooter(sect, "headerReference")
                val footer = headerFooter(sect, "footerReference")

                renderBlocks(body.children, null)
                pages.add(cur.toString())

                val baseFont = cssFont(defaultRun.font) ?: "'Calibri','Carlito',sans-serif"
                val sb = StringBuilder()
                sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
                val vw = (pageW + 24).roundToInt()
                sb.append("<meta name='viewport' content='width=$vw,minimum-scale=0.1,maximum-scale=8,user-scalable=yes'>")
                sb.append("<style>").append(BASE_CSS)
                sb.append(
                    """
body{background:#e3e3e6;padding:12px 0 120px}
.page{position:relative;background:#fff;width:${fmt(pageW)}px;min-height:${fmt(pageH)}px;margin:0 auto 14px;
padding:${fmt(mt)}px ${fmt(mr)}px ${fmt(mb)}px ${fmt(ml)}px;box-shadow:0 1px 4px rgba(0,0,0,.25);overflow:hidden;
font-family:$baseFont;font-size:${fmt(defaultRun.sizePt ?: 11f)}pt;color:${defaultRun.color ?: "#000"};line-height:1.15}
.hdr{position:absolute;left:${fmt(ml)}px;right:${fmt(mr)}px;top:${fmt(min(mt, 48f) / 2f)}px;color:#444}
.ftr{position:absolute;left:${fmt(ml)}px;right:${fmt(mr)}px;bottom:${fmt(min(mb, 48f) / 2f)}px;color:#444}
p{margin:0;white-space:pre-wrap;word-wrap:break-word;min-height:1em}
.tab{display:inline-block;width:0.5in}
table.t{border-collapse:collapse;margin:0;table-layout:auto;max-width:100%}
table.t td{vertical-align:top;padding:1px 5px}
table.t.b td{border:1px solid #000}
img{max-width:100%;height:auto}
.txbx{border:1px solid #888;padding:4px 6px;margin:4px 0;display:inline-block;max-width:100%}
.ph{display:inline-block;background:#f1f3f4;color:#5f6368;border:1px dashed #bbb;padding:8px 12px;font:12px sans-serif}
"""
                )
                sb.append("</style></head><body>")
                for (page in pages) {
                    if (page.isBlank() && pages.size > 1) continue
                    sb.append("<div class='page'>")
                    if (header.isNotBlank()) sb.append("<div class='hdr'>").append(header).append("</div>")
                    sb.append(page)
                    if (footer.isNotBlank()) sb.append("<div class='ftr'>").append(footer).append("</div>")
                    sb.append("</div>")
                }
                sb.append("</body></html>")
                return sb.toString()
            }
        }

        private fun headerFooter(sect: XNode?, refName: String): String {
            val ref = sect?.kids(refName)?.let { refs -> refs.firstOrNull { it.attr("type") == "default" } ?: refs.firstOrNull() }
                ?: return ""
            val path = rels[ref.rel()] ?: return ""
            val root = zip.xml(path) ?: return ""
            val saved = rels
            rels = zip.rels(path.substringBeforeLast('/') + "/_rels/" + path.substringAfterLast('/') + ".rels", path.substringBeforeLast('/'))
            val sb = StringBuilder()
            val savedCur = cur
            cur = sb
            renderBlocks(root.children, sb)
            cur = savedCur
            rels = saved
            return sb.toString().replace(Regex("<p[^>]*>\\s*</p>"), "")
        }

        private fun loadTheme() {
            val themePath = rels.values.firstOrNull { it.contains("theme/") } ?: "word/theme/theme1.xml"
            val theme = zip.xml(themePath) ?: return
            majorFont = theme.find("majorFont")?.child("latin")?.attr("typeface")
            minorFont = theme.find("minorFont")?.child("latin")?.attr("typeface")
        }

        private fun themeFont(rFonts: XNode): String? {
            rFonts.attr("ascii")?.let { return it }
            rFonts.attr("hAnsi")?.let { return it }
            val t = rFonts.attr("asciiTheme") ?: rFonts.attr("hAnsiTheme") ?: return null
            return if (t.startsWith("major")) majorFont else minorFont
        }

        fun parseRun(rPr: XNode?): RunProps? {
            if (rPr == null) return null
            val r = RunProps()
            r.bold = onOff(rPr.child("b"))
            r.italic = onOff(rPr.child("i"))
            rPr.child("u")?.let { r.underline = (it.attr("val") ?: "single") != "none" }
            r.strike = onOff(rPr.child("strike")) ?: onOff(rPr.child("dstrike"))
            r.color = hexColor(rPr.child("color")?.attr("val"))
            r.sizePt = rPr.child("sz")?.attr("val")?.toFloatOrNull()?.div(2f)
            rPr.child("rFonts")?.let { r.font = themeFont(it) }
            rPr.child("highlight")?.attr("val")?.let { v ->
                if (v != "none") r.highlight = when (v) {
                    "darkYellow" -> "#808000"; "darkGray" -> "#808080"; "lightGray" -> "#d3d3d3"
                    else -> v.lowercase()
                }
            }
            r.shade = hexColor(rPr.child("shd")?.attr("fill"))
            r.vert = rPr.child("vertAlign")?.attr("val")
            r.caps = onOff(rPr.child("caps"))
            r.smallCaps = onOff(rPr.child("smallCaps"))
            r.hidden = onOff(rPr.child("vanish"))
            return r
        }

        fun parsePara(pPr: XNode?): ParaProps? {
            if (pPr == null) return null
            val p = ParaProps()
            p.align = when (pPr.child("jc")?.attr("val")) {
                "left", "start" -> "left"
                "center" -> "center"
                "right", "end" -> "right"
                "both", "distribute", "thaiDistribute" -> "justify"
                else -> null
            }
            pPr.child("spacing")?.let { sp ->
                p.before = twipToPt(sp.attr("before"))
                p.after = twipToPt(sp.attr("after"))
                if (sp.attr("beforeAutospacing") == "1") p.before = 14f
                if (sp.attr("afterAutospacing") == "1") p.after = 14f
                val line = sp.attr("line")?.toFloatOrNull()
                if (line != null) {
                    when (sp.attr("lineRule") ?: "auto") {
                        "auto" -> p.lineMul = line / 240f
                        else -> p.linePt = line / 20f
                    }
                }
            }
            pPr.child("ind")?.let { ind ->
                p.indLeft = twipToPt(ind.attr("left") ?: ind.attr("start"))
                p.indRight = twipToPt(ind.attr("right") ?: ind.attr("end"))
                p.firstLine = twipToPt(ind.attr("firstLine"))
                p.hanging = twipToPt(ind.attr("hanging"))
            }
            p.shade = hexColor(pPr.child("shd")?.attr("fill"))
            p.pageBreakBefore = onOff(pPr.child("pageBreakBefore"))
            pPr.child("numPr")?.let { np ->
                p.numId = np.child("numId")?.attr("val")
                p.ilvl = np.child("ilvl")?.attr("val")?.toIntOrNull() ?: 0
            }
            pPr.child("pBdr")?.child("bottom")?.let { b ->
                val v = b.attr("val")
                if (v != null && v != "none" && v != "nil") {
                    val c = hexColor(b.attr("color")) ?: "#000"
                    val w = ((b.attr("sz")?.toFloatOrNull() ?: 4f) / 8f).coerceAtLeast(0.5f)
                    p.borderBottom = "${fmt(w)}pt solid $c"
                }
            }
            return p
        }

        private fun loadStyles() {
            val root = zip.xml("word/styles.xml") ?: return
            root.find("docDefaults")?.let { dd ->
                parseRun(dd.find("rPrDefault")?.child("rPr"))?.let { defaultRun = defaultRun.merge(it) }
                parsePara(dd.find("pPrDefault")?.child("pPr"))?.let { defaultPara = defaultPara.merge(it) }
            }
            if (defaultRun.font == null) defaultRun.font = minorFont ?: "Calibri"
            for (s in root.kids("style")) {
                val id = s.attr("styleId") ?: continue
                val type = s.attr("type") ?: "paragraph"
                val tblBorders = s.find("tblBorders")?.children?.any { b ->
                    val v = b.attr("val"); v != null && v != "none" && v != "nil"
                } == true
                styles[id] = StyleDef(id, type, s.child("basedOn")?.attr("val"), parsePara(s.child("pPr")), parseRun(s.child("rPr")), tblBorders)
                if (s.attr("default") == "1") {
                    if (type == "paragraph") defaultParaStyle = id
                    if (type == "table") defaultTableStyle = id
                }
            }
        }

        private fun styleChain(id: String?): List<StyleDef> {
            val chain = ArrayList<StyleDef>()
            var cur = id
            var guard = 0
            while (cur != null && guard++ < 20) {
                val s = styles[cur] ?: break
                chain.add(0, s)
                cur = s.basedOn
            }
            return chain
        }

        fun styleRun(id: String?): RunProps? {
            var r: RunProps? = null
            for (s in styleChain(id)) r = (r ?: RunProps()).merge(s.r)
            return r
        }

        fun stylePara(id: String?): ParaProps? {
            var p: ParaProps? = null
            for (s in styleChain(id)) p = (p ?: ParaProps()).merge(s.p)
            return p
        }

        private fun loadNumbering() {
            val root = zip.xml("word/numbering.xml") ?: return
            for (a in root.kids("abstractNum")) {
                val id = a.attr("abstractNumId") ?: continue
                val levels = HashMap<Int, NumLevel>()
                for (l in a.kids("lvl")) {
                    val ilvl = l.attr("ilvl")?.toIntOrNull() ?: continue
                    val ind = l.child("pPr")?.child("ind")
                    levels[ilvl] = NumLevel(
                        fmt = l.child("numFmt")?.attr("val") ?: "decimal",
                        text = l.child("lvlText")?.attr("val") ?: "%${ilvl + 1}.",
                        start = l.child("start")?.attr("val")?.toIntOrNull() ?: 1,
                        indLeft = twipToPt(ind?.attr("left") ?: ind?.attr("start")),
                        hanging = twipToPt(ind?.attr("hanging")),
                        font = l.child("rPr")?.child("rFonts")?.attr("ascii")
                    )
                }
                abstractNums[id] = levels
            }
            for (n in root.kids("num")) {
                val id = n.attr("numId") ?: continue
                n.child("abstractNumId")?.attr("val")?.let { numToAbstract[id] = it }
            }
        }

        private fun roman(n: Int): String {
            if (n <= 0) return n.toString()
            val vals = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
            val syms = arrayOf("m", "cm", "d", "cd", "c", "xc", "l", "xl", "x", "ix", "v", "iv", "i")
            var x = n
            val sb = StringBuilder()
            for (i in vals.indices) while (x >= vals[i]) { sb.append(syms[i]); x -= vals[i] }
            return sb.toString()
        }

        private fun letters(n: Int): String {
            if (n <= 0) return ""
            val c = ('a' + (n - 1) % 26)
            return c.toString().repeat((n - 1) / 26 + 1)
        }

        private fun formatNum(n: Int, fmt: String): String = when (fmt) {
            "lowerLetter" -> letters(n)
            "upperLetter" -> letters(n).uppercase()
            "lowerRoman" -> roman(n)
            "upperRoman" -> roman(n).uppercase()
            "decimalZero" -> if (n < 10) "0$n" else "$n"
            "none" -> ""
            else -> n.toString()
        }

        /** Returns (marker text, level) for a numbered paragraph, advancing the counters. */
        fun listMarker(numId: String, ilvl: Int): Pair<String, NumLevel?> {
            val abs = numToAbstract[numId] ?: return "" to null
            val levels = abstractNums[abs] ?: return "" to null
            val lvl = levels[ilvl] ?: return "" to null
            if (lvl.fmt == "bullet") {
                val ch = lvl.text
                val bullet = when {
                    ch.isEmpty() -> "•"
                    ch[0].code in 0xF000..0xF0FF || lvl.font?.contains("Symbol", true) == true ||
                        lvl.font?.contains("Wingdings", true) == true -> when (ilvl % 3) { 0 -> "•"; 1 -> "◦"; else -> "▪" }
                    ch == "o" -> "◦"
                    else -> ch
                }
                return bullet to lvl
            }
            val arr = counters.getOrPut(abs) { IntArray(9) { 0 } }
            for (i in 0 until 9) if (i > ilvl) arr[i] = 0
            arr[ilvl] = if (arr[ilvl] == 0) lvl.start else arr[ilvl] + 1
            for (i in 0 until ilvl) if (arr[i] == 0) arr[i] = levels[i]?.start ?: 1
            var text = lvl.text
            for (i in 0..ilvl) {
                val f = levels[i]?.fmt ?: "decimal"
                text = text.replace("%${i + 1}", formatNum(arr[i], if (lvl.fmt == "decimal" && i < ilvl) "decimal" else f))
            }
            return text to lvl
        }

        private fun breakPage() {
            pages.add(cur.toString())
            cur = StringBuilder()
        }

        /** [out] == null means top level of the body: write into the current page. */
        fun renderBlocks(nodes: List<XNode>, out: StringBuilder?) {
            for (n in nodes) when (n.name) {
                "p" -> renderParagraph(n, out)
                "tbl" -> renderTable(n, out)
                "sdt" -> n.child("sdtContent")?.let { renderBlocks(it.children, out) }
                "customXml", "smartTag" -> renderBlocks(n.children, out)
            }
        }

        fun renderParagraph(p: XNode, outIn: StringBuilder?) {
            val isTopLevel = outIn == null
            val pPr = p.child("pPr")
            val styleId = pPr?.child("pStyle")?.attr("val") ?: defaultParaStyle
            val pp = defaultPara.merge(stylePara(styleId)).merge(parsePara(pPr))
            val runBase = defaultRun.merge(styleRun(styleId))

            if (isTopLevel && pp.pageBreakBefore == true && cur.isNotEmpty()) breakPage()
            val out = outIn ?: cur

            val css = StringBuilder()
            pp.align?.let { css.append("text-align:$it;") }
            css.append("margin-top:${fmt(pp.before ?: 0f)}pt;margin-bottom:${fmt(pp.after ?: 0f)}pt;")
            when {
                pp.linePt != null -> css.append("line-height:${fmt(pp.linePt!!)}pt;")
                pp.lineMul != null -> css.append("line-height:${"%.3f".format(Locale.US, pp.lineMul!! * 1.15f)};")
            }

            var marker: String? = null
            var level: NumLevel? = null
            val numId = pp.numId
            if (numId != null && numId != "0") {
                val (m, l) = listMarker(numId, pp.ilvl ?: 0)
                if (m.isNotEmpty()) { marker = m; level = l }
            }
            val left = pp.indLeft ?: level?.indLeft
            val hanging = pp.hanging ?: if (pp.firstLine == null) level?.hanging else null
            left?.let { css.append("margin-left:${fmt(it)}pt;") }
            pp.indRight?.let { css.append("margin-right:${fmt(it)}pt;") }
            when {
                hanging != null -> css.append("text-indent:-${fmt(hanging)}pt;")
                pp.firstLine != null -> css.append("text-indent:${fmt(pp.firstLine!!)}pt;")
            }
            pp.shade?.let { css.append("background:$it;") }
            pp.borderBottom?.let { css.append("border-bottom:$it;padding-bottom:2pt;") }
            css.append(runBase.css(defaultRun))

            out.append("<p style=\"").append(css).append("\">")
            if (marker != null) {
                val w = (hanging ?: 18f).coerceAtLeast(12f)
                out.append("<span style=\"display:inline-block;min-width:${fmt(w)}pt;text-indent:0\">")
                    .append(esc(marker)).append("</span>")
            }
            val ctx = InlineCtx()
            renderInline(p.children, out, runBase, ctx)
            out.append("</p>")

            val sectBreak = pPr?.child("sectPr") != null &&
                (pPr.child("sectPr")?.child("type")?.attr("val") ?: "nextPage") != "continuous"
            if (isTopLevel && (ctx.pageBreak || sectBreak)) breakPage()
        }

        inner class InlineCtx { var pageBreak = false }

        fun renderInline(nodes: List<XNode>, out: StringBuilder, base: RunProps, ctx: InlineCtx) {
            for (n in nodes) when (n.name) {
                "r" -> renderRun(n, out, base, ctx)
                "hyperlink" -> {
                    out.append("<span style=\"color:#0563c1;text-decoration:underline\">")
                    renderInline(n.children, out, base, ctx)
                    out.append("</span>")
                }
                "ins", "smartTag", "customXml", "fldSimple", "dir", "bdo" -> renderInline(n.children, out, base, ctx)
                "sdt" -> n.child("sdtContent")?.let { renderInline(it.children, out, base, ctx) }
                "oMath", "oMathPara" -> out.append(esc(n.deepText()))
            }
        }

        fun renderRun(r: XNode, out: StringBuilder, base: RunProps, ctx: InlineCtx) {
            val rPr = r.child("rPr")
            val charStyle = styleRun(rPr?.child("rStyle")?.attr("val"))
            val rp = base.merge(charStyle).merge(parseRun(rPr))
            if (rp.hidden == true) return
            val css = rp.css(base)
            if (css.isNotEmpty()) out.append("<span style=\"").append(css).append("\">")
            for (c in r.children) when (c.name) {
                "t" -> out.append(esc(c.textValue))
                "tab", "ptab" -> out.append("<span class=\"tab\"></span>")
                "br" -> if (c.attr("type") == "page") ctx.pageBreak = true else out.append("<br>")
                "cr" -> out.append("<br>")
                "noBreakHyphen" -> out.append("&#8209;")
                "softHyphen" -> out.append("&shy;")
                "sym" -> c.attr("char")?.toIntOrNull(16)?.let { code ->
                    val ch = if (code in 0xF000..0xF0FF) code - 0xF000 else code
                    out.append(esc(ch.toChar().toString()))
                }
                "drawing" -> renderDrawing(c, out)
                "pict", "object" -> renderVml(c, out)
                "AlternateContent" -> {
                    val choice = c.child("Choice")
                    val fallback = c.child("Fallback")
                    val node = choice?.find("drawing") ?: fallback?.find("drawing") ?: fallback?.find("pict")
                    if (node?.name == "drawing") renderDrawing(node, out) else if (node != null) renderVml(node, out)
                }
            }
            if (css.isNotEmpty()) out.append("</span>")
        }

        private fun renderDrawing(d: XNode, out: StringBuilder) {
            val extent = d.find("extent")
            val w = emuToPx(extent?.attr("cx"))
            val h = emuToPx(extent?.attr("cy"))
            val txbx = d.find("txbxContent")
            if (txbx != null) {
                out.append("<span class=\"txbx\" style=\"width:${fmt(w)}px\">")
                val inner = StringBuilder()
                renderBlocks(txbx.children, inner)
                out.append(inner).append("</span>")
                return
            }
            val blip = d.find("blip")
            val embed = blip?.rel("embed")
            val path = embed?.let { rels[it] }
            val src = path?.let { extractMedia(zip, it, outDir, media) }
            val isAnchor = d.child("anchor") != null
            val style = StringBuilder()
            if (w > 0) style.append("width:${fmt(w)}px;")
            if (h > 0) style.append("height:${fmt(h)}px;")
            if (isAnchor) style.append("display:block;margin:4px auto;")
            if (src != null) {
                out.append("<img src=\"").append(esc(src)).append("\" style=\"").append(style).append("\">")
            } else if (d.find("chart") != null) {
                out.append("<span class=\"ph\" style=\"").append(style).append("\">Chart</span>")
            } else if (blip != null) {
                out.append("<span class=\"ph\" style=\"").append(style).append("\">Image</span>")
            }
        }

        private fun renderVml(n: XNode, out: StringBuilder) {
            val img = n.find("imagedata") ?: return
            val path = (img.rel() ?: img.attr("relid"))?.let { rels[it] } ?: return
            val src = extractMedia(zip, path, outDir, media)
            val style = n.find("shape")?.attr("style") ?: ""
            val w = Regex("width:([0-9.]+)pt").find(style)?.groupValues?.get(1)
            val h = Regex("height:([0-9.]+)pt").find(style)?.groupValues?.get(1)
            val css = (if (w != null) "width:${w}pt;" else "") + (if (h != null) "height:${h}pt;" else "")
            if (src != null) out.append("<img src=\"").append(esc(src)).append("\" style=\"").append(css).append("\">")
        }

        private class CellInfo(val node: XNode, val startCol: Int, val span: Int, val vMerge: String?)

        fun renderTable(tbl: XNode, outIn: StringBuilder?) {
            val out = outIn ?: cur
            val tblPr = tbl.child("tblPr")
            val styleId = tblPr?.child("tblStyle")?.attr("val") ?: defaultTableStyle
            val styleHasBorders = styleChain(styleId).any { it.tblBorders } ||
                (styleId?.contains("Grid", true) == true)
            val ownBorders = tblPr?.child("tblBorders")?.children
            val hasBorders = if (ownBorders != null && ownBorders.isNotEmpty())
                ownBorders.any { val v = it.attr("val"); v != null && v != "none" && v != "nil" }
            else styleHasBorders
            val tableRun = styleRun(styleId)

            val cols = tbl.child("tblGrid")?.kids("gridCol")?.map { twipToPx(it.attr("w")) ?: 0f } ?: emptyList()
            val css = StringBuilder()
            tblPr?.child("tblW")?.let { tw ->
                val v = tw.attr("w")?.toFloatOrNull()
                when (tw.attr("type")) {
                    "pct" -> if (v != null) css.append("width:${fmt(if (v > 100f) v / 50f else v)}%;")
                    "dxa" -> if (v != null && v > 0) css.append("width:${fmt(v / 15f)}px;")
                }
            }
            if (tblPr?.child("jc")?.attr("val") == "center") css.append("margin-left:auto;margin-right:auto;")
            tblPr?.child("tblInd")?.attr("w")?.let { twipToPx(it) }?.let { if (it > 0) css.append("margin-left:${fmt(it)}px;") }

            // Gather rows with grid positions so vertical merges become rowspans.
            val rows = tbl.kids("tr").map { tr ->
                var col = tr.child("trPr")?.child("gridBefore")?.attr("val")?.toIntOrNull() ?: 0
                val cells = ArrayList<CellInfo>()
                val cellNodes = tr.children.flatMap { c ->
                    when (c.name) { "tc" -> listOf(c); "sdt" -> c.child("sdtContent")?.kids("tc") ?: emptyList(); else -> emptyList() }
                }
                for (tc in cellNodes) {
                    val tcPr = tc.child("tcPr")
                    val span = tcPr?.child("gridSpan")?.attr("val")?.toIntOrNull() ?: 1
                    val vm = tcPr?.child("vMerge")?.let { it.attr("val") ?: "continue" }
                    cells.add(CellInfo(tc, col, span, vm))
                    col += span
                }
                tr to cells
            }

            out.append("<table class=\"t").append(if (hasBorders) " b" else "").append("\" style=\"").append(css).append("\">")
            if (cols.isNotEmpty() && cols.all { it > 0 }) {
                out.append("<colgroup>")
                cols.forEach { out.append("<col style=\"width:${fmt(it)}px\">") }
                out.append("</colgroup>")
            }
            for ((ri, pair) in rows.withIndex()) {
                val (tr, cells) = pair
                val ht = tr.child("trPr")?.child("trHeight")?.attr("val")?.let { twipToPx(it) }
                out.append("<tr").append(if (ht != null) " style=\"height:${fmt(ht)}px\"" else "").append(">")
                for (cell in cells) {
                    if (cell.vMerge == "continue") continue
                    var rowspan = 1
                    if (cell.vMerge == "restart") {
                        var k = ri + 1
                        while (k < rows.size) {
                            val below = rows[k].second.firstOrNull { it.startCol == cell.startCol }
                            if (below?.vMerge == "continue") { rowspan++; k++ } else break
                        }
                    }
                    val tcPr = cell.node.child("tcPr")
                    val tcss = StringBuilder()
                    hexColor(tcPr?.child("shd")?.attr("fill"))?.let { tcss.append("background:$it;") }
                    when (tcPr?.child("vAlign")?.attr("val")) {
                        "center" -> tcss.append("vertical-align:middle;")
                        "bottom" -> tcss.append("vertical-align:bottom;")
                    }
                    tcPr?.child("tcBorders")?.let { b ->
                        for (side in listOf("top", "left", "bottom", "right")) {
                            val e = b.child(side) ?: b.child(if (side == "left") "start" else if (side == "right") "end" else side) ?: continue
                            val v = e.attr("val")
                            if (v == "nil" || v == "none") tcss.append("border-$side:none;")
                            else if (v != null) tcss.append("border-$side:1px solid ${hexColor(e.attr("color")) ?: "#000"};")
                        }
                    }
                    out.append("<td")
                    if (cell.span > 1) out.append(" colspan=\"${cell.span}\"")
                    if (rowspan > 1) out.append(" rowspan=\"$rowspan\"")
                    if (tcss.isNotEmpty()) out.append(" style=\"").append(tcss).append("\"")
                    out.append(">")
                    val inner = StringBuilder()
                    val savedRun = defaultRun
                    if (tableRun != null) defaultRun = defaultRun.merge(tableRun)
                    renderBlocks(cell.node.children, inner)
                    defaultRun = savedRun
                    out.append(inner).append("</td>")
                }
                out.append("</tr>")
            }
            out.append("</table>")
        }
    }

    // ───────────────────────────── XLSX ─────────────────────────────

    private val INDEXED = arrayOf(
        "000000", "FFFFFF", "FF0000", "00FF00", "0000FF", "FFFF00", "FF00FF", "00FFFF",
        "000000", "FFFFFF", "FF0000", "00FF00", "0000FF", "FFFF00", "FF00FF", "00FFFF",
        "800000", "008000", "000080", "808000", "800080", "008080", "C0C0C0", "808080",
        "9999FF", "993366", "FFFFCC", "CCFFFF", "660066", "FF8080", "0066CC", "CCCCFF",
        "000080", "FF00FF", "FFFF00", "00FFFF", "800080", "800000", "008080", "0000FF",
        "00CCFF", "CCFFFF", "CCFFCC", "FFFF99", "99CCFF", "FF99CC", "CC99FF", "FFCC99",
        "3366FF", "33CCCC", "99CC00", "FFCC00", "FF9900", "FF6600", "666699", "969696",
        "003366", "339966", "003300", "333300", "993300", "993366", "333399", "333333"
    )

    private class XfStyle(
        val numFmtId: Int, val fontId: Int, val fillId: Int, val borderId: Int,
        val hAlign: String?, val vAlign: String?, val wrap: Boolean, val indent: Int
    )

    private class XFont(val bold: Boolean, val italic: Boolean, val underline: Boolean, val strike: Boolean,
                        val sizePt: Float?, val color: String?, val name: String?)

    private class XCell(val raw: String, val type: String, val style: Int)

    private class Sheet(val name: String) {
        val rows = TreeMap<Int, TreeMap<Int, XCell>>()
        val rowHeights = HashMap<Int, Float>()
        val hiddenRows = HashSet<Int>()
        val colWidths = HashMap<Int, Float>()
        val hiddenCols = HashSet<Int>()
        val merges = ArrayList<IntArray>() // r1,c1,r2,c2 (0-based)
        var defaultRowHeightPt = 15f
        var defaultColWidthChars = 8.43f
        var showGrid = true
        var maxRow = -1
        var maxCol = -1
    }

    private fun colLetters(c: Int): String {
        var n = c + 1
        val sb = StringBuilder()
        while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }
        return sb.toString()
    }

    private fun parseRef(ref: String): Pair<Int, Int>? {
        var i = 0
        var col = 0
        while (i < ref.length && ref[i].isLetter()) { col = col * 26 + (ref[i].uppercaseChar() - 'A' + 1); i++ }
        val row = ref.substring(i).toIntOrNull() ?: return null
        if (col == 0) return null
        return (row - 1) to (col - 1)
    }

    private class XlsxRenderer(val source: File) {
        lateinit var zip: ZipFile
        val shared = ArrayList<String>()
        val numFmts = HashMap<Int, String>()
        val fonts = ArrayList<XFont>()
        val fills = ArrayList<String?>()
        val borders = ArrayList<String>()
        val xfs = ArrayList<XfStyle>()
        val theme = ArrayList<String>()
        var date1904 = false

        fun render(): Pair<String, List<String>> {
            zip = ZipFile(source)
            zip.use {
                val wbRels = zip.rels("xl/_rels/workbook.xml.rels", "xl")
                val wb = zip.xml("xl/workbook.xml") ?: throw IllegalStateException("No workbook")
                date1904 = wb.find("workbookPr")?.attr("date1904").let { it == "1" || it == "true" }
                loadTheme(wbRels)
                loadShared(wbRels)
                loadStyles(wbRels)
                val sheets = ArrayList<Sheet>()
                for (s in wb.find("sheets")?.kids("sheet") ?: emptyList()) {
                    if (s.attr("state") == "hidden" || s.attr("state") == "veryHidden") continue
                    val path = wbRels[s.rel()] ?: continue
                    val sheet = Sheet(s.attr("name") ?: "Sheet${sheets.size + 1}")
                    zip.getEntry(path)?.let { e -> zip.getInputStream(e).use { parseSheet(it, sheet) } }
                    sheets.add(sheet)
                }
                if (sheets.isEmpty()) throw IllegalStateException("No sheets")
                return buildHtml(sheets, this) to sheets.map { it.name }
            }
        }

        private fun loadTheme(rels: Map<String, String>) {
            val path = rels.values.firstOrNull { it.contains("theme/") } ?: "xl/theme/theme1.xml"
            val root = zip.xml(path) ?: return
            val scheme = root.find("clrScheme") ?: return
            for (c in scheme.children) {
                val v = c.child("srgbClr")?.attr("val") ?: c.child("sysClr")?.attr("lastClr") ?: "000000"
                theme.add(v)
            }
        }

        private fun loadShared(rels: Map<String, String>) {
            val path = rels.values.firstOrNull { it.endsWith("sharedStrings.xml") } ?: "xl/sharedStrings.xml"
            val e = zip.getEntry(path) ?: return
            zip.getInputStream(e).use { input ->
                val p = newParser(input)
                val cur = StringBuilder()
                var inT = false
                var inRph = false
                var ev = p.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    when (ev) {
                        XmlPullParser.START_TAG -> when (local(p.name)) {
                            "si" -> cur.setLength(0)
                            "t" -> inT = true
                            "rPh" -> inRph = true
                        }
                        XmlPullParser.TEXT -> if (inT && !inRph) cur.append(p.text ?: "")
                        XmlPullParser.END_TAG -> when (local(p.name)) {
                            "t" -> inT = false
                            "rPh" -> inRph = false
                            "si" -> shared.add(cur.toString())
                        }
                    }
                    ev = p.next()
                }
            }
        }

        fun color(n: XNode?): String? {
            if (n == null) return null
            if (n.attr("auto") == "1") return null
            var hex: String? = n.attr("rgb")?.let { if (it.length == 8) it.substring(2) else it }
            if (hex == null) n.attr("theme")?.toIntOrNull()?.let { t ->
                val idx = when (t) { 0 -> 1; 1 -> 0; 2 -> 3; 3 -> 2; else -> t }
                hex = theme.getOrNull(idx)
            }
            if (hex == null) n.attr("indexed")?.toIntOrNull()?.let { i ->
                hex = when (i) { 64 -> "000000"; 65 -> "FFFFFF"; else -> INDEXED.getOrNull(i) }
            }
            val h = hex ?: return null
            val tint = n.attr("tint")?.toDoubleOrNull() ?: 0.0
            if (tint == 0.0 || h.length != 6) return "#$h"
            val ch = (0 until 3).map { h.substring(it * 2, it * 2 + 2).toInt(16) }.map { c ->
                val v = if (tint < 0) c * (1 + tint) else c + (255 - c) * tint
                v.roundToInt().coerceIn(0, 255)
            }
            return "#%02X%02X%02X".format(ch[0], ch[1], ch[2])
        }

        private fun loadStyles(rels: Map<String, String>) {
            val path = rels.values.firstOrNull { it.endsWith("styles.xml") } ?: "xl/styles.xml"
            val root = zip.xml(path) ?: return
            root.find("numFmts")?.kids("numFmt")?.forEach { nf ->
                val id = nf.attr("numFmtId")?.toIntOrNull() ?: return@forEach
                numFmts[id] = nf.attr("formatCode") ?: ""
            }
            root.find("fonts")?.kids("font")?.forEach { f ->
                fonts.add(
                    XFont(
                        bold = onOff(f.child("b")) == true,
                        italic = onOff(f.child("i")) == true,
                        underline = f.child("u")?.let { (it.attr("val") ?: "single") != "none" } == true,
                        strike = onOff(f.child("strike")) == true,
                        sizePt = f.child("sz")?.attr("val")?.toFloatOrNull(),
                        color = color(f.child("color")),
                        name = f.child("name")?.attr("val")
                    )
                )
            }
            root.find("fills")?.kids("fill")?.forEach { f ->
                val pf = f.child("patternFill")
                val type = pf?.attr("patternType")
                fills.add(if (pf != null && type != null && type != "none" && type != "gray125") color(pf.child("fgColor")) ?: color(pf.child("bgColor")) else null)
            }
            root.find("borders")?.kids("border")?.forEach { b ->
                val sb = StringBuilder()
                for (side in listOf("left", "right", "top", "bottom")) {
                    val e = b.child(side) ?: b.child(if (side == "left") "start" else if (side == "right") "end" else side)
                    val st = e?.attr("style") ?: continue
                    val w = when (st) { "medium", "mediumDashed", "mediumDashDot" -> 2; "thick", "double" -> 3; else -> 1 }
                    val kind = when { st.contains("dash", true) -> "dashed"; st.contains("dot", true) || st == "hair" -> "dotted"; st == "double" -> "double"; else -> "solid" }
                    sb.append("border-$side:${w}px $kind ${color(e.child("color")) ?: "#000"} !important;")
                }
                borders.add(sb.toString())
            }
            root.find("cellXfs")?.kids("xf")?.forEach { x ->
                val al = x.child("alignment")
                xfs.add(
                    XfStyle(
                        numFmtId = x.attr("numFmtId")?.toIntOrNull() ?: 0,
                        fontId = x.attr("fontId")?.toIntOrNull() ?: 0,
                        fillId = x.attr("fillId")?.toIntOrNull() ?: 0,
                        borderId = x.attr("borderId")?.toIntOrNull() ?: 0,
                        hAlign = al?.attr("horizontal"),
                        vAlign = al?.attr("vertical"),
                        wrap = al?.attr("wrapText").let { it == "1" || it == "true" },
                        indent = al?.attr("indent")?.toIntOrNull() ?: 0
                    )
                )
            }
        }

        private fun parseSheet(input: InputStream, sheet: Sheet) {
            val p = newParser(input)
            var rowIdx = -1
            var cellRef: Pair<Int, Int>? = null
            var cellType = ""
            var cellStyle = 0
            val value = StringBuilder()
            var inV = false
            var inT = false
            var inIs = false
            var nextCol = 0
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> when (local(p.name)) {
                        "sheetView" -> if (p.getAttributeValue(null, "showGridLines") == "0") sheet.showGrid = false
                        "sheetFormatPr" -> {
                            p.getAttributeValue(null, "defaultRowHeight")?.toFloatOrNull()?.let { sheet.defaultRowHeightPt = it }
                            p.getAttributeValue(null, "defaultColWidth")?.toFloatOrNull()?.let { sheet.defaultColWidthChars = it }
                                ?: p.getAttributeValue(null, "baseColWidth")?.toFloatOrNull()?.let { sheet.defaultColWidthChars = it + 0.71f }
                        }
                        "col" -> {
                            val mn = p.getAttributeValue(null, "min")?.toIntOrNull() ?: 1
                            val mx = min(p.getAttributeValue(null, "max")?.toIntOrNull() ?: mn, MAX_COLS + 1)
                            val w = p.getAttributeValue(null, "width")?.toFloatOrNull()
                            val hidden = p.getAttributeValue(null, "hidden") == "1"
                            for (c in mn..mx) {
                                if (w != null) sheet.colWidths[c - 1] = w
                                if (hidden) sheet.hiddenCols.add(c - 1)
                            }
                        }
                        "row" -> {
                            rowIdx = (p.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowIdx + 2)) - 1
                            nextCol = 0
                            p.getAttributeValue(null, "ht")?.toFloatOrNull()?.let { sheet.rowHeights[rowIdx] = it }
                            if (p.getAttributeValue(null, "hidden") == "1") sheet.hiddenRows.add(rowIdx)
                        }
                        "c" -> {
                            cellRef = p.getAttributeValue(null, "r")?.let { parseRef(it) } ?: (rowIdx to nextCol)
                            cellType = p.getAttributeValue(null, "t") ?: "n"
                            cellStyle = p.getAttributeValue(null, "s")?.toIntOrNull() ?: 0
                            value.setLength(0)
                        }
                        "v" -> inV = true
                        "is" -> inIs = true
                        "t" -> if (inIs) inT = true
                        "rPh" -> inT = false
                        "mergeCell" -> {
                            val ref = p.getAttributeValue(null, "ref") ?: ""
                            val parts = ref.split(':')
                            if (parts.size == 2) {
                                val a = parseRef(parts[0]); val b = parseRef(parts[1])
                                if (a != null && b != null) sheet.merges.add(intArrayOf(a.first, a.second, b.first, b.second))
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inV || inT) value.append(p.text ?: "")
                    XmlPullParser.END_TAG -> when (local(p.name)) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "is" -> inIs = false
                        "c" -> {
                            val ref = cellRef
                            if (ref != null) {
                                val (r, c) = ref
                                nextCol = c + 1
                                if (r < MAX_ROWS && c < MAX_COLS) {
                                    val raw = value.toString()
                                    val hasStyle = cellStyle != 0 && (xfs.getOrNull(cellStyle)?.let { fills.getOrNull(it.fillId) != null || borders.getOrNull(it.borderId)?.isNotEmpty() == true } == true)
                                    if (raw.isNotEmpty() || hasStyle) {
                                        sheet.rows.getOrPut(r) { TreeMap() }[c] = XCell(raw, cellType, cellStyle)
                                        sheet.maxRow = max(sheet.maxRow, r)
                                        sheet.maxCol = max(sheet.maxCol, c)
                                    }
                                }
                            }
                            cellRef = null
                        }
                    }
                }
                ev = p.next()
            }
            for (m in sheet.merges) {
                sheet.maxRow = max(sheet.maxRow, min(m[2], MAX_ROWS - 1))
                sheet.maxCol = max(sheet.maxCol, min(m[3], MAX_COLS - 1))
            }
        }

        fun display(cell: XCell): Pair<String, Boolean> {
            val xf = xfs.getOrNull(cell.style)
            return when (cell.type) {
                "s" -> (shared.getOrNull(cell.raw.trim().toIntOrNull() ?: -1) ?: "") to false
                "inlineStr", "str" -> cell.raw to false
                "b" -> (if (cell.raw.trim() == "1") "TRUE" else "FALSE") to false
                "e" -> cell.raw to false
                else -> {
                    val d = cell.raw.trim().toDoubleOrNull() ?: return cell.raw to false
                    val id = xf?.numFmtId ?: 0
                    NumberFormatter.format(d, id, numFmts[id], date1904) to true
                }
            }
        }
    }

    private fun buildHtml(sheets: List<Sheet>, x: XlsxRenderer?): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
        sb.append("<meta name='viewport' content='width=device-width,initial-scale=1,minimum-scale=0.2,maximum-scale=6,user-scalable=yes'>")
        sb.append("<style>").append(BASE_CSS)
        val baseFont = x?.fonts?.firstOrNull()
        sb.append(
            """
body{background:#fff;font-family:${cssFont(baseFont?.name) ?: "'Calibri','Carlito',sans-serif"};font-size:${fmt(baseFont?.sizePt ?: 11f)}pt;padding-bottom:110px}
.sheet{display:none}
.sheet.on{display:block}
table.g{border-collapse:separate;border-spacing:0;table-layout:fixed;width:max-content}
table.g td{height:20px;padding:0 3px;white-space:nowrap;overflow:hidden;text-overflow:clip;vertical-align:bottom;
border-right:1px solid #d4d4d4;border-bottom:1px solid #d4d4d4;background:#fff;color:#000}
table.g.nogrid td{border-color:transparent}
table.g td.w{white-space:pre-wrap;word-wrap:break-word}
table.g td.n{text-align:right}
table.g th{background:#f3f3f3;color:#444;font:12px 'Roboto',sans-serif;font-weight:normal;border-right:1px solid #c6c6c6;border-bottom:1px solid #c6c6c6;
padding:0 2px;text-align:center;position:sticky;z-index:2}
table.g thead th{top:0;height:22px}
table.g th.rh{left:0;z-index:1;min-width:42px}
table.g th.cr{left:0;top:0;z-index:3}
.tabs{position:fixed;left:0;right:0;bottom:0;height:44px;background:#f3f3f3;border-top:1px solid #c6c6c6;display:flex;overflow-x:auto;z-index:10;padding-right:80px}
.tabs button{border:none;background:transparent;font:14px 'Roboto',sans-serif;color:#333;padding:0 18px;white-space:nowrap;border-right:1px solid #d0d0d0}
.tabs button.on{background:#fff;color:#217346;font-weight:bold;border-bottom:3px solid #217346}
.more{font:12px sans-serif;color:#666;padding:8px}
"""
        )
        if (x != null) {
            for ((i, xf) in x.xfs.withIndex()) {
                val css = StringBuilder()
                x.fonts.getOrNull(xf.fontId)?.let { f ->
                    if (f.bold) css.append("font-weight:bold;")
                    if (f.italic) css.append("font-style:italic;")
                    val deco = listOfNotNull(if (f.underline) "underline" else null, if (f.strike) "line-through" else null)
                    if (deco.isNotEmpty()) css.append("text-decoration:${deco.joinToString(" ")};")
                    if (f.sizePt != null && f.sizePt != baseFont?.sizePt) css.append("font-size:${fmt(f.sizePt)}pt;")
                    if (f.color != null && f.color != "#000000") css.append("color:${f.color};")
                    if (f.name != null && f.name != baseFont?.name) cssFont(f.name)?.let { css.append("font-family:$it;") }
                }
                x.fills.getOrNull(xf.fillId)?.let { css.append("background:$it;") }
                x.borders.getOrNull(xf.borderId)?.let { css.append(it) }
                when (xf.hAlign) {
                    "center", "centerContinuous" -> css.append("text-align:center;")
                    "right" -> css.append("text-align:right;")
                    "left" -> css.append("text-align:left;")
                    "justify", "distributed" -> css.append("text-align:justify;")
                }
                when (xf.vAlign) {
                    "center" -> css.append("vertical-align:middle;")
                    "top" -> css.append("vertical-align:top;")
                }
                if (xf.indent > 0) css.append("padding-left:${3 + xf.indent * 9}px;")
                if (css.isNotEmpty()) sb.append("table.g td.s$i{").append(css).append("}\n")
            }
        }
        sb.append("</style></head><body>")

        for ((si, sheet) in sheets.withIndex()) {
            sb.append("<div class='sheet").append(if (si == 0) " on" else "").append("' id='s$si'>")
            renderSheet(sheet, x, sb)
            sb.append("</div>")
        }
        sb.append("<div class='tabs'>")
        for ((si, sheet) in sheets.withIndex()) {
            sb.append("<button class='").append(if (si == 0) "on" else "").append("' onclick='show($si)'>")
                .append(esc(sheet.name)).append("</button>")
        }
        sb.append("</div>")
        sb.append(
            """<script>
function show(i){var s=document.querySelectorAll('.sheet'),b=document.querySelectorAll('.tabs button');
for(var k=0;k<s.length;k++){s[k].className='sheet'+(k==i?' on':'');b[k].className=(k==i?'on':'');}window.scrollTo(0,0);}
</script>"""
        )
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun colPx(sheet: Sheet, c: Int): Float {
        val chars = sheet.colWidths[c] ?: sheet.defaultColWidthChars
        return (chars * 7f + 5f).coerceAtLeast(8f)
    }

    private fun renderSheet(sheet: Sheet, x: XlsxRenderer?, sb: StringBuilder) {
        // Always show a little empty grid beyond the data, like Excel does.
        val lastCol = min(max(sheet.maxCol + 4, 12), MAX_COLS - 1)
        // Keep the page responsive on huge sheets: cap the number of rendered cells.
        val lastRow = min(min(max(sheet.maxRow + 20, 49), MAX_ROWS - 1), MAX_CELLS / (lastCol + 1))

        val covered = HashSet<Long>()
        val spanAt = HashMap<Long, IntArray>()
        fun key(r: Int, c: Int) = r.toLong() * 100000L + c
        for (m in sheet.merges) {
            val (r1, c1, r2, c2) = listOf(m[0], m[1], min(m[2], lastRow), min(m[3], lastCol))
            if (r1 > lastRow || c1 > lastCol) continue
            spanAt[key(r1, c1)] = intArrayOf(r2 - r1 + 1, c2 - c1 + 1)
            for (r in r1..r2) for (c in c1..c2) if (r != r1 || c != c1) covered.add(key(r, c))
        }

        sb.append("<table class='g").append(if (sheet.showGrid) "" else " nogrid").append("'><colgroup><col style='width:46px'>")
        for (c in 0..lastCol) {
            val w = if (c in sheet.hiddenCols) 0f else colPx(sheet, c)
            sb.append("<col style='width:${fmt(w)}px'>")
        }
        sb.append("</colgroup><thead><tr><th class='cr'></th>")
        for (c in 0..lastCol) sb.append("<th>").append(if (c in sheet.hiddenCols) "" else colLetters(c)).append("</th>")
        sb.append("</tr></thead><tbody>")

        for (r in 0..lastRow) {
            if (r in sheet.hiddenRows) continue
            val htPt = sheet.rowHeights[r] ?: sheet.defaultRowHeightPt
            val htPx = htPt * 4f / 3f
            sb.append("<tr style='height:${fmt(htPx)}px'><th class='rh'>").append(r + 1).append("</th>")
            val cells = sheet.rows[r]
            var c = 0
            while (c <= lastCol) {
                val k = key(r, c)
                if (k in covered) { c++; continue }
                val cell = cells?.get(c)
                val span = spanAt[k]
                val classes = StringBuilder()
                var text = ""
                var isNum = false
                if (cell != null && x != null) {
                    val d = x.display(cell)
                    text = d.first; isNum = d.second
                    if (cell.style != 0) classes.append(" s").append(cell.style)
                    if (x.xfs.getOrNull(cell.style)?.wrap == true) classes.append(" w")
                } else if (cell != null) {
                    text = cell.raw
                    isNum = cell.type == "n"
                }
                if (isNum) classes.append(" n")
                if (cell?.type == "b" || cell?.type == "e") classes.append("\" style=\"text-align:center")

                var colspan = span?.get(1) ?: 1
                val rowspan = span?.get(0) ?: 1
                // Excel lets plain left-aligned text run across empty neighbours.
                if (span == null && text.isNotEmpty() && !isNum && x?.xfs?.getOrNull(cell?.style ?: 0)?.let { it.wrap || (it.hAlign != null && it.hAlign != "left" && it.hAlign != "general") } != true) {
                    val font = x?.fonts?.getOrNull(x.xfs.getOrNull(cell?.style ?: 0)?.fontId ?: 0)
                    val charPx = (font?.sizePt ?: 11f) * 0.62f * 4f / 3f
                    val needed = text.length * charPx + 6f
                    var width = colPx(sheet, c)
                    var next = c + 1
                    while (width < needed && next <= lastCol) {
                        val nk = key(r, next)
                        val nc = cells?.get(next)
                        if (nk in covered || spanAt.containsKey(nk) || (nc != null && nc.raw.isNotEmpty())) break
                        if (nc != null && nc.style != 0) break
                        width += colPx(sheet, next)
                        next++
                    }
                    colspan = next - c
                }
                sb.append("<td")
                if (classes.isNotEmpty()) sb.append(" class=\"").append(classes.toString().trim()).append("\"")
                if (colspan > 1) sb.append(" colspan='$colspan'")
                if (rowspan > 1) sb.append(" rowspan='$rowspan'")
                sb.append(">").append(esc(text)).append("</td>")
                c += colspan
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table>")
        if (sheet.maxRow > lastRow || sheet.maxCol >= MAX_COLS - 1) {
            sb.append("<div class='more'>Showing the first ${lastRow + 1} rows and ${lastCol + 1} columns.</div>")
        }
    }

    private fun renderCsv(file: File): String {
        val text = readTextFile(file)
        val firstLine = text.lineSequence().firstOrNull() ?: ""
        val sep = when {
            file.extension.equals("tsv", true) || firstLine.count { it == '\t' } > firstLine.count { it == ',' } -> '\t'
            firstLine.count { it == ';' } > firstLine.count { it == ',' } -> ';'
            else -> ','
        }
        val sheet = Sheet(file.nameWithoutExtension)
        var r = 0
        var c = 0
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun endField() {
            if (r < MAX_ROWS && c < MAX_COLS && field.isNotEmpty()) {
                val v = field.toString()
                val type = if (v.trim().toDoubleOrNull() != null) "n" else "str"
                sheet.rows.getOrPut(r) { TreeMap() }[c] = XCell(v, type, 0)
                sheet.maxRow = max(sheet.maxRow, r); sheet.maxCol = max(sheet.maxCol, c)
                val w = sheet.colWidths[c] ?: 8.43f
                sheet.colWidths[c] = min(max(w, v.length * 1.1f), 60f)
            }
            field.setLength(0); c++
        }
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                sep -> endField()
                '\r' -> {}
                '\n' -> { endField(); r++; c = 0 }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || c > 0) endField()
        return buildHtml(listOf(sheet), null)
    }

    // ───────────────────────────── Number formats ─────────────────────────────

    internal object NumberFormatter {
        private val BUILTIN = mapOf(
            1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%",
            11 to "0.00E+00", 12 to "# ?/?", 13 to "# ??/??", 14 to "dd-mm-yyyy", 15 to "d-mmm-yy", 16 to "d-mmm",
            17 to "mmm-yy", 18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss",
            22 to "dd-mm-yyyy h:mm", 37 to "#,##0 ;(#,##0)", 38 to "#,##0 ;[Red](#,##0)",
            39 to "#,##0.00;(#,##0.00)", 40 to "#,##0.00;[Red](#,##0.00)", 45 to "mm:ss", 46 to "[h]:mm:ss",
            47 to "mmss.0", 48 to "##0.0E+0", 49 to "@"
        )

        fun format(v: Double, id: Int, custom: String?, date1904: Boolean): String {
            val code = custom ?: BUILTIN[id] ?: return general(v)
            if (code.equals("General", true) || code.isBlank()) return general(v)
            val sections = splitSections(code)
            val section = when {
                v < 0 && sections.size > 1 -> sections[1]
                v == 0.0 && sections.size > 2 -> sections[2]
                else -> sections[0]
            }
            val useAbs = v < 0 && sections.size > 1
            val clean = section.replace(Regex("\\[(Red|Black|Blue|Green|Yellow|Cyan|Magenta|White|Color\\s*\\d+)]", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\[\\$([^\\]-]*)(-[^\\]]*)?]")) { it.groupValues[1] }
            if (isDate(clean)) return formatDate(v, clean, date1904)
            return formatNumber(if (useAbs) abs(v) else v, clean)
        }

        private fun splitSections(code: String): List<String> {
            val out = ArrayList<String>()
            val cur = StringBuilder()
            var q = false
            for (ch in code) {
                if (ch == '"') q = !q
                if (ch == ';' && !q) { out.add(cur.toString()); cur.setLength(0) } else cur.append(ch)
            }
            out.add(cur.toString())
            return out
        }

        private fun stripQuoted(s: String) = s.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\\\."), "")

        fun isDate(code: String): Boolean {
            val s = stripQuoted(code).lowercase()
            if (s.contains("0") || s.contains("#")) return s.contains("ss.0") || false
            return Regex("[ydhms]").containsMatchIn(s)
        }

        fun general(v: Double): String {
            if (v == floor(v) && abs(v) < 1e15) return v.toLong().toString()
            val a = abs(v)
            if (a != 0.0 && (a < 1e-9 || a >= 1e11)) return "%.5E".format(Locale.US, v).replace(Regex("\\.?0+E"), "E")
            var s = "%.10f".format(Locale.US, v).trimEnd('0').trimEnd('.')
            // Excel General shows at most ~11 characters.
            if (s.length > 12) {
                val intDigits = s.substringBefore('.').length
                val decimals = (11 - intDigits).coerceAtLeast(0)
                s = "%.${decimals}f".format(Locale.US, v).trimEnd('0').trimEnd('.')
            }
            return s
        }

        private fun formatNumber(v0: Double, code: String): String {
            if (code.trim() == "@") return general(v0)
            var v = v0
            val bare = stripQuoted(code)
            val percent = bare.contains('%')
            if (percent) v *= 100
            if (bare.contains("E+", true) || bare.contains("E-", true)) {
                val decimals = Regex("0\\.(0+)E", RegexOption.IGNORE_CASE).find(bare)?.groupValues?.get(1)?.length ?: 2
                return "%.${decimals}E".format(Locale.US, v).replace("E", "E+").replace("E+-", "E-")
            }
            val numPart = Regex("[#0,.?]+").findAll(bare).maxByOrNull { it.value.count { c -> c == '0' || c == '#' } }?.value
                ?: return code.replace("\"", "")
            val thousands = numPart.contains(',') && numPart.indexOf(',') < (numPart.indexOf('.').takeIf { it >= 0 } ?: numPart.length)
            val decimals = numPart.substringAfter('.', "").count { it == '0' || it == '#' || it == '?' }
            val minDecimals = numPart.substringAfter('.', "").count { it == '0' }
            var num = String.format(Locale.US, if (thousands) "%,.${decimals}f" else "%.${decimals}f", v)
            if (decimals > minDecimals && num.contains('.')) {
                val trimmable = decimals - minDecimals
                var k = 0
                while (k < trimmable && num.endsWith("0")) { num = num.dropLast(1); k++ }
                if (num.endsWith(".")) num = num.dropLast(1)
            }
            // Re-insert literal prefix/suffix (currency symbols, units, quoted text).
            val idx = code.indexOf(numPart)
            val prefix = literal(code.substring(0, max(idx, 0)))
            val suffix = literal(if (idx >= 0) code.substring(idx + numPart.length) else "")
            return prefix + num + suffix
        }

        private fun literal(s: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val ch = s[i]
                when {
                    ch == '"' -> { val end = s.indexOf('"', i + 1); if (end > i) { sb.append(s, i + 1, end); i = end } }
                    ch == '\\' && i + 1 < s.length -> { sb.append(s[i + 1]); i++ }
                    ch == '_' -> { sb.append(' '); i++ }
                    ch == '*' -> i++
                    else -> sb.append(ch)
                }
                i++
            }
            return sb.toString()
        }

        fun formatDate(serial: Double, code: String, date1904: Boolean): String {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
            cal.clear()
            var days = floor(serial).toInt()
            if (date1904) {
                cal.set(1904, Calendar.JANUARY, 1)
            } else {
                // Excel's 1900 system: serial 1 = 1900-01-01 and includes the fictitious 1900-02-29.
                cal.set(1899, Calendar.DECEMBER, 31)
                if (days >= 60) days -= 1
            }
            cal.add(Calendar.DAY_OF_MONTH, days)
            val ms = ((serial - floor(serial)) * 86_400_000.0).roundToInt()
            cal.add(Calendar.MILLISECOND, ms)
            val pattern = toJavaPattern(code)
            return try {
                SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(cal.time)
            } catch (e: Exception) {
                SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(cal.time)
            }
        }

        private fun toJavaPattern(code: String): String {
            val sb = StringBuilder()
            val ampm = code.contains("AM/PM", true) || code.contains("A/P", true)
            var i = 0
            var lastWasHour = false
            val s = code.replace(Regex("\\[[hms]+]", RegexOption.IGNORE_CASE)) { it.value.substring(1, it.value.length - 1) }
            fun run(ch: Char): Int { var n = 0; while (i + n < s.length && s[i + n].equals(ch, true)) n++; return n }
            while (i < s.length) {
                val ch = s[i]
                when {
                    s.startsWith("AM/PM", i, true) -> { sb.append("a"); i += 5; continue }
                    s.startsWith("A/P", i, true) -> { sb.append("a"); i += 3; continue }
                    ch == '"' -> {
                        val end = s.indexOf('"', i + 1).let { if (it < 0) s.length else it }
                        sb.append('\'').append(s.substring(i + 1, end).replace("'", "''")).append('\'')
                        i = end + 1; continue
                    }
                    ch == '\\' && i + 1 < s.length -> { sb.append('\'').append(s[i + 1]).append('\''); i += 2; continue }
                    ch.equals('y', true) -> { val n = run('y'); sb.append(if (n <= 2) "yy" else "yyyy"); i += n; lastWasHour = false; continue }
                    ch.equals('d', true) -> { val n = run('d'); sb.append(when (n) { 1 -> "d"; 2 -> "dd"; 3 -> "EEE"; else -> "EEEE" }); i += n; lastWasHour = false; continue }
                    ch.equals('h', true) -> { val n = run('h'); sb.append(if (ampm) (if (n >= 2) "hh" else "h") else (if (n >= 2) "HH" else "H")); i += n; lastWasHour = true; continue }
                    ch.equals('s', true) -> { val n = run('s'); sb.append(if (n >= 2) "ss" else "s"); i += n; lastWasHour = false; continue }
                    ch.equals('m', true) -> {
                        val n = run('m')
                        // "m" after hours or before seconds means minutes.
                        val rest = s.substring(i + n).trimStart(':', ' ', '.')
                        val minutes = (lastWasHour || rest.startsWith("s", true)) && n <= 2
                        sb.append(if (minutes) (if (n >= 2) "mm" else "m") else when (n) { 1 -> "M"; 2 -> "MM"; 3 -> "MMM"; 4 -> "MMMM"; else -> "MMMMM" })
                        i += n; lastWasHour = false; continue
                    }
                    ch == '.' && i + 1 < s.length && s[i + 1] == '0' -> { var n = 0; i++; while (i < s.length && s[i] == '0') { n++; i++ }; sb.append('.').append("S".repeat(n)); continue }
                    ch.isLetter() -> { sb.append('\'').append(ch).append('\'') }
                    ch == '\'' -> sb.append("''")
                    else -> sb.append(ch)
                }
                i++
            }
            return sb.toString()
        }
    }

    // ───────────────────────────── PPTX ─────────────────────────────

    private class PptxRenderer(val source: File, val outDir: File) {
        lateinit var zip: ZipFile
        val media = HashMap<String, String?>()
        /** Placeholder frames inherited from the slide layout / master, keyed "type:x" and "idx:n". */
        var placeholders: Map<String, XNode> = emptyMap()

        private fun phKeys(ph: XNode?): List<String> {
            if (ph == null) return emptyList()
            val keys = ArrayList<String>()
            ph.attr("idx")?.let { keys.add("idx:$it") }
            val type = ph.attr("type") ?: "body"
            keys.add("type:$type")
            if (type == "ctrTitle") keys.add("type:title")
            if (type == "subTitle") keys.add("type:body")
            return keys
        }

        private fun collect(tree: XNode?, into: MutableMap<String, XNode>) {
            tree ?: return
            for (sp in tree.findAll("sp")) {
                val ph = sp.find("nvPr")?.child("ph") ?: continue
                val xfrm = sp.child("spPr")?.child("xfrm") ?: continue
                for (k in phKeys(ph)) if (!into.containsKey(k)) into[k] = xfrm
            }
        }

        private fun loadPlaceholders(slideRels: Map<String, String>): Map<String, XNode> {
            val map = HashMap<String, XNode>()
            val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayouts/") } ?: return map
            collect(zip.xml(layoutPath)?.find("spTree"), map)
            val lRels = zip.rels(layoutPath.substringBeforeLast('/') + "/_rels/" + layoutPath.substringAfterLast('/') + ".rels", layoutPath.substringBeforeLast('/'))
            lRels.values.firstOrNull { it.contains("slideMasters/") }?.let { collect(zip.xml(it)?.find("spTree"), map) }
            return map
        }

        fun render(): String {
            zip = ZipFile(source)
            zip.use {
                val pres = zip.xml("ppt/presentation.xml") ?: throw IllegalStateException("No presentation")
                val presRels = zip.rels("ppt/_rels/presentation.xml.rels", "ppt")
                val sz = pres.find("sldSz")
                val w = emuToPx(sz?.attr("cx")).takeIf { it > 0 } ?: 960f
                val h = emuToPx(sz?.attr("cy")).takeIf { it > 0 } ?: 540f
                val slidePaths = pres.find("sldIdLst")?.kids("sldId")?.mapNotNull { presRels[it.rel()] } ?: emptyList()

                val sb = StringBuilder()
                sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
                sb.append("<meta name='viewport' content='width=${(w + 24).roundToInt()},minimum-scale=0.1,maximum-scale=8,user-scalable=yes'>")
                sb.append("<style>").append(BASE_CSS)
                sb.append(
                    """
body{background:#2b2b2e;padding:12px 0 120px;font-family:'Calibri','Carlito',sans-serif}
.slide{position:relative;width:${fmt(w)}px;height:${fmt(h)}px;margin:0 auto 16px;background:#fff;overflow:hidden;box-shadow:0 2px 8px rgba(0,0,0,.5)}
.sp{position:absolute;overflow:hidden}
.sp p{margin:0;line-height:1.1}
.num{color:#bbb;font:12px sans-serif;text-align:center;margin:-10px 0 10px}
table.pt{border-collapse:collapse;width:100%;height:100%}
table.pt td{border:1px solid #fff;background:#e8ebf5;padding:4px 6px;font-size:14pt;vertical-align:top}
"""
                )
                sb.append("</style></head><body>")
                for ((i, path) in slidePaths.withIndex()) {
                    val slide = zip.xml(path) ?: continue
                    val rels = zip.rels(path.substringBeforeLast('/') + "/_rels/" + path.substringAfterLast('/') + ".rels", path.substringBeforeLast('/'))
                    placeholders = loadPlaceholders(rels)
                    val bg = slide.find("bg")?.find("srgbClr")?.attr("val")?.let { "#$it" }
                    sb.append("<div class='slide'").append(if (bg != null) " style='background:$bg'" else "").append(">")
                    slide.find("spTree")?.let { renderTree(it, rels, sb, Mapper(0f, 0f, 1f, 1f, 0f, 0f), w, h) }
                    sb.append("</div><div class='num'>").append(i + 1).append(" / ").append(slidePaths.size).append("</div>")
                }
                sb.append("</body></html>")
                return sb.toString()
            }
        }

        /** Maps child coordinates of a group into slide coordinates. */
        class Mapper(val offX: Float, val offY: Float, val sx: Float, val sy: Float, val chX: Float, val chY: Float) {
            fun x(v: Float) = offX + (v - chX) * sx
            fun y(v: Float) = offY + (v - chY) * sy
        }

        private fun renderTree(tree: XNode, rels: Map<String, String>, sb: StringBuilder, map: Mapper, slideW: Float, slideH: Float) {
            var flowY = slideH * 0.08f
            for (n in tree.children) {
                when (n.name) {
                    "grpSp" -> {
                        val xfrm = n.child("grpSpPr")?.child("xfrm")
                        if (xfrm == null) { renderTree(n, rels, sb, map, slideW, slideH); continue }
                        val off = xfrm.child("off"); val ext = xfrm.child("ext")
                        val chOff = xfrm.child("chOff"); val chExt = xfrm.child("chExt")
                        val cw = emuToPx(chExt?.attr("cx")).takeIf { it > 0 } ?: 1f
                        val ch = emuToPx(chExt?.attr("cy")).takeIf { it > 0 } ?: 1f
                        val sx = emuToPx(ext?.attr("cx")) / cw * map.sx
                        val sy = emuToPx(ext?.attr("cy")) / ch * map.sy
                        renderTree(n, rels, sb, Mapper(map.x(emuToPx(off?.attr("x"))), map.y(emuToPx(off?.attr("y"))), sx, sy,
                            emuToPx(chOff?.attr("x")), emuToPx(chOff?.attr("y"))), slideW, slideH)
                    }
                    "sp", "pic", "graphicFrame", "cxnSp" -> {
                        val ph = n.find("nvPr")?.child("ph")
                        val phType = ph?.let { it.attr("type") ?: "body" }
                        val xfrm = (n.child("spPr") ?: n.child("grpSpPr"))?.child("xfrm") ?: n.child("xfrm")
                            ?: phKeys(ph).firstNotNullOfOrNull { placeholders[it] }
                        val style = StringBuilder()
                        if (xfrm != null) {
                            val off = xfrm.child("off"); val ext = xfrm.child("ext")
                            val x = map.x(emuToPx(off?.attr("x"))); val y = map.y(emuToPx(off?.attr("y")))
                            val w = emuToPx(ext?.attr("cx")) * map.sx; val h = emuToPx(ext?.attr("cy")) * map.sy
                            style.append("left:${fmt(x)}px;top:${fmt(y)}px;width:${fmt(w)}px;height:${fmt(h)}px;")
                            xfrm.attr("rot")?.toFloatOrNull()?.let { if (it != 0f) style.append("transform:rotate(${fmt(it / 60000f)}deg);") }
                        } else {
                            // Placeholder that inherits its frame from the layout: stack it in reading order.
                            val isTitle = n.find("ph")?.attr("type")?.let { it == "title" || it == "ctrTitle" } == true
                            val hh = if (isTitle) slideH * 0.18f else slideH * 0.6f
                            style.append("left:${fmt(slideW * 0.07f)}px;top:${fmt(flowY)}px;width:${fmt(slideW * 0.86f)}px;min-height:${fmt(hh)}px;overflow:visible;")
                            flowY += hh + slideH * 0.03f
                        }
                        val spPr = n.child("spPr")
                        spPr?.child("solidFill")?.child("srgbClr")?.attr("val")?.let { style.append("background:#$it;") }
                        spPr?.child("ln")?.let { ln ->
                            ln.child("solidFill")?.child("srgbClr")?.attr("val")?.let {
                                val lw = ((ln.attr("w")?.toFloatOrNull() ?: 12700f) / 12700f).coerceAtLeast(1f)
                                style.append("border:${fmt(lw)}px solid #$it;")
                            }
                        }
                        if (spPr?.child("prstGeom")?.attr("prst") == "ellipse") style.append("border-radius:50%;")
                        sb.append("<div class='sp' style=\"").append(style).append("\">")
                        when (n.name) {
                            "pic" -> {
                                val embed = n.find("blip")?.rel("embed")
                                val src = embed?.let { rels[it] }?.let { extractMedia(zip, it, outDir, media) }
                                if (src != null) sb.append("<img src=\"").append(esc(src)).append("\" style='width:100%;height:100%;object-fit:fill'>")
                            }
                            "graphicFrame" -> n.find("tbl")?.let { renderPptTable(it, sb) }
                            else -> n.child("txBody")?.let { renderText(it, sb, phType) }
                        }
                        sb.append("</div>")
                    }
                }
            }
        }

        private fun renderText(body: XNode, sb: StringBuilder, phType: String? = null) {
            // Typical Office theme defaults for text that inherits its size from the master.
            val defaultSize = when (phType) { "ctrTitle" -> 44f; "title" -> 40f; "subTitle" -> 24f; "body", "obj" -> 24f; null -> 18f; else -> 14f }
            val defaultAlign = if (phType == "ctrTitle" || phType == "subTitle") "center" else "left"
            val anchor = body.child("bodyPr")?.attr("anchor") ?: when (phType) { "ctrTitle" -> "b"; "title" -> "ctr"; else -> null }
            val justify = when (anchor) { "ctr" -> "center"; "b" -> "flex-end"; else -> "flex-start" }
            sb.append("<div style='display:flex;flex-direction:column;justify-content:$justify;height:100%;padding:4px 8px'>")
            for (p in body.kids("p")) {
                val pPr = p.child("pPr")
                val align = when (pPr?.attr("algn")) { "ctr" -> "center"; "r" -> "right"; "just" -> "justify"; "l" -> "left"; else -> defaultAlign }
                val bullet = pPr?.child("buChar")?.attr("char")
                val lvl = pPr?.attr("lvl")?.toIntOrNull() ?: 0
                sb.append("<p style='text-align:$align;margin-left:${lvl * 24}px'>")
                if (bullet != null) sb.append(esc(bullet)).append(" ")
                var any = false
                for (r in p.children) {
                    when (r.name) {
                        "r", "fld" -> {
                            val rPr = r.child("rPr")
                            val css = StringBuilder()
                            rPr?.attr("sz")?.toFloatOrNull()?.let { css.append("font-size:${fmt(it / 100f)}pt;") } ?: css.append("font-size:${fmt(defaultSize)}pt;")
                            if (rPr?.attr("b") == "1") css.append("font-weight:bold;")
                            if (rPr?.attr("i") == "1") css.append("font-style:italic;")
                            if (rPr?.attr("u").let { it != null && it != "none" }) css.append("text-decoration:underline;")
                            rPr?.child("solidFill")?.child("srgbClr")?.attr("val")?.let { css.append("color:#$it;") }
                            rPr?.child("latin")?.attr("typeface")?.let { tf -> if (!tf.startsWith("+")) cssFont(tf)?.let { css.append("font-family:$it;") } }
                            sb.append("<span style=\"").append(css).append("\">").append(esc(r.child("t")?.textValue ?: "")).append("</span>")
                            any = true
                        }
                        "br" -> sb.append("<br>")
                    }
                }
                if (!any) sb.append("&nbsp;")
                sb.append("</p>")
            }
            sb.append("</div>")
        }

        private fun renderPptTable(tbl: XNode, sb: StringBuilder) {
            sb.append("<table class='pt'>")
            for (tr in tbl.kids("tr")) {
                sb.append("<tr>")
                for (tc in tr.kids("tc")) {
                    if (tc.attr("hMerge") == "1" || tc.attr("vMerge") == "1") continue
                    sb.append("<td")
                    tc.attr("gridSpan")?.let { sb.append(" colspan='$it'") }
                    tc.attr("rowSpan")?.let { sb.append(" rowspan='$it'") }
                    tc.child("tcPr")?.child("solidFill")?.child("srgbClr")?.attr("val")?.let { sb.append(" style='background:#$it'") }
                    sb.append(">")
                    tc.child("txBody")?.let { renderText(it, sb, "table") }
                    sb.append("</td>")
                }
                sb.append("</tr>")
            }
            sb.append("</table>")
        }
    }
}
