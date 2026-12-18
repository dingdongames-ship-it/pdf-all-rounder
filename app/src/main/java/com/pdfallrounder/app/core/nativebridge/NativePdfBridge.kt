package com.pdfallrounder.app.core.nativebridge

import android.graphics.Bitmap

/**
 * JNI bridge to the native PDFium engine.
 * Revised for Clean Architecture as per Phase 1 stabilization plan.
 */
object NativePdfBridge {

    /** Error code returned by [nativeGetLastError] when no error occurred. */
    const val ERR_SUCCESS = 0
    const val ERR_UNKNOWN = 1
    const val ERR_FILE = 2
    const val ERR_FORMAT = 3
    const val ERR_PASSWORD = 4
    const val ERR_SECURITY = 5
    const val ERR_PAGE = 6

    init {
        // In this project, the native lib is called pdf_all_rounder_native
        System.loadLibrary("pdf_all_rounder_native")
    }

    /** Initialise the PDFium library. Must be called once before any other function. */
    external fun nativeInitLibrary()

    /** Destroy the PDFium library. Call during application shutdown. */
    external fun nativeDestroyLibrary()

    // ── Document ──

    /**
     * Open a PDF document from the given [path].
     * @return A native handle (opaque pointer) or `0L` on failure.
     */
    external fun nativeOpenDocument(path: String): Long

    /**
     * @return The number of pages in the document, or `0` if [docHandle] is invalid.
     */
    external fun nativeGetPageCount(docHandle: Long): Int

    /** Close the document and release all associated native resources. */
    external fun nativeCloseDocument(docHandle: Long)

    // ── Page ──

    /**
     * Load a single page from the document.
     * @return A native page handle, or `0L` on failure.
     */
    external fun nativeLoadPage(docHandle: Long, pageIndex: Int): Long

    /**
     * Get the page size packed into a single [Long].
     * Unpack with `(size shr 32).toInt()` for width and `(size and 0xFFFF_FFFFL).toInt()` for height.
     */
    external fun nativeGetPageSize(pageHandle: Long): Long

    /**
     * Render a page into a BGRA byte array.
     * @return A 4‑byte‑per‑pixel BGRA bitmap, or `null` on failure.
     */
    external fun nativeRenderPageBitmap(
        docHandle: Long,
        pageHandle: Long,
        width: Int,
        height: Int
    ): ByteArray?

    /**
     * Render a page directly into a Kotlin [Bitmap].
     * This is much more efficient as it avoids a ByteArray copy.
     */
    external fun nativeRenderPageToBitmap(
        pageHandle: Long,
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        sizeX: Int,
        sizeY: Int,
        rotate: Int,
        flags: Int
    ): Boolean

    /** Close a single page and release its native resources. */
    external fun nativeClosePage(pageHandle: Long)

    // ── Diagnostics ──

    /** Returns the last PDFium error code. */
    external fun nativeGetLastError(): Int

    /** Returns the version string of the linked PDFium library. */
    external fun nativeGetVersion(): String

    // ── Annotation Save ──

    /**
     * Insert a freehand path stroke into a page.
     * @param points Interleaved float array: [x0, y0, x1, y1, ...]
     */
    external fun nativeInsertPathStroke(
        docHandle: Long,
        pageIndex: Int,
        points: FloatArray,
        color: Int,
        strokeWidth: Float
    ): Boolean

    /**
     * Insert a text box annotation into a page.
     * @param text The text content to render.
     * @param x X position in PDF coordinates.
     * @param y Y position in PDF coordinates.
     * @param textSize Font size in PDF units.
     * @param color ARGB color value.
     */
    external fun nativeInsertText(
        docHandle: Long,
        pageIndex: Int,
        text: String,
        x: Float,
        y: Float,
        textSize: Float,
        color: Int
    ): Boolean

    /**
     * Insert a filled highlight rectangle into a page.
     */
    external fun nativeInsertHighlight(
        docHandle: Long,
        pageIndex: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        color: Int
    ): Boolean

    /**
     * Insert an underline — a thin stroked line just below the text baseline.
     */
    external fun nativeInsertUnderline(
        docHandle: Long,
        pageIndex: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        color: Int,
        strokeWidth: Float
    ): Boolean

    /**
     * Insert a strikethrough — a thin stroked line through the middle of the text.
     */
    external fun nativeInsertStrikethrough(
        docHandle: Long,
        pageIndex: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        color: Int,
        strokeWidth: Float
    ): Boolean

    /**
     * Insert a watermark (semi-transparent text) diagonally across the page.
     */
    external fun nativeInsertWatermark(
        docHandle: Long,
        pageIndex: Int,
        text: String,
        color: Int,
        fontSize: Float
    ): Boolean

    /**
     * Insert an image into a page.
     * @param pixels BGRA pixel data.
     */
    external fun nativeInsertImage(
        docHandle: Long,
        pageIndex: Int,
        pixels: ByteArray,
        width: Int,
        height: Int,
        x: Float,
        y: Float,
        drawWidth: Float,
        drawHeight: Float
    ): Boolean

    /**
     * Save the current document state to a new file via FPDF_SaveAsCopy.
     * The original document handle remains valid after saving.
     */
    external fun nativeSaveCopy(
        docHandle: Long,
        outputPath: String
    ): Boolean

    // ── Text Extraction & Search ──

    /**
     * Load a text page for text extraction.
     * @return A native text page handle, or `0L` on failure.
     */
    external fun nativeLoadTextPage(docHandle: Long, pageIndex: Int): Long

    /**
     * Extract all text from a text page as a [String].
     */
    external fun nativeGetPageText(textPageHandle: Long): String

    /**
     * Search for [query] within a text page.
     * @return Flat int array: [charIndex0, charCount0, charIndex1, charCount1, ...]
     *         or empty array if no matches.
     */
    external fun nativeSearchText(textPageHandle: Long, query: String): IntArray

    /** Close a text page and release its native resources. */
    external fun nativeCloseTextPage(textPageHandle: Long)

    /**
     * Get bounding box rectangles for search results.
     * @param searchResults Flat int array of [charIndex, charCount] pairs (from nativeSearchText).
     * @return Flat float array of [left, top, right, bottom] for each match,
     *         or empty array if no valid rects.
     */
    external fun nativeGetSearchRects(textPageHandle: Long, searchResults: IntArray): FloatArray

    // ── PDF Creation (Scanner) ──

    /** Create a new, empty PDF document. */
    external fun nativeCreateEmptyDocument(): Long

    /**
     * Add a page to the document containing a full-page image.
     * @param pixels BGRA pixel data (4 bytes per pixel, width*height total)
     */
    external fun nativeAddPageFromImage(
        docHandle: Long,
        widthPx: Int,
        heightPx: Int,
        pixels: ByteArray
    ): Boolean

    /**
     * Save a newly created document and close it.
     * Document handle is invalid after this call.
     */
    external fun nativeSaveNewDocument(
        docHandle: Long,
        outputPath: String
    ): Boolean

    // ── Page Management ──

    /**
     * Delete a page from the document by index.
     * Subsequent pages shift down.
     */
    external fun nativeDeletePage(docHandle: Long, pageIndex: Int): Boolean

    /**
     * Rotate all objects on a page by [degrees] (90, 180, or 270).
     * Rotation is performed around the page center.
     */
    external fun nativeRotatePage(docHandle: Long, pageIndex: Int, degrees: Int): Boolean

    /**
     * Export selected pages from the source document into a new PDF.
     * @param pageIndices Zero-based page indices in the desired output order.
     * @param outputPath Absolute path to save the new PDF.
     * @return true on success. Source document is NOT modified.
     */
    external fun nativeExportPages(
        docHandle: Long,
        pageIndices: IntArray,
        outputPath: String
    ): Boolean

    // ── Wave 1 tools: flatten, crop, JPEG page insert, rotation, page subset ──

    /** [nativeFlattenPage] result: the page could not be loaded or flattened. */
    const val FLATTEN_FAIL = 0

    /** [nativeFlattenPage] result: annotations / form fields were flattened into content. */
    const val FLATTEN_SUCCESS = 1

    /** [nativeFlattenPage] result: the page had nothing to flatten. */
    const val FLATTEN_NOTHINGTODO = 2

    /**
     * Flatten the annotations and form fields of one page into its content
     * (`FPDFPage_Flatten(page, FLAT_PRINT)`). The page is closed afterwards.
     * @return [FLATTEN_FAIL], [FLATTEN_SUCCESS] or [FLATTEN_NOTHINGTODO].
     */
    external fun nativeFlattenPage(docHandle: Long, pageIndex: Int): Int

    /**
     * Set the page's /CropBox in unrotated PDF user space (points).
     * @return false if the document/page is invalid or the rect is empty or non-finite.
     */
    external fun nativeSetCropBox(
        docHandle: Long,
        pageIndex: Int,
        left: Float,
        bottom: Float,
        right: Float,
        top: Float
    ): Boolean

    /**
     * Insert a new page of [widthPt] x [heightPt] points at [index] (0..pageCount) whose
     * only content is the given JPEG, scaled to fill the page. The JPEG is embedded
     * as-is (DCTDecode); no text or other objects are added.
     * @return false on any failure, in which case the page count is unchanged.
     */
    external fun nativeInsertJpegPage(
        docHandle: Long,
        index: Int,
        widthPt: Float,
        heightPt: Float,
        jpeg: ByteArray
    ): Boolean

    /**
     * @return The page's /Rotate in degrees (0, 90, 180 or 270), or -1 on failure.
     */
    external fun nativeGetPageRotation(docHandle: Long, pageIndex: Int): Int

    /**
     * The page's /MediaBox as [left, bottom, right, top] in unrotated PDF user space.
     * Only the page's own entry is read; if it is absent (for example inherited from the
     * page tree) this returns [0, 0, w, h] with the unrotated page size.
     * @return null if the page cannot be loaded.
     */
    external fun nativeGetMediaBox(docHandle: Long, pageIndex: Int): FloatArray?

    /**
     * The visible page area (MediaBox intersected with CropBox, inheritance resolved) as
     * [left, bottom, right, top] in unrotated PDF user space. This is the area a render shows.
     * @return null if the page cannot be loaded.
     */
    external fun nativeGetPageBoundingBox(docHandle: Long, pageIndex: Int): FloatArray?

    /**
     * Create a new in-memory document containing copies of [pageIndices] from
     * [srcDoc], in the given order. The source document is not modified.
     * @return A new document handle (close with [nativeCloseDocument]), or `0L` if
     *         [pageIndices] is empty, any index is out of range, or the import fails.
     */
    external fun nativeNewDocumentFromPages(srcDoc: Long, pageIndices: IntArray): Long

    // ── Merge ──

    /**
     * Merge multiple PDF source files into a single output PDF.
     * Opens each source, imports all pages sequentially into a new document,
     * and saves the result. Source files are NOT modified.
     * @param sourcePaths Absolute paths of PDF files to merge.
     * @param outputPath Absolute path for the merged output.
     * @return true on success.
     */
    external fun nativeMergeDocuments(
        sourcePaths: Array<String>,
        outputPath: String
    ): Boolean

    /**
     * Get the PDF outline (bookmark tree) as flat arrays of [title, pageIndex, depth]
     * values. Returns empty array if no outline exists.
     */
    external fun nativeGetOutline(docHandle: Long): Array<String>

    /**
     * Get PDF metadata as a nullable String array [title, author, subject, keywords].
     * Each element may be null if the corresponding metadata field is missing.
     */
    external fun nativeGetMetadata(docHandle: Long): Array<String?>

    /**
     * Get font information for a page.
     * Returns flat String array of [fontName, fontSize, fontName, fontSize, ...]
     * for each unique font used on the page. May return empty array.
     */
    external fun nativeGetPageFonts(docHandle: Long, pageIndex: Int): Array<String>

    // ── Password Protection ──

    /**
     * Open a password-protected PDF document.
     * @return A native handle, or `0L` on failure.
     * Use [nativeGetLastError] to check ERR_PASSWORD (4).
     */
    external fun nativeOpenDocWithPassword(path: String, password: String): Long

    /**
     * Get the document permissions bitmask.
     * @return Bitmask (bit 1=modify, bit 3=copy, bit 8=fill forms), or -1 on error.
     */
    external fun nativeDocHasPermissions(docHandle: Long): Int

    /**
     * Get text lines with font sizes for text reflow mode.
     * Returns flat String array of [textRun, fontSize, textRun, fontSize, ...]
     * for each text run (word/phrase with uniform size) on the page.
     * Blank runs (""/"0") indicate paragraph breaks.
     */
    external fun nativeGetTextLines(docHandle: Long, pageIndex: Int): Array<String>

    // ── Image Extraction ──

    /**
     * Extract embedded images from a page.
     * @return Array of `Array<Any>` (2 elements: `ByteArray` BGRA pixels, `String` metadata).
     *         Metadata format: "width,height,left,bottom,right,top" in PDF coords.
     *         Returns null if no images found.
     */
    external fun nativeExtractPageImages(docHandle: Long, pageIndex: Int): Array<Array<Any>>

    // ── Form Filling (AcroForm) ──

    /**
     * Get interactive form fields (widget annotations) on a page.
     * @return Flat String array of [name, type, value, left, top, right, bottom]
     *         for each field. Empty array if no fields found.
     *         Field types: "Tx" (text), "Btn" (button/checkbox), "Ch" (choice/list)
     */
    external fun nativeGetFormFields(docHandle: Long, pageIndex: Int): Array<String>

    /**
     * Set the value of a form field on a specific page.
     * @param fieldName The field name ("T" key of the widget annotation).
     * @param newValue The new value to write to the "V" key.
     * @return true if the field was found and updated.
     */
    external fun nativeSetFormFieldValue(
        docHandle: Long,
        pageIndex: Int,
        fieldName: String,
        newValue: String
    ): Boolean

    // ── Batch Rendering (Phase 3: Architecture Nourishment) ──

    /**
     * Pre-render a range of pages into an array of Bitmaps for smooth scrolling.
     * Pages are rendered on the native side to minimize JNI round-trips.
     * @param docHandle Document handle
     * @param startPage First page index (inclusive)
     * @param endPage Last page index (exclusive)
     * @param width Render width in pixels
     * @param height Render height in pixels
     * @return Array of Bitmaps, one per page. Failed pages are null.
     */
    external fun nativePreRenderPages(
        docHandle: Long,
        startPage: Int,
        endPage: Int,
        width: Int,
        height: Int
    ): Array<Bitmap?>

    /**
     * Render a page to a Bitmap with specified DPI scaling.
     * This is more efficient than nativeRenderPageBitmap for high-DPI renders.
     * @param pageHandle Page handle
     * @param bitmap Target bitmap to render into (must be pre-allocated)
     * @param dpi DPI for rendering (72 = standard, 150 = medium, 300 = print)
     * @return true on success
     */
    external fun nativeRenderPageToBitmapWithDpi(
        pageHandle: Long,
        bitmap: Bitmap,
        dpi: Int
    ): Boolean

    /**
     * Get the page dimensions as a float array [width, height] in PDF points.
     * More convenient than nativeGetPageSize for float-precision work.
     */
    external fun nativeGetPageDimensions(pageHandle: Long): FloatArray

    // ── Enhanced Annotations (Phase 3) ──

    /**
     * Insert a rich text annotation with explicit font name and size.
     * @param fontName PostScript font name (e.g., "Helvetica", "Times-Roman")
     * @param fontSize Font size in PDF points
     * @param color ARGB color value
     * @param opacity Opacity 0.0-1.0
     */
    external fun nativeInsertRichText(
        docHandle: Long,
        pageIndex: Int,
        text: String,
        x: Float,
        y: Float,
        fontName: String,
        fontSize: Float,
        color: Int,
        opacity: Float
    ): Boolean

    /**
     * Insert a stamp/image annotation with rotation support.
     * @param pixels BGRA pixel data
     * @param rotation Rotation in degrees (0, 90, 180, 270)
     * @param opacity Opacity 0.0-1.0
     */
    external fun nativeInsertStampImage(
        docHandle: Long,
        pageIndex: Int,
        pixels: ByteArray,
        width: Int,
        height: Int,
        x: Float,
        y: Float,
        drawWidth: Float,
        drawHeight: Float,
        rotation: Int,
        opacity: Float
    ): Boolean
}
