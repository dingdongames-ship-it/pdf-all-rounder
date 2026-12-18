#include <jni.h>
#include <android/log.h>
#include <cmath>
#include <cstring>
#include <cstdio>
#include <string>
#include <vector>

#include <fpdfview.h>
#include <fpdf_doc.h>
#include <fpdf_edit.h>
#include <fpdf_ppo.h>
#include <fpdf_save.h>
#include <fpdf_text.h>
#include <android/bitmap.h>

#include <fpdf_flatten.h>
#include <fpdf_transformpage.h>

// raii::* wrappers used by the existing functions (formerly pdfium_raii.h).
#include "pdfium_raii_legacy.h"
// Owner-supplied pdfallrounder::Scoped* wrappers, used by the Wave 1 functions.
#include "pdfium_raii.h"

#include <mutex>

#define LOG_TAG "PDFBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

static std::recursive_mutex g_pdfium_mutex;

// ──────────────────────────────────────────────
// JNI Helper: Convert FPDF error code → Java int constant
// ──────────────────────────────────────────────
static jint toJniError(unsigned long err) {
    switch (err) {
        case FPDF_ERR_SUCCESS:  return 0;
        case FPDF_ERR_UNKNOWN:  return 1;
        case FPDF_ERR_FILE:     return 2;
        case FPDF_ERR_FORMAT:   return 3;
        case FPDF_ERR_PASSWORD: return 4;
        case FPDF_ERR_SECURITY: return 5;
        case FPDF_ERR_PAGE:     return 6;
        default:                return -1;
    }
}

// ══════════════════════════════════════════════
//  JNI EXPORTS
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeInit()  →  FPDF_InitLibrary
// ──────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInitLibrary(JNIEnv *, jobject /*thiz*/) {
    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    FPDF_InitLibrary();
    LOGI("PDFium library initialised");
}

// ──────────────────────────────────────────────
//  nativeDestroy()  →  FPDF_DestroyLibrary
// ──────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeDestroyLibrary(JNIEnv *, jobject /*thiz*/) {
    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    FPDF_DestroyLibrary();
    LOGI("PDFium library destroyed");
}

// ──────────────────────────────────────────────
//  nativeOpenDocument(String path) → long (docHandle)
//  Returns 0 on failure. Use nativeGetLastError() for diagnostics.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeOpenDocument(
    JNIEnv *env, jobject /*thiz*/, jstring jPath) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    const char *path = env->GetStringUTFChars(jPath, nullptr);
    if (!path) return 0;

    FPDF_DOCUMENT doc = FPDF_LoadDocument(path, nullptr);  // no password
    env->ReleaseStringUTFChars(jPath, path);

    if (!doc) {
        unsigned long err = FPDF_GetLastError();
        LOGE("nativeOpenDocument failed, error=%lu", err);
        return 0;
    }

    LOGI("nativeOpenDocument OK, handle=%p", static_cast<void*>(doc));
    return reinterpret_cast<jlong>(doc);
}

// ──────────────────────────────────────────────
//  nativeGetPageCount(long docHandle) → int
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jint JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageCount(
    JNIEnv *, jobject /*thiz*/, jlong jDoc) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return 0;

    int count = FPDF_GetPageCount(doc);
    LOGI("nativeGetPageCount → %d", count);
    return static_cast<jint>(count);
}

// ──────────────────────────────────────────────
//  nativeLoadPage(long docHandle, int pageIndex) → long (pageHandle)
//  Returns 0 on failure.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeLoadPage(
    JNIEnv *, jobject /*thiz*/, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return 0;

    FPDF_PAGE page = FPDF_LoadPage(doc, static_cast<int>(jPageIndex));
    if (!page) {
        LOGE("nativeLoadPage(%d) failed", static_cast<int>(jPageIndex));
        return 0;
    }

    return reinterpret_cast<jlong>(page);
}

// ──────────────────────────────────────────────
//  nativeGetPageSize(long pageHandle) → long (packed: width << 32 | height)
//  Width & height are doubles. Returns packed long for single JNI call.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageSize(
    JNIEnv *, jobject /*thiz*/, jlong jPage) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *page = reinterpret_cast<FPDF_PAGE>(jPage);
    if (!page) return 0;

    double width  = FPDF_GetPageWidth(page);
    double height = FPDF_GetPageHeight(page);

    // Pack two doubles into one jlong via reinterpretation
    uint64_t packed = 0;
    packed |= (static_cast<uint64_t>(static_cast<uint32_t>(width))  << 32);
    packed |=  static_cast<uint64_t>(static_cast<uint32_t>(height));
    return static_cast<jlong>(packed);
}

// ──────────────────────────────────────────────
//  nativeRenderPageBitmap(long docHandle, long pageHandle,
//                          int width, int height) → byte[]
//
//  Renders the page into a BGRA bitmap and returns pixel bytes to Kotlin.
//  Caller (Kotlin) must NOT call this on the main thread.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeRenderPageBitmap(
    JNIEnv *env, jobject /*thiz*/,
    jlong jDoc, jlong jPage,
    jint jWidth, jint jHeight) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *page = reinterpret_cast<FPDF_PAGE>(jPage);

    if (!page || jWidth <= 0 || jHeight <= 0) return nullptr;

    int width  = static_cast<int>(jWidth);
    int height = static_cast<int>(jHeight);
    int stride = width * 4;  // BGRA = 4 bytes/pixel

    // Create bitmap (RAII — auto-destroyed on return)
    raii::Bitmap bitmap(FPDFBitmap_CreateEx(
        width, height, FPDFBitmap_BGRA, nullptr, stride));
    if (!bitmap) {
        LOGE("nativeRenderPageBitmap — FPDFBitmap_CreateEx failed");
        return nullptr;
    }

    // Fill with white background
    FPDFBitmap_FillRect(bitmap.get(), 0, 0, width, height, 0xFFFFFFFF);

    // Render at 100% — no flags
    int renderFlags = FPDF_REVERSE_BYTE_ORDER;
    FPDF_RenderPageBitmap(bitmap.get(), page, 0, 0, width, height, 0, renderFlags);

    // Copy pixel data
    const unsigned char *pixels =
        static_cast<const unsigned char *>(FPDFBitmap_GetBuffer(bitmap.get()));
    if (!pixels) {
        LOGE("nativeRenderPageBitmap — FPDFBitmap_GetBuffer returned null");
        return nullptr;
    }

    jsize bufLen = static_cast<jsize>(stride * height);
    jbyteArray result = env->NewByteArray(bufLen);
    if (result) {
        env->SetByteArrayRegion(result, 0, bufLen,
                                reinterpret_cast<const jbyte *>(pixels));
    }

    // bitmap unique_ptr destructor calls FPDFBitmap_Destroy automatically
    return result;
}

// ──────────────────────────────────────────────
//  nativeClosePage(long pageHandle)
// ──────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeClosePage(
    JNIEnv *, jobject /*thiz*/, jlong jPage) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *page = reinterpret_cast<FPDF_PAGE>(jPage);
    if (page) {
        FPDF_ClosePage(page);
        LOGI("nativeClosePage OK");
    }
}

// ──────────────────────────────────────────────
//  nativeCloseDocument(long docHandle)
// ──────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeCloseDocument(
    JNIEnv *, jobject /*thiz*/, jlong jDoc) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (doc) {
        FPDF_CloseDocument(doc);
        LOGI("nativeCloseDocument OK");
    }
}

// ──────────────────────────────────────────────
//  nativeGetLastError() → int errorCode
//  Call after any function that returns 0/null to get diagnostic.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jint JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetLastError(
    JNIEnv *, jobject /*thiz*/) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    unsigned long err = FPDF_GetLastError();
    return toJniError(err);
}

// ──────────────────────────────────────────────
//  nativeGetVersion() → String
//  Returns PDFium library version string.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jstring JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetVersion(
    JNIEnv *env, jobject /*thiz*/) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    // Modern PDFium removed FPDF_GetLibraryVersion(); report the pinned
    // release (bblanchon pdfium-binaries chromium/7961 → PDFium 152).
    return env->NewStringUTF("152.0.7961.0");
}

// ══════════════════════════════════════════════
//  ANNOTATION SAVE PIPELINE (Step 6)
// ══════════════════════════════════════════════

// ── FPDF_FILEWRITE implementation for writing to a file ──
struct FileWrite : public FPDF_FILEWRITE {
    FILE *fp;
};

static int WriteBlockCallback(FPDF_FILEWRITE *pThis, const void *data, unsigned long size) {
    auto *fw = static_cast<FileWrite *>(pThis);
    return fwrite(data, 1, size, fw->fp) == size ? 1 : 0;
}

// Save [doc] to [outPath] without ever truncating [outPath] in place.
//
// FPDF_LoadDocument reads the source file lazily, so saving over the file a document
// was opened from ("Save" in the editor and page manager) would truncate it while
// PDFium still needs to read objects from it, producing a corrupt or empty PDF. We
// write a sibling temp file and rename() it over the target: the open document keeps
// reading the old file (same inode), and a failed save leaves the original untouched.
static bool SaveDocAtomically(FPDF_DOCUMENT doc, const char *outPath) {
    std::string tmpPath = std::string(outPath) + ".saving.tmp";
    FILE *fp = fopen(tmpPath.c_str(), "wb");
    if (!fp) {
        LOGE("SaveDocAtomically — fopen(tmp) failed");
        return false;
    }
    FileWrite fw;
    fw.version = 1;
    fw.WriteBlock = WriteBlockCallback;
    fw.fp = fp;
    bool ok = FPDF_SaveAsCopy(doc, &fw, FPDF_NO_INCREMENTAL) != 0;
    // fclose flushes buffered data; a failure here means the file is incomplete.
    if (fclose(fp) != 0) ok = false;
    if (!ok) {
        remove(tmpPath.c_str());
        LOGE("SaveDocAtomically — write failed");
        return false;
    }
    if (rename(tmpPath.c_str(), outPath) != 0) {
        remove(tmpPath.c_str());
        LOGE("SaveDocAtomically — rename failed");
        return false;
    }
    return true;
}

// ──────────────────────────────────────────────
//  nativeInsertPathStroke(long docHandle, int pageIndex,
//                          float[] points, int color, float strokeWidth) → boolean
//
//  Inserts a freehand path stroke into the given page.
//  Points array is interleaved: [x0, y0, x1, y1, ...]
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertPathStroke(
    JNIEnv *env, jobject /*thiz*/,
    jlong jDoc, jint jPageIndex,
    jfloatArray jPoints, jint jColor, jfloat jStrokeWidth) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    // Load the page
    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) {
        LOGE("nativeInsertPathStroke — FPDF_LoadPage failed");
        return JNI_FALSE;
    }

    // Extract points from Java array
    jsize len = env->GetArrayLength(jPoints);
    if (len < 4) return JNI_FALSE;  // need at least 2 points (4 floats)

    jfloat *pts = env->GetFloatArrayElements(jPoints, nullptr);
    if (!pts) return JNI_FALSE;

    // Create the path object starting at the first point
    FPDF_PAGEOBJECT path = FPDFPageObj_CreateNewPath(pts[0], pts[1]);
    if (!path) {
        env->ReleaseFloatArrayElements(jPoints, pts, JNI_ABORT);
        LOGE("nativeInsertPathStroke — CreateNewPath failed");
        return JNI_FALSE;
    }

    // Add line segments for each subsequent point
    bool success = true;
    for (int i = 2; i < len; i += 2) {
        if (!FPDFPath_LineTo(path, pts[i], pts[i + 1])) {
            LOGW("nativeInsertPathStroke — FPDFPath_LineTo failed at index %d", i);
            success = false;
            break;
        }
    }

    env->ReleaseFloatArrayElements(jPoints, pts, JNI_ABORT);

    if (!success) {
        FPDFPageObj_Destroy(path);
        return JNI_FALSE;
    }

    // Set stroke properties
    int a = (jColor >> 24) & 0xFF;
    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor        & 0xFF;
    FPDFPageObj_SetStrokeColor(path, r, g, b, a);
    FPDFPageObj_SetStrokeWidth(path, static_cast<float>(jStrokeWidth));
    FPDFPath_SetDrawMode(path, 0, 1);  // 0=no fill, 1=stroke

    // Insert into page and regenerate content
    FPDFPage_InsertObject(page.get(), path);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertPathStroke OK — %d points", len / 2);
    return JNI_TRUE;
}

// ──────────────────────────────────────────────
//  nativeInsertHighlight(long docHandle, int pageIndex,
//                         float left, float top,
//                         float right, float bottom, int color) → boolean
//
//  Inserts a filled rectangle highlight.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertHighlight(
    JNIEnv *env, jobject /*thiz*/,
    jlong jDoc, jint jPageIndex,
    jfloat jLeft, jfloat jTop, jfloat jRight, jfloat jBottom,
    jint jColor) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) {
        LOGE("nativeInsertHighlight — FPDF_LoadPage failed");
        return JNI_FALSE;
    }

    // Create a closed rectangle path
    FPDF_PAGEOBJECT path = FPDFPageObj_CreateNewPath(jLeft, jTop);
    if (!path) {
        LOGE("nativeInsertHighlight — CreateNewPath failed");
        return JNI_FALSE;
    }

    // Draw rectangle: top→right→bottom→left→close
    FPDFPath_LineTo(path, jRight, jTop);
    FPDFPath_LineTo(path, jRight, jBottom);
    FPDFPath_LineTo(path, jLeft, jBottom);
    FPDFPath_LineTo(path, jLeft, jTop);  // close

    // Set fill color
    int a = (jColor >> 24) & 0xFF;
    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor        & 0xFF;
    FPDFPageObj_SetFillColor(path, r, g, b, a);
    FPDFPath_SetDrawMode(path, 1, 0);  // 1=fill, 0=no stroke

    FPDFPage_InsertObject(page.get(), path);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertHighlight OK — rect(%.1f,%.1f,%.1f,%.1f)",
         jLeft, jTop, jRight, jBottom);
    return JNI_TRUE;
}

// ──────────────────────────────────────────────
//  nativeSaveCopy(long docHandle, String outputPath) → boolean
//
//  Saves the current document state to a new file.
//  The original document handle remains valid.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeSaveCopy(
    JNIEnv *env, jobject /*thiz*/,
    jlong jDoc, jstring jOutputPath) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    const char *outputPath = env->GetStringUTFChars(jOutputPath, nullptr);
    if (!outputPath) return JNI_FALSE;

    bool ok = SaveDocAtomically(doc, outputPath);
    env->ReleaseStringUTFChars(jOutputPath, outputPath);

    if (!ok) {
        LOGE("nativeSaveCopy — FPDF_SaveAsCopy failed");
        return JNI_FALSE;
    }

    LOGI("nativeSaveCopy OK");
    return JNI_TRUE;
}

// ══════════════════════════════════════════════
//  PDF CREATION FROM IMAGES (Step 7 — Scanner)
// ══════════════════════════════════════════════

extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeCreateEmptyDocument(JNIEnv *, jobject) {
    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    FPDF_DOCUMENT doc = FPDF_CreateNewDocument();
    return doc ? reinterpret_cast<jlong>(doc) : 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeAddPageFromImage(
    JNIEnv *env, jobject, jlong jDoc, jint jW, jint jH, jbyteArray jPixels) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc || jW <= 0 || jH <= 0) return JNI_FALSE;

    double pw = jW, ph = jH;
    FPDF_PAGE page = FPDFPage_New(doc, FPDF_GetPageCount(doc), pw, ph);
    if (!page) { LOGE("nativeAddPageFromImage — FPDFPage_New failed"); return JNI_FALSE; }

    jbyte *pixels = env->GetByteArrayElements(jPixels, nullptr);
    if (!pixels) { FPDF_ClosePage(page); return JNI_FALSE; }

    FPDF_BITMAP bm = FPDFBitmap_CreateEx(jW, jH, FPDFBitmap_BGRA, pixels, jW * 4);
    if (!bm) {
        env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }

    FPDF_PAGEOBJECT img = FPDFPageObj_NewImageObj(doc);
    if (!img) {
        FPDFBitmap_Destroy(bm);
        env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }

    FPDFImageObj_SetBitmap(&page, 1, img, bm);
    FPDFPageObj_Transform(img, pw / jW, 0, 0, -ph / jH, 0, ph);
    FPDFPage_InsertObject(page, img);
    FPDFPage_GenerateContent(page);

    FPDFBitmap_Destroy(bm);
    env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeSaveNewDocument(
    JNIEnv *env, jobject, jlong jDoc, jstring jOut) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    const char *p = env->GetStringUTFChars(jOut, nullptr);
    if (!p) return JNI_FALSE;
    FILE *fp = fopen(p, "wb");
    env->ReleaseStringUTFChars(jOut, p);
    if (!fp) { LOGE("nativeSaveNewDocument — fopen failed"); return JNI_FALSE; }

    FileWrite fw = {1, WriteBlockCallback, fp};
    FPDF_BOOL ok = FPDF_SaveAsCopy(doc, &fw, FPDF_NO_INCREMENTAL);
    fclose(fp);
    FPDF_CloseDocument(doc);
    LOGI("nativeSaveNewDocument OK");
    return ok ? JNI_TRUE : JNI_FALSE;
}

// ══════════════════════════════════════════════
//  TEXT EXTRACTION & SEARCH
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeLoadTextPage(long docHandle, int pageIndex) → long (textPageHandle)
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeLoadTextPage(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return 0;

    FPDF_PAGE page = FPDF_LoadPage(doc, static_cast<int>(jPageIndex));
    if (!page) { LOGE("nativeLoadTextPage — FPDF_LoadPage failed"); return 0; }

    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page);
    FPDF_ClosePage(page);  // text page owns its own reference

    if (!textPage) { LOGE("nativeLoadTextPage — FPDFText_LoadPage failed"); return 0; }

    return reinterpret_cast<jlong>(textPage);
}

// ──────────────────────────────────────────────
//  nativeGetPageText(long textPageHandle) → String
//  Extracts ALL text from the page.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jstring JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageText(
    JNIEnv *env, jobject, jlong jTextPage) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *tp = reinterpret_cast<FPDF_TEXTPAGE>(jTextPage);
    if (!tp) return env->NewStringUTF("");

    int count = FPDFText_CountChars(tp);
    if (count <= 0) return env->NewStringUTF("");

    // Extract text as UTF-16LE, then convert to UTF-8
    std::vector<unsigned short> buf(count + 1, 0);
    FPDFText_GetText(tp, 0, count, buf.data());
    buf[count] = 0;

    // Convert unsigned short* to jstring (UTF-16)
    // Use NewString which accepts jchar* (unsigned short* on most platforms)
    return env->NewString(reinterpret_cast<const jchar *>(buf.data()), count);
}

// ──────────────────────────────────────────────
//  nativeSearchText(long textPageHandle, String query) → int[]
//  Returns array of [charIndex, charCount] pairs for each match.
//  Returns empty array if no matches found.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jintArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeSearchText(
    JNIEnv *env, jobject, jlong jTextPage, jstring jQuery) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *tp = reinterpret_cast<FPDF_TEXTPAGE>(jTextPage);
    if (!tp) return nullptr;

    const jchar *queryChars = env->GetStringChars(jQuery, nullptr);
    if (!queryChars) return nullptr;
    int queryLen = env->GetStringLength(jQuery);

    // Search flags: match case-insensitive, match whole word not required
    int flags = FPDF_MATCHCASE;

    // FPDF_SearchText expects FPDF_WIDESTRING = unsigned short*
    auto wideQuery = reinterpret_cast<const unsigned short *>(queryChars);

    FPDF_SCHHANDLE handle = FPDFText_FindStart(tp, wideQuery, flags, 0);
    if (!handle) {
        env->ReleaseStringChars(jQuery, queryChars);
        return env->NewIntArray(0);
    }

    // Collect all results: [charIndex, charCount] pairs
    std::vector<jint> results;
    while (FPDFText_FindNext(handle)) {
        int idx = FPDFText_GetSchResultIndex(handle);
        int cnt = FPDFText_GetSchCount(handle);
        results.push_back(static_cast<jint>(idx));
        results.push_back(static_cast<jint>(cnt));
    }

    FPDFText_FindClose(handle);
    env->ReleaseStringChars(jQuery, queryChars);

    jsize len = static_cast<jsize>(results.size());
    jintArray arr = env->NewIntArray(len);
    if (arr) env->SetIntArrayRegion(arr, 0, len, results.data());
    return arr;
}

// ──────────────────────────────────────────────
//  nativeCloseTextPage(long textPageHandle)
// ──────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeCloseTextPage(
    JNIEnv *, jobject, jlong jTextPage) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *tp = reinterpret_cast<FPDF_TEXTPAGE>(jTextPage);
    if (tp) {
        FPDFText_ClosePage(tp);
        LOGI("nativeCloseTextPage OK");
    }
}

// ──────────────────────────────────────────────
//  nativeGetSearchRects(long textPageHandle, int[] searchResults) → float[]
//  Takes pairs [charIndex, charCount] and returns bounding boxes
//  as flat [left, top, right, bottom] for each result.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetSearchRects(
    JNIEnv *env, jobject, jlong jTextPage, jintArray jResults) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *tp = reinterpret_cast<FPDF_TEXTPAGE>(jTextPage);
    if (!tp) return nullptr;

    jint *results = env->GetIntArrayElements(jResults, nullptr);
    if (!results) return nullptr;

    jsize pairs = env->GetArrayLength(jResults) / 2;
    std::vector<jfloat> rects;  // 4 floats per rect: [left, top, right, bottom]
    rects.reserve(pairs * 4);

    for (jsize i = 0; i < pairs; i++) {
        int charIdx  = results[i * 2];
        int charCnt  = results[i * 2 + 1];

        double left = 0.0, right = 0.0, bottom = 0.0, top = 0.0;
        bool firstChar = true;

        for (int c = charIdx; c < charIdx + charCnt; c++) {
            double cl = 0.0, cr = 0.0, cb = 0.0, ct = 0.0;
            if (FPDFText_GetCharBox(tp, c, &cl, &cr, &cb, &ct)) {
                if (firstChar) {
                    left = cl; right = cr; bottom = cb; top = ct;
                    firstChar = false;
                } else {
                    if (cl < left)   left = cl;
                    if (cr > right)  right = cr;
                    if (ct > top)    top = ct;    // PDF y-up: top > bottom
                    if (cb < bottom) bottom = cb;
                }
            }
        }

        if (!firstChar) {
            rects.push_back(static_cast<jfloat>(left));
            rects.push_back(static_cast<jfloat>(top));
            rects.push_back(static_cast<jfloat>(right));
            rects.push_back(static_cast<jfloat>(bottom));
        }
    }

    env->ReleaseIntArrayElements(jResults, results, JNI_ABORT);

    jsize len = static_cast<jsize>(rects.size());
    jfloatArray arr = env->NewFloatArray(len);
    if (arr) env->SetFloatArrayRegion(arr, 0, len, rects.data());
    return arr;
}

// ══════════════════════════════════════════════
//  PAGE MANAGEMENT (Page Manager)
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeDeletePage(long docHandle, int pageIndex) → boolean
//  Deletes a single page from the document.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeDeletePage(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    FPDFPage_Delete(doc, static_cast<int>(jPageIndex));
    LOGI("nativeDeletePage OK — page %d", static_cast<int>(jPageIndex));
    return JNI_TRUE;
}

// ──────────────────────────────────────────────
//  nativeRotatePage(long docHandle, int pageIndex, int degrees) → boolean
//  Rotates all objects on a page by the given degrees (90, 180, 270).
//  Uses a post-multiplied transform around the page center.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeRotatePage(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex, jint jDegrees) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeRotatePage — FPDF_LoadPage failed"); return JNI_FALSE; }

    // Calculate rotation center
    double cx = FPDF_GetPageWidth(page.get()) / 2.0;
    double cy = FPDF_GetPageHeight(page.get()) / 2.0;

    // Build rotation matrix and translation
    double a = 0, b = 0, c = 0, d = 0;
    double tx = 0, ty = 0;

    switch (jDegrees % 360) {
        case 90:
        case -270:
            a = 0; b = 1; c = -1; d = 0;
            tx = cy + cx; ty = cx - cy;
            break;
        case 180:
        case -180:
            a = -1; b = 0; c = 0; d = -1;
            tx = 2 * cx; ty = 2 * cy;
            break;
        case 270:
        case -90:
            a = 0; b = -1; c = 1; d = 0;
            tx = cy - cx; ty = cx + cy;
            break;
        default:
            return JNI_TRUE;  // no rotation needed
    }

    // Rotate each page object
    int objCount = FPDFPage_CountObjects(page.get());
    for (int i = 0; i < objCount; i++) {
        FPDF_PAGEOBJECT obj = FPDFPage_GetObject(page.get(), i);
        if (obj) {
            FPDFPageObj_Transform(obj, a, b, c, d, tx, ty);
        }
    }

    FPDFPage_GenerateContent(page.get());
    LOGI("nativeRotatePage OK — page %d, %d degrees",
         static_cast<int>(jPageIndex), static_cast<int>(jDegrees));
    return JNI_TRUE;
}

// ──────────────────────────────────────────────
//  nativeExportPages(long docHandle, int[] pageIndices,
//                     String outputPath) → boolean
//  Creates a new document containing only the specified pages
//  (in the given order) and saves to outputPath.
//  The original document is NOT modified.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeExportPages(
    JNIEnv *env, jobject, jlong jDoc, jintArray jPageIndices, jstring jOutputPath) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    jint *indices = env->GetIntArrayElements(jPageIndices, nullptr);
    if (!indices) return JNI_FALSE;
    jsize count = env->GetArrayLength(jPageIndices);
    if (count == 0) { env->ReleaseIntArrayElements(jPageIndices, indices, JNI_ABORT); return JNI_FALSE; }

    // Build a page range string: "1,3,5" (1-indexed, comma-separated)
    std::string range;
    for (jsize i = 0; i < count; i++) {
        if (i > 0) range += ",";
        range += std::to_string(indices[i] + 1);  // convert to 1-indexed
    }

    // Create destination document
    raii::Document destDoc(FPDF_CreateNewDocument());
    if (!destDoc) {
        env->ReleaseIntArrayElements(jPageIndices, indices, JNI_ABORT);
        LOGE("nativeExportPages — FPDF_CreateNewDocument failed");
        return JNI_FALSE;
    }

    // Copy viewer preferences
    FPDF_CopyViewerPreferences(destDoc.get(), doc);

    // Import each page individually into the new document
    for (jsize i = 0; i < count; i++) {
        int srcIdx = indices[i];
        // Build single-page range string (1-indexed)
        char pageRange[16];
        snprintf(pageRange, sizeof(pageRange), "%d", srcIdx + 1);

        FPDF_BOOL ok = FPDF_ImportPages(destDoc.get(), doc, pageRange, i);
        if (!ok) {
            LOGE("nativeExportPages — FPDF_ImportPages failed for page %d", srcIdx);
            env->ReleaseIntArrayElements(jPageIndices, indices, JNI_ABORT);
            return JNI_FALSE;
        }
    }

    // Save to file
    const char *outPath = env->GetStringUTFChars(jOutputPath, nullptr);
    if (!outPath) {
        env->ReleaseIntArrayElements(jPageIndices, indices, JNI_ABORT);
        return JNI_FALSE;
    }
    // The output may be the file the source document was opened from (saving a new
    // page order), so never truncate it in place.
    bool saved = SaveDocAtomically(destDoc.get(), outPath);
    env->ReleaseStringUTFChars(jOutputPath, outPath);

    env->ReleaseIntArrayElements(jPageIndices, indices, JNI_ABORT);

    LOGI("nativeExportPages OK — %d pages exported", static_cast<int>(count));
    return saved ? JNI_TRUE : JNI_FALSE;
}

// ══════════════════════════════════════════════
//  WAVE 1 TOOLS: flatten, crop box, JPEG page insert, rotation, page subset
//  Handle lifetimes use the owner-supplied pdfallrounder::Scoped* types.
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeFlattenPage(long docHandle, int pageIndex) → int
//  FPDFPage_Flatten(page, FLAT_PRINT). Returns FLATTEN_FAIL (0),
//  FLATTEN_SUCCESS (1) or FLATTEN_NOTHINGTODO (2).
//  PDFium requires a flattened page to be closed and reloaded before further
//  use, so the page is closed here and never reused.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jint JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeFlattenPage(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return FLATTEN_FAIL;

    pdfallrounder::ScopedPdfPage page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) {
        LOGE("nativeFlattenPage — FPDF_LoadPage(%d) failed", static_cast<int>(jPageIndex));
        return FLATTEN_FAIL;
    }

    int result = FPDFPage_Flatten(page.get(), FLAT_PRINT);
    page.reset();  // must not be reused after flattening

    if (result != FLATTEN_SUCCESS && result != FLATTEN_NOTHINGTODO) result = FLATTEN_FAIL;
    LOGI("nativeFlattenPage — page %d → %d", static_cast<int>(jPageIndex), result);
    return static_cast<jint>(result);
}

// ──────────────────────────────────────────────
//  nativeSetCropBox(long docHandle, int pageIndex,
//                   float left, float bottom, float right, float top) → boolean
//  Sets /CropBox in unrotated PDF user space. Rejects empty or non-finite rects.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeSetCropBox(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex,
    jfloat jLeft, jfloat jBottom, jfloat jRight, jfloat jTop) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    if (!std::isfinite(jLeft) || !std::isfinite(jBottom) ||
        !std::isfinite(jRight) || !std::isfinite(jTop) ||
        jRight <= jLeft || jTop <= jBottom) {
        LOGE("nativeSetCropBox — invalid rect (%.1f,%.1f,%.1f,%.1f)", jLeft, jBottom, jRight, jTop);
        return JNI_FALSE;
    }

    pdfallrounder::ScopedPdfPage page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) {
        LOGE("nativeSetCropBox — FPDF_LoadPage(%d) failed", static_cast<int>(jPageIndex));
        return JNI_FALSE;
    }

    FPDFPage_SetCropBox(page.get(), jLeft, jBottom, jRight, jTop);
    LOGI("nativeSetCropBox OK — page %d (%.1f,%.1f,%.1f,%.1f)",
         static_cast<int>(jPageIndex), jLeft, jBottom, jRight, jTop);
    return JNI_TRUE;
}

// ── FPDF_FILEACCESS over an in-memory buffer (used for JPEG loading) ──
struct MemoryFileAccess {
    const std::vector<unsigned char> *data;
};

static int MemoryGetBlock(void *param, unsigned long position,
                          unsigned char *pBuf, unsigned long size) {
    auto *access = static_cast<MemoryFileAccess *>(param);
    const auto &bytes = *access->data;
    if (position > bytes.size() || size > bytes.size() - position) return 0;
    if (size > 0) memcpy(pBuf, bytes.data() + position, size);
    return 1;
}

// ──────────────────────────────────────────────
//  nativeInsertJpegPage(long docHandle, int index, float widthPt,
//                       float heightPt, byte[] jpeg) → boolean
//  Inserts a new widthPt × heightPt page at [index] whose only content is the
//  JPEG (embedded inline as DCTDecode), scaled to fill the page.
//  On any failure the new page is deleted, so the page count is unchanged.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertJpegPage(
    JNIEnv *env, jobject, jlong jDoc, jint jIndex,
    jfloat jWidth, jfloat jHeight, jbyteArray jJpeg) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc || !jJpeg) return JNI_FALSE;

    const int pageCount = FPDF_GetPageCount(doc);
    const int index = static_cast<int>(jIndex);
    if (index < 0 || index > pageCount) {
        LOGE("nativeInsertJpegPage — index %d out of range [0,%d]", index, pageCount);
        return JNI_FALSE;
    }
    if (!std::isfinite(jWidth) || !std::isfinite(jHeight) || jWidth <= 0 || jHeight <= 0) {
        LOGE("nativeInsertJpegPage — invalid size %.1fx%.1f", jWidth, jHeight);
        return JNI_FALSE;
    }

    // Copy the JPEG so the bytes stay valid for the whole call.
    const jsize len = env->GetArrayLength(jJpeg);
    if (len < 4) {
        LOGE("nativeInsertJpegPage — JPEG too short (%d bytes)", static_cast<int>(len));
        return JNI_FALSE;
    }
    std::vector<unsigned char> jpeg(static_cast<size_t>(len));
    env->GetByteArrayRegion(jJpeg, 0, len, reinterpret_cast<jbyte *>(jpeg.data()));
    if (env->ExceptionCheck()) return JNI_FALSE;
    // SOI marker: FPDFImageObj_LoadJpegFileInline reports success even for non-JPEG
    // data, so reject anything that does not start like a JPEG.
    if (jpeg[0] != 0xFF || jpeg[1] != 0xD8 || jpeg[2] != 0xFF) {
        LOGE("nativeInsertJpegPage — data is not a JPEG");
        return JNI_FALSE;
    }

    MemoryFileAccess access{&jpeg};
    FPDF_FILEACCESS fileAccess;
    fileAccess.m_FileLen = static_cast<unsigned long>(jpeg.size());
    fileAccess.m_GetBlock = MemoryGetBlock;
    fileAccess.m_Param = &access;

    const double w = jWidth, h = jHeight;
    pdfallrounder::ScopedPdfPage page(FPDFPage_New(doc, index, w, h));
    if (!page) {
        LOGE("nativeInsertJpegPage — FPDFPage_New failed");
        return JNI_FALSE;
    }

    // From here on, any failure must remove the page we just added.
    auto fail = [&](const char *why, FPDF_PAGEOBJECT orphan) -> jboolean {
        LOGE("nativeInsertJpegPage — %s", why);
        if (orphan) FPDFPageObj_Destroy(orphan);
        page.reset();
        FPDFPage_Delete(doc, index);
        return JNI_FALSE;
    };

    FPDF_PAGEOBJECT img = FPDFPageObj_NewImageObj(doc);
    if (!img) return fail("FPDFPageObj_NewImageObj failed", nullptr);

    FPDF_PAGE rawPage = page.get();
    if (!FPDFImageObj_LoadJpegFileInline(&rawPage, 1, img, &fileAccess)) {
        return fail("FPDFImageObj_LoadJpegFileInline failed", img);
    }
    // A JPEG whose header could not be parsed leaves the image without dimensions.
    unsigned int pxW = 0, pxH = 0;
    if (!FPDFImageObj_GetImagePixelSize(img, &pxW, &pxH) || pxW == 0 || pxH == 0) {
        return fail("JPEG could not be decoded (no pixel size)", img);
    }
    if (!FPDFImageObj_SetMatrix(img, w, 0, 0, h, 0, 0)) {
        return fail("FPDFImageObj_SetMatrix failed", img);
    }

    FPDFPage_InsertObject(page.get(), img);  // page now owns img
    if (!FPDFPage_GenerateContent(page.get())) {
        return fail("FPDFPage_GenerateContent failed", nullptr);
    }

    LOGI("nativeInsertJpegPage OK — index %d, %.1fx%.1f pt, %ux%u px",
         index, jWidth, jHeight, pxW, pxH);
    return JNI_TRUE;
}

// ──────────────────────────────────────────────
//  nativeGetPageRotation(long docHandle, int pageIndex) → int
//  /Rotate in degrees (0, 90, 180, 270), or -1 on failure.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jint JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageRotation(
    JNIEnv *, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return -1;

    pdfallrounder::ScopedPdfPage page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return -1;

    int rotation = FPDFPage_GetRotation(page.get());
    if (rotation < 0 || rotation > 3) return -1;
    return static_cast<jint>(rotation * 90);
}

static jfloatArray MakeBoxArray(JNIEnv *env, float l, float b, float r, float t) {
    jfloatArray out = env->NewFloatArray(4);
    if (!out) return nullptr;
    const jfloat values[4] = {l, b, r, t};
    env->SetFloatArrayRegion(out, 0, 4, values);
    return out;
}

// ──────────────────────────────────────────────
//  nativeGetMediaBox(long docHandle, int pageIndex) → float[4] {l, b, r, t}
//  The page's own /MediaBox (unrotated user space). PDFium reads it only from
//  the page dictionary, so when it is absent (e.g. inherited) this falls back to
//  {0, 0, w, h} with the unrotated page size. null if the page can't be loaded.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetMediaBox(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return nullptr;

    pdfallrounder::ScopedPdfPage page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return nullptr;

    float l = 0, b = 0, r = 0, t = 0;
    if (FPDFPage_GetMediaBox(page.get(), &l, &b, &r, &t)) {
        return MakeBoxArray(env, std::min(l, r), std::min(b, t), std::max(l, r), std::max(b, t));
    }
    // FPDF_GetPageWidthF/HeightF are rotation-applied; undo that for the unrotated size.
    float w = FPDF_GetPageWidthF(page.get());
    float h = FPDF_GetPageHeightF(page.get());
    if (FPDFPage_GetRotation(page.get()) % 2 == 1) std::swap(w, h);
    return MakeBoxArray(env, 0.f, 0.f, w, h);
}

// ──────────────────────────────────────────────
//  nativeGetPageBoundingBox(long docHandle, int pageIndex) → float[4] {l, b, r, t}
//  The visible page area in unrotated user space: MediaBox ∩ CropBox, with
//  inheritance resolved (FPDF_GetPageBoundingBox). This is the area a render shows.
//  null if the page can't be loaded.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageBoundingBox(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return nullptr;

    pdfallrounder::ScopedPdfPage page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return nullptr;

    FS_RECTF rect;
    if (!FPDF_GetPageBoundingBox(page.get(), &rect)) return nullptr;
    return MakeBoxArray(env,
                        std::min(rect.left, rect.right), std::min(rect.bottom, rect.top),
                        std::max(rect.left, rect.right), std::max(rect.bottom, rect.top));
}

// ──────────────────────────────────────────────
//  nativeNewDocumentFromPages(long srcDoc, int[] pageIndices) → long
//  New in-memory document with copies of the given pages, in order.
//  Returns an owned handle (caller closes with nativeCloseDocument), or 0.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeNewDocumentFromPages(
    JNIEnv *env, jobject, jlong jSrcDoc, jintArray jPageIndices) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *src = reinterpret_cast<FPDF_DOCUMENT>(jSrcDoc);
    if (!src || !jPageIndices) return 0;

    const jsize count = env->GetArrayLength(jPageIndices);
    // FPDF_ImportPagesByIndex treats an empty list as "all pages"; reject it.
    if (count <= 0) {
        LOGE("nativeNewDocumentFromPages — no page indices");
        return 0;
    }
    std::vector<int> indices(static_cast<size_t>(count));
    env->GetIntArrayRegion(jPageIndices, 0, count, reinterpret_cast<jint *>(indices.data()));
    if (env->ExceptionCheck()) return 0;

    const int srcCount = FPDF_GetPageCount(src);
    for (int idx : indices) {
        if (idx < 0 || idx >= srcCount) {
            LOGE("nativeNewDocumentFromPages — index %d out of range [0,%d)", idx, srcCount);
            return 0;
        }
    }

    pdfallrounder::ScopedPdfDocument dest(FPDF_CreateNewDocument());
    if (!dest) {
        LOGE("nativeNewDocumentFromPages — FPDF_CreateNewDocument failed");
        return 0;
    }
    if (!FPDF_ImportPagesByIndex(dest.get(), src, indices.data(),
                                 static_cast<unsigned long>(indices.size()), 0)) {
        LOGE("nativeNewDocumentFromPages — FPDF_ImportPagesByIndex failed");
        return 0;
    }
    if (FPDF_GetPageCount(dest.get()) != count) {
        LOGE("nativeNewDocumentFromPages — imported %d pages, expected %d",
             FPDF_GetPageCount(dest.get()), static_cast<int>(count));
        return 0;
    }

    LOGI("nativeNewDocumentFromPages OK — %d pages", static_cast<int>(count));
    return reinterpret_cast<jlong>(dest.release());  // ownership passes to Kotlin
}

// ══════════════════════════════════════════════
//  MERGE / SPLIT
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeMergeDocuments(String[] sourcePaths, String outputPath) → boolean
//  Opens each source document, imports all pages sequentially into a new
//  document, and saves the result to [outputPath].
//  Source documents are NOT modified.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeMergeDocuments(
    JNIEnv *env, jobject, jobjectArray jPaths, jstring jOutputPath) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    jsize count = env->GetArrayLength(jPaths);
    if (count == 0) return JNI_FALSE;

    // Create destination document
    raii::Document destDoc(FPDF_CreateNewDocument());
    if (!destDoc) { LOGE("nativeMergeDocuments — FPDF_CreateNewDocument failed"); return JNI_FALSE; }

    int destPageIndex = 0;
    bool firstSource = true;

    for (jsize i = 0; i < count; i++) {
        // Get source path
        jstring jPath = static_cast<jstring>(env->GetObjectArrayElement(jPaths, i));
        if (!jPath) { LOGW("nativeMergeDocuments — null path at index %d", i); continue; }

        const char *path = env->GetStringUTFChars(jPath, nullptr);
        if (!path) continue;

        // Open source document
        FPDF_DOCUMENT srcDoc = FPDF_LoadDocument(path, nullptr);
        env->ReleaseStringUTFChars(jPath, path);

        if (!srcDoc) {
            unsigned long err = FPDF_GetLastError();
            LOGW("nativeMergeDocuments — failed to open source %d (error=%lu)", i, err);
            continue;
        }

        int srcPageCount = FPDF_GetPageCount(srcDoc);
        if (srcPageCount == 0) {
            FPDF_CloseDocument(srcDoc);
            continue;
        }

        // Import all pages from this source (1-indexed range: "1-N")
        char range[32];
        snprintf(range, sizeof(range), "1-%d", srcPageCount);

        FPDF_BOOL ok = FPDF_ImportPages(destDoc.get(), srcDoc, range, destPageIndex);
        if (!ok) {
            LOGW("nativeMergeDocuments — ImportPages failed for source %d", i);
        } else {
            // Copy viewer preferences from the first valid source
            if (firstSource) {
                FPDF_CopyViewerPreferences(destDoc.get(), srcDoc);
                firstSource = false;
            }
            destPageIndex += srcPageCount;
        }

        FPDF_CloseDocument(srcDoc);
    }

    if (destPageIndex == 0) {
        LOGE("nativeMergeDocuments — no pages imported");
        return JNI_FALSE;
    }

    // Save to file
    const char *outPath = env->GetStringUTFChars(jOutputPath, nullptr);
    if (!outPath) return JNI_FALSE;
    FILE *fp = fopen(outPath, "wb");
    env->ReleaseStringUTFChars(jOutputPath, outPath);
    if (!fp) { LOGE("nativeMergeDocuments — fopen failed"); return JNI_FALSE; }

    FileWrite fw = {1, WriteBlockCallback, fp};
    FPDF_BOOL saved = FPDF_SaveAsCopy(destDoc.get(), &fw, FPDF_NO_INCREMENTAL);
    fclose(fp);

    LOGI("nativeMergeDocuments OK — merged %d sources into %d pages", count, destPageIndex);
    return saved ? JNI_TRUE : JNI_FALSE;
}

// ══════════════════════════════════════════════
//  PDF OUTLINE (Table of Contents)
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeGetOutline(long docHandle) → String[]
//  Returns a flat array of alternating [title, pageIndex_string, depth] values
//  representing the document's bookmark hierarchy.
//  Returns empty array if no outline exists.
// ──────────────────────────────────────────────

// Recursive helper: traverse bookmarks and populate the output vector
static void traverseBookmarks(FPDF_DOCUMENT doc, FPDF_BOOKMARK bookmark,
                                std::vector<std::string> &out, int depth) {
    while (bookmark) {
        // Get title as UTF-16LE, convert to UTF-8 jstring
        unsigned long len = FPDFBookmark_GetTitle(bookmark, nullptr, 0);
        if (len > 0) {
            std::vector<unsigned short> titleBuf(len, 0);
            FPDFBookmark_GetTitle(bookmark, titleBuf.data(), len);
            // Convert UTF-16 to UTF-8 (simple ASCII subset for now)
            std::string title;
            for (auto &ch : titleBuf) {
                if (ch == 0) break;
                if (ch <= 127) title += static_cast<char>(ch);
                else title += '?';
            }
            out.push_back(title);
        } else {
            out.push_back("");
        }

        // Get page index
        int pageIdx = -1;
        FPDF_DEST dest = FPDFBookmark_GetDest(doc, bookmark);
        if (dest) {
            pageIdx = FPDFDest_GetDestPageIndex(doc, dest);
        }
        out.push_back(std::to_string(pageIdx));

        // Depth
        out.push_back(std::to_string(depth));

        // Recurse into children
        FPDF_BOOKMARK child = FPDFBookmark_GetFirstChild(doc, bookmark);
        if (child) {
            traverseBookmarks(doc, child, out, depth + 1);
        }

        // Next sibling
        bookmark = FPDFBookmark_GetNextSibling(doc, bookmark);
    }
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetOutline(
    JNIEnv *env, jobject, jlong jDoc) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return nullptr;

    // Find root bookmark
    FPDF_BOOKMARK root = FPDFBookmark_Find(doc, nullptr);
    if (!root) {
        return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);
    }

    std::vector<std::string> flat;
    traverseBookmarks(doc, root, flat, 0);

    // Convert to Java String[]
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(
        static_cast<jsize>(flat.size()), stringClass, nullptr);

    for (size_t i = 0; i < flat.size(); i++) {
        env->SetObjectArrayElement(result, static_cast<jsize>(i),
                                   env->NewStringUTF(flat[i].c_str()));
    }

    LOGI("nativeGetOutline OK — %zu entries", flat.size() / 3);
    return result;
}

// ══════════════════════════════════════════════
//  PDF METADATA
// ══════════════════════════════════════════════

// Helper: read a PDF metadata item via FPDF_GetMetaText
static jstring getMetaItem(JNIEnv *env, FPDF_DOCUMENT doc, const char *key) {
    unsigned long len = FPDF_GetMetaText(doc, key, nullptr, 0);
    if (len == 0) return nullptr;

    std::vector<unsigned short> buf(len, 0);
    FPDF_GetMetaText(doc, key, buf.data(), len);

    return env->NewString(reinterpret_cast<const jchar *>(buf.data()), static_cast<jsize>(len - 1));
}

// ──────────────────────────────────────────────
//  nativeGetMetadata(long docHandle) → String[]
//  Returns [title, author, subject, keywords]
//  Each field is a nullable string (may be null if missing).
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetMetadata(
    JNIEnv *env, jobject, jlong jDoc) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return nullptr;

    const char *keys[] = {"Title", "Author", "Subject", "Keywords", nullptr};
    int count = 4;

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(count, stringClass, nullptr);

    for (int i = 0; i < count; i++) {
        jstring item = getMetaItem(env, doc, keys[i]);
        env->SetObjectArrayElement(result, i, item ? item : nullptr);
    }

    LOGI("nativeGetMetadata OK");
    return result;
}

// ══════════════════════════════════════════════
//  PDF STATISTICS (Font extraction)
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeGetPageFonts(long docHandle, int pageIndex) → String[]
//  Returns flat array of [fontName, fontSize_string] for each text object
//  on the page. May return empty array if page has no text objects.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetPageFonts(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    std::vector<std::string> flat;
    int objCount = FPDFPage_CountObjects(page.get());

    // Load the page's text page ONCE — it covers every text object on the page.
    // (Previously this was loaded and closed inside the per-object loop, which
    // caused O(objects) load/close churn on pages with many text objects.)
    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page.get());
    if (textPage) {
        int charCount = FPDFText_CountChars(textPage);

        for (int i = 0; i < objCount; i++) {
            FPDF_PAGEOBJECT obj = FPDFPage_GetObject(page.get(), i);
            if (!obj) continue;

            int type = FPDFPageObj_GetType(obj);
            if (type != FPDF_PAGEOBJ_TEXT) continue;

            // Get font size using FPDFText_GetFontSize
            // We use char-level font info from the text page
            std::string lastFontName;
            double lastFontSize = 0.0;

            for (int c = 0; c < charCount; c++) {
                unsigned long nameLen = FPDFText_GetFontInfo(textPage, c, nullptr, 0, nullptr);
                if (nameLen > 0) {
                    std::vector<char> fontName(nameLen + 1, 0);
                    FPDFText_GetFontInfo(textPage, c, fontName.data(),
                                         static_cast<unsigned long>(fontName.size()), nullptr);
                    std::string currentFont(fontName.data());
                    double currentSize = FPDFText_GetFontSize(textPage, c);

                    if (currentFont != lastFontName ||
                        std::abs(currentSize - lastFontSize) > 0.5) {
                        flat.push_back(currentFont);
                        char szBuf[16];
                        snprintf(szBuf, sizeof(szBuf), "%.1f", currentSize);
                        flat.push_back(std::string(szBuf));
                        lastFontName = currentFont;
                        lastFontSize = currentSize;
                    }
                }
            }
        }
        FPDFText_ClosePage(textPage);
    }

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(
        static_cast<jsize>(flat.size()), stringClass, nullptr);

    for (size_t i = 0; i < flat.size(); i++) {
        env->SetObjectArrayElement(result, static_cast<jsize>(i),
                                   env->NewStringUTF(flat[i].c_str()));
    }

    LOGI("nativeGetPageFonts OK — page %d, %zu font entries",
         static_cast<int>(jPageIndex), flat.size() / 2);
    return result;
}

// ══════════════════════════════════════════════
//  UNDERLINE ANNOTATION SAVE
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeInsertUnderline(...) — draws a stroked line just below the text
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertUnderline(
    JNIEnv *env, jobject,
    jlong jDoc, jint jPageIndex,
    jfloat jLeft, jfloat jTop, jfloat jRight, jfloat jBottom,
    jint jColor, jfloat jStrokeWidth) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeInsertUnderline — FPDF_LoadPage failed"); return JNI_FALSE; }

    // Create a path for the underline line (just below the text)
    float lineY = jBottom - 2.0f * jStrokeWidth;
    FPDF_PAGEOBJECT path = FPDFPageObj_CreateNewPath(jLeft, lineY);
    if (!path) { LOGE("nativeInsertUnderline — CreateNewPath failed"); return JNI_FALSE; }

    FPDFPath_LineTo(path, jRight, lineY);

    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor        & 0xFF;
    int a = (jColor >> 24) & 0xFF;
    FPDFPageObj_SetStrokeColor(path, r, g, b, a);
    FPDFPageObj_SetStrokeWidth(path, jStrokeWidth);
    // 0=no fill, 1=stroke (we want stroke only)
    FPDFPath_SetDrawMode(path, 0, 1);

    FPDFPage_InsertObject(page.get(), path);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertUnderline OK");
    return JNI_TRUE;
}

// ══════════════════════════════════════════════
//  STRIKETHROUGH ANNOTATION SAVE
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeInsertStrikethrough(...) — draws a stroked line through text middle
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertStrikethrough(
    JNIEnv *env, jobject,
    jlong jDoc, jint jPageIndex,
    jfloat jLeft, jfloat jTop, jfloat jRight, jfloat jBottom,
    jint jColor, jfloat jStrokeWidth) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeInsertStrikethrough — FPDF_LoadPage failed"); return JNI_FALSE; }

    // Through the middle of the rect
    float midY = (jTop + jBottom) / 2.0f;
    FPDF_PAGEOBJECT path = FPDFPageObj_CreateNewPath(jLeft, midY);
    if (!path) { LOGE("nativeInsertStrikethrough — CreateNewPath failed"); return JNI_FALSE; }

    FPDFPath_LineTo(path, jRight, midY);

    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor        & 0xFF;
    int a = (jColor >> 24) & 0xFF;
    FPDFPageObj_SetStrokeColor(path, r, g, b, a);
    FPDFPageObj_SetStrokeWidth(path, jStrokeWidth);
    FPDFPath_SetDrawMode(path, 0, 1);

    FPDFPage_InsertObject(page.get(), path);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertStrikethrough OK");
    return JNI_TRUE;
}

// ══════════════════════════════════════════════
//  WATERMARK ANNOTATION SAVE
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeInsertWatermark(...) — places semi-transparent text diagonally
//  across the page center. Uses a rotated text object.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertWatermark(
    JNIEnv *env, jobject,
    jlong jDoc, jint jPageIndex,
    jstring jText, jint jColor, jfloat jFontSize) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeInsertWatermark — FPDF_LoadPage failed"); return JNI_FALSE; }

    const char *text = env->GetStringUTFChars(jText, nullptr);
    if (!text) return JNI_FALSE;

    // Create text object with a standard font
    FPDF_PAGEOBJECT textObj = FPDFPageObj_NewTextObj(doc, "Helvetica", static_cast<float>(jFontSize));
    if (!textObj) {
        env->ReleaseStringUTFChars(jText, text);
        LOGE("nativeInsertWatermark — FPDFPageObj_NewTextObj failed");
        return JNI_FALSE;
    }

    // Convert to UTF-16LE
    int len = strlen(text);
    std::vector<unsigned short> utf16(len + 1, 0);
    for (int i = 0; i < len; i++) {
        utf16[i] = static_cast<unsigned short>(static_cast<unsigned char>(text[i]));
    }
    utf16[len] = 0;
    FPDFText_SetText(textObj, utf16.data());
    env->ReleaseStringUTFChars(jText, text);

    // Set fill color with transparency for watermark effect
    int a = (jColor >> 24) & 0xFF;
    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor & 0xFF;
    // Ensure alpha is not fully opaque so it acts as a watermark
    if (a > 0x80) a = 0x40;
    FPDFPageObj_SetFillColor(textObj, r, g, b, a);

    // Position at center of page with -45 degree rotation
    double pw = FPDF_GetPageWidth(page.get());
    double ph = FPDF_GetPageHeight(page.get());
    double cx = pw / 2.0;
    double cy = ph / 2.0;

    // Apply rotation transform around center: rotate -45 degrees
    double angle = -45.0 * 3.14159265 / 180.0; // -45° in radians
    double cosA = cos(angle);
    double sinA = sin(angle);
    // Translate to center, rotate, translate back
    // The transform matrix: [cos, sin, -sin, cos, tx, ty]
    double tx = cx * (1.0 - cosA) + cy * sinA;
    double ty = cy * (1.0 - cosA) - cx * sinA;
    FPDFPageObj_Transform(textObj, cosA, sinA, -sinA, cosA, tx, ty);

    FPDFPage_InsertObject(page.get(), textObj);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertWatermark OK");
    return JNI_TRUE;
}

// ══════════════════════════════════════════════
//  TEXT REFLOW — Structured text extraction for flowing layout
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeGetTextLines(long docHandle, int pageIndex) → String[]
//  Returns: [textRun, fontSize_str, textRun, fontSize_str, ...]
//  Each textRun is a word or phrase with uniform font size.
//  Consecutive runs on the same line (similar Y-position) are NOT
//  merged here so the Kotlin side can reflow them freely.
//  Returns empty array if page has no text.
// ──────────────────────────────────────────────

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetTextLines(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page.get());
    if (!textPage) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    int charCount = FPDFText_CountChars(textPage);
    if (charCount <= 0) {
        FPDFText_ClosePage(textPage);
        return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);
    }

    // Container for text runs: [text, fontSize, text, fontSize, ...]
    // DECLARED BEFORE lambdas that capture it — critical for Clang (Android NDK)
    std::vector<std::string> result;

    // Helper: convert wstring to UTF-8 string (no capture needed — pure function)
    auto toUtf8 = [](const std::wstring& ws) -> std::string {
        std::string s;
        for (wchar_t wc : ws) {
            if (wc <= 127) s += static_cast<char>(wc);
            else if (wc <= 0x7FF) { s += static_cast<char>(0xC0 | (wc >> 6)); s += static_cast<char>(0x80 | (wc & 0x3F)); }
            else { s += static_cast<char>(0xE0 | (wc >> 12)); s += static_cast<char>(0x80 | ((wc >> 6) & 0x3F)); s += static_cast<char>(0x80 | (wc & 0x3F)); }
        }
        return s;
    };

    // Lambda captures `result` by reference — `result` must be declared BEFORE this lambda
    auto emitRun = [&](const std::wstring& run, double size) {
        result.push_back(toUtf8(run));
        char szBuf[16];
        snprintf(szBuf, sizeof(szBuf), "%.1f", size);
        result.push_back(std::string(szBuf));
    };

    std::wstring currentRun;
    double currentSize = 0.0;
    double prevCb = 0.0;  // bottom of the previous character (Y-down in PDF coords)
    bool hasCurrent = false;

    // PDF coordinate system: Y-up, origin at bottom-left.
    // As we go DOWN the page, Y values DECREASE.
    // A new line is detected when the current character's top (ct) is
    // significantly below the previous character's bottom (prevCb),
    // indicating a vertical gap between lines.

    for (int i = 0; i < charCount; i++) {
        double size = FPDFText_GetFontSize(textPage, i);
        double cl = 0.0, cr = 0.0, cb = 0.0, ct = 0.0;
        FPDFText_GetCharBox(textPage, i, &cl, &cr, &cb, &ct);

        // Get character as UTF-16
        unsigned short ch[2] = {0, 0};
        FPDFText_GetText(textPage, i, 1, ch);

        if (!hasCurrent) {
            currentSize = size;
            prevCb = cb;
            hasCurrent = true;
        }

        // Detect new line: current char's top is below previous char's bottom
        // with at least 30% of font size gap (accounts for descenders)
        bool newLine = hasCurrent && (ct < prevCb - currentSize * 0.3);

        // Detect font size change (start a new run for different-size text)
        bool sizeChanged = std::abs(size - currentSize) > 0.5;

        if (newLine || sizeChanged) {
            if (!currentRun.empty()) {
                emitRun(currentRun, currentSize);
                currentRun.clear();
            }

            if (newLine) {
                // Check if this is a paragraph break (larger gap)
                // A gap > 1.5x font size between prev bottom and current top
                // indicates a paragraph break rather than just a line break.
                double gap = prevCb - ct;
                if (gap > currentSize * 1.5) {
                    // Emit paragraph break marker
                    result.push_back("");
                    result.push_back("0");
                }
            }

            currentSize = size;
        }

        // Append character to current run
        currentRun.push_back((ch[0] != 0) ? static_cast<wchar_t>(ch[0]) : L' ');

        // Update previous bottom for next iteration
        prevCb = cb;
    }

    // Emit last run
    if (!currentRun.empty()) {
        emitRun(currentRun, currentSize);
    }

    FPDFText_ClosePage(textPage);

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray arr = env->NewObjectArray(
        static_cast<jsize>(result.size()), stringClass, nullptr);

    for (size_t i = 0; i < result.size(); i++) {
        env->SetObjectArrayElement(arr, static_cast<jsize>(i),
                                   env->NewStringUTF(result[i].c_str()));
    }

    LOGI("nativeGetTextLines OK — %zu runs", result.size() / 2);
    return arr;
}

// ══════════════════════════════════════════════
//  IMAGE EXTRACTION
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeExtractPageImages(long docHandle, int pageIndex) → Object[]
//  Returns an array of Object[2] per image:
//    [0] = byte[] BGRA pixel data
//    [1] = String containing "width,height,left,top,right,bottom"
//  Empty array if no images found.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeExtractPageImages(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);

    // Kotlin declares the result as a non-null Array<Array<Any>>, so the outer
    // array's element type must be Object[] and "no images" must be an empty
    // array, never null.
    jclass pairClass = env->FindClass("[Ljava/lang/Object;");
    if (!pairClass) return nullptr;
    auto emptyResult = [&]() { return env->NewObjectArray(0, pairClass, nullptr); };

    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return emptyResult();

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return emptyResult();

    int objCount = FPDFPage_CountObjects(page.get());
    if (objCount <= 0) return emptyResult();

    // Use jobjectArray of Object[] so we can mix byte[] and String
    // Each image is an Object[2]: [byte[] pixels, String "w,h,l,t,r,b"]
    std::vector<std::vector<char>> pixelBuffers;
    std::vector<std::string> metaInfos;

    for (int i = 0; i < objCount; i++) {
        FPDF_PAGEOBJECT obj = FPDFPage_GetObject(page.get(), i);
        if (!obj) continue;

        if (FPDFPageObj_GetType(obj) != FPDF_PAGEOBJ_IMAGE) continue;

        // Get the image bitmap
        FPDF_BITMAP bitmap = FPDFImageObj_GetBitmap(obj);
        if (!bitmap) continue;

        int w = FPDFBitmap_GetWidth(bitmap);
        int h = FPDFBitmap_GetHeight(bitmap);
        if (w <= 0 || h <= 0) {
            FPDFBitmap_Destroy(bitmap);
            continue;
        }

        // Get pixel data (BGRA format)
        const unsigned char *pixels =
            static_cast<const unsigned char *>(FPDFBitmap_GetBuffer(bitmap));
        int stride = FPDFBitmap_GetStride(bitmap);

        std::vector<char> buf(stride * h);
        memcpy(buf.data(), pixels, stride * h);

        // Get position on the page via matrix
        FS_MATRIX matrix;
        double left = 0, top = 0, right = 0, bottom = 0;
        if (FPDFPageObj_GetMatrix(obj, &matrix)) {
            // The four corners of the image in PDF coords (origin bottom-left)
            double x0 = 0, y0 = 0;
            double x1 = matrix.a * w + matrix.c * h + matrix.e;
            double y1 = matrix.b * w + matrix.d * h + matrix.f;
            // Include both (0,0) and (w,h) transformed
            left = fmin(0, x1);
            top = fmax(0, y1);
            right = fmax(0, x1);
            bottom = fmin(0, y1);
        }

        char metaBuf[128];
        snprintf(metaBuf, sizeof(metaBuf), "%d,%d,%.1f,%.1f,%.1f,%.1f",
                 w, h, left, bottom, right, top);

        pixelBuffers.push_back(std::move(buf));
        metaInfos.push_back(std::string(metaBuf));

        FPDFBitmap_Destroy(bitmap);
    }

    jsize count = static_cast<jsize>(pixelBuffers.size());
    if (count == 0) return emptyResult();

    // Build Object[][] where each element is an Object[2] { byte[], String }
    jclass objClass = env->FindClass("java/lang/Object");

    jobjectArray result = env->NewObjectArray(count, pairClass, nullptr);

    for (jsize i = 0; i < count; i++) {
        jobjectArray pair = env->NewObjectArray(2, objClass, nullptr);

        // byte[]
        jbyteArray byteArr = env->NewByteArray(
            static_cast<jsize>(pixelBuffers[i].size()));
        env->SetByteArrayRegion(byteArr, 0,
            static_cast<jsize>(pixelBuffers[i].size()),
            reinterpret_cast<const jbyte *>(pixelBuffers[i].data()));
        env->SetObjectArrayElement(pair, 0, byteArr);
        env->DeleteLocalRef(byteArr);

        // String metadata
        jstring metaStr = env->NewStringUTF(metaInfos[i].c_str());
        env->SetObjectArrayElement(pair, 1, metaStr);
        env->DeleteLocalRef(metaStr);

        env->SetObjectArrayElement(result, i, pair);
        env->DeleteLocalRef(pair);
    }

    LOGI("nativeExtractPageImages OK — page %d, %d images",
         static_cast<int>(jPageIndex), count);
    return result;
}

// ══════════════════════════════════════════════
//  PASSWORD PROTECTION
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeOpenDocWithPassword(String path, String password) → long
//  Opens a password-protected PDF document.
//  Returns 0 on failure. Use nativeGetLastError() for diagnostics.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jlong JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeOpenDocWithPassword(
    JNIEnv *env, jobject /*thiz*/, jstring jPath, jstring jPassword) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    const char *path = env->GetStringUTFChars(jPath, nullptr);
    if (!path) return 0;

    const char *password = env->GetStringUTFChars(jPassword, nullptr);
    if (!password) {
        env->ReleaseStringUTFChars(jPath, path);
        return 0;
    }

    FPDF_DOCUMENT doc = FPDF_LoadDocument(path, password);
    env->ReleaseStringUTFChars(jPassword, password);
    env->ReleaseStringUTFChars(jPath, path);

    if (!doc) {
        unsigned long err = FPDF_GetLastError();
        LOGI("nativeOpenDocWithPassword — failed, error=%lu", err);
        return 0;
    }

    LOGI("nativeOpenDocWithPassword OK, handle=%p", static_cast<void*>(doc));
    return reinterpret_cast<jlong>(doc);
}

// ──────────────────────────────────────────────
//  nativeDocHasPermissions(long docHandle) → int
//  Returns the document permissions bitmask.
//  Bit 1 set  = document can be modified
//  Bit 3 set  = text can be copied
//  Bit 8 set  = document can be filled with forms
//  -1 on error.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jint JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeDocHasPermissions(
    JNIEnv *, jobject, jlong jDoc) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return -1;

    unsigned long perms = FPDF_GetDocPermissions(doc);
    return static_cast<jint>(perms);
}

// ══════════════════════════════════════════════
//  FORM FILLING — AcroForm field detection & value setting
// ══════════════════════════════════════════════

// ──────────────────────────────────────────────
//  nativeGetFormFields(long docHandle, int pageIndex) → String[]
//  Returns flat array of [name, type_str, value, left, top, right, bottom]
//  for each widget annotation (form field) on the given page.
//  Supported types: "Tx" (text), "Btn" (button/checkbox), "Ch" (choice/list)
//  Returns empty array if no fields found.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeGetFormFields(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);

    std::vector<std::string> flat;
    int annotCount = FPDFPage_GetAnnotCount(page.get());

    for (int i = 0; i < annotCount; i++) {
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page.get(), i);
        if (!annot) continue;

        FPDF_ANNOTATION_SUBTYPE subtype = FPDFAnnot_GetSubtype(annot);
        if (subtype != FPDF_ANNOT_WIDGET) {
            FPDFPage_CloseAnnot(annot);
            continue;
        }

        // Get field type from "FT" key
        unsigned long ftLen = FPDFAnnot_GetStringValue(annot, "FT", nullptr, 0);
        std::string fieldType;
        if (ftLen > 0) {
            std::vector<unsigned short> ftBuf(ftLen, 0);
            FPDFAnnot_GetStringValue(annot, "FT", ftBuf.data(), ftLen);
            for (auto &ch : ftBuf) {
                if (ch == 0) break;
                fieldType += static_cast<char>(ch & 0xFF);
            }
        }

        // Get field name from "T" key
        unsigned long nameLen = FPDFAnnot_GetStringValue(annot, "T", nullptr, 0);
        std::string fieldName;
        if (nameLen > 0) {
            std::vector<unsigned short> nameBuf(nameLen, 0);
            FPDFAnnot_GetStringValue(annot, "T", nameBuf.data(), nameLen);
            for (auto &ch : nameBuf) {
                if (ch == 0) break;
                fieldName += (ch <= 127) ? static_cast<char>(ch) : '?';
            }
        }

        // Get current value from "V" key
        unsigned long valLen = FPDFAnnot_GetStringValue(annot, "V", nullptr, 0);
        std::string fieldValue;
        if (valLen > 0) {
            std::vector<unsigned short> valBuf(valLen, 0);
            FPDFAnnot_GetStringValue(annot, "V", valBuf.data(), valLen);
            for (auto &ch : valBuf) {
                if (ch == 0) break;
                fieldValue += (ch <= 127) ? static_cast<char>(ch) : '?';
            }
        }

        // Get annotation rect
        FS_RECTF rect;
        if (!FPDFAnnot_GetRect(annot, &rect)) {
            rect.left = rect.top = rect.right = rect.bottom = 0;
        }

        FPDFPage_CloseAnnot(annot);

        // Skip fields with no name (orphan annotations)
        if (fieldName.empty() && fieldType.empty()) continue;
        if (fieldName.empty()) fieldName = "UntitledField";

        flat.push_back(fieldName);
        flat.push_back(fieldType.empty() ? "Tx" : fieldType);  // default to text
        flat.push_back(fieldValue);

        char buf[64];
        snprintf(buf, sizeof(buf), "%.2f", rect.left);
        flat.push_back(buf);
        snprintf(buf, sizeof(buf), "%.2f", rect.top);
        flat.push_back(buf);
        snprintf(buf, sizeof(buf), "%.2f", rect.right);
        flat.push_back(buf);
        snprintf(buf, sizeof(buf), "%.2f", rect.bottom);
        flat.push_back(buf);
    }

    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(
        static_cast<jsize>(flat.size()), stringClass, nullptr);
    for (size_t i = 0; i < flat.size(); i++) {
        env->SetObjectArrayElement(result, static_cast<jsize>(i),
                                   env->NewStringUTF(flat[i].c_str()));
    }

    LOGI("nativeGetFormFields OK — page %d, %zu fields",
         static_cast<int>(jPageIndex), flat.size() / 7);
    return result;
}

// ──────────────────────────────────────────────
//  nativeSetFormFieldValue(long docHandle, int pageIndex,
//                           String fieldName, String value) → boolean
//  Sets the "V" (value) key on a widget annotation matching [fieldName].
//  Returns true if the field was found and updated.
// ──────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeSetFormFieldValue(
    JNIEnv *env, jobject,
    jlong jDoc, jint jPageIndex,
    jstring jFieldName, jstring jNewValue) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGW("nativeSetFormFieldValue — FPDF_LoadPage failed"); return JNI_FALSE; }

    const char *nameCStr = env->GetStringUTFChars(jFieldName, nullptr);
    if (!nameCStr) return JNI_FALSE;

    int annotCount = FPDFPage_GetAnnotCount(page.get());
    bool found = false;

    for (int i = 0; i < annotCount; i++) {
        FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page.get(), i);
        if (!annot) continue;

        FPDF_ANNOTATION_SUBTYPE subtype = FPDFAnnot_GetSubtype(annot);
        if (subtype != FPDF_ANNOT_WIDGET) {
            FPDFPage_CloseAnnot(annot);
            continue;
        }

        // Read field name
        unsigned long nameLen = FPDFAnnot_GetStringValue(annot, "T", nullptr, 0);
        std::string curName;
        if (nameLen > 0) {
            std::vector<unsigned short> nameBuf(nameLen, 0);
            FPDFAnnot_GetStringValue(annot, "T", nameBuf.data(), nameLen);
            for (auto &ch : nameBuf) {
                if (ch == 0) break;
                curName += (ch <= 127) ? static_cast<char>(ch) : '?';
            }
        }

        if (curName == nameCStr) {
            // Convert new value to UTF-16LE
            const char *valCStr = env->GetStringUTFChars(jNewValue, nullptr);
            if (valCStr) {
                int vlen = strlen(valCStr);
                std::vector<unsigned short> utf16(vlen + 1, 0);
                for (int j = 0; j < vlen; j++) {
                    utf16[j] = static_cast<unsigned short>(
                        static_cast<unsigned char>(valCStr[j]));
                }
                utf16[vlen] = 0;

                FPDFAnnot_SetStringValue(annot, "V", utf16.data());
                FPDFAnnot_SetStringValue(annot, "AS", utf16.data());  // appearance state
                env->ReleaseStringUTFChars(jNewValue, valCStr);
            }
            found = true;
        }

        FPDFPage_CloseAnnot(annot);
        if (found) break;
    }

    env->ReleaseStringUTFChars(jFieldName, nameCStr);

    if (found) {
        FPDFPage_GenerateContent(page.get());
        LOGI("nativeSetFormFieldValue OK — field '%s'", nameCStr);
    } else {
        LOGW("nativeSetFormFieldValue — field '%s' not found", nameCStr);
    }

    return found ? JNI_TRUE : JNI_FALSE;
}

// ══════════════════════════════════════════════
//  IMAGE INSERTION
// ══════════════════════════════════════════════

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertImage(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex,
    jbyteArray jPixels, jint jW, jint jH,
    jfloat jX, jfloat jY, jfloat jDrawW, jfloat jDrawH) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeInsertImage — FPDF_LoadPage failed"); return JNI_FALSE; }

    jbyte *pixels = env->GetByteArrayElements(jPixels, nullptr);
    if (!pixels) return JNI_FALSE;

    FPDF_BITMAP bm = FPDFBitmap_CreateEx(jW, jH, FPDFBitmap_BGRA, pixels, jW * 4);
    if (!bm) {
        env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
        return JNI_FALSE;
    }

    FPDF_PAGEOBJECT img = FPDFPageObj_NewImageObj(doc);
    if (!img) {
        FPDFBitmap_Destroy(bm);
        env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
        return JNI_FALSE;
    }

    // Load bitmap into image object. Use FPDFImageObj_SetBitmap to avoid copy if possible,
    // but PDFium might still copy.
    FPDF_PAGE p = page.get();
    if (!FPDFImageObj_SetBitmap(&p, 1, img, bm)) {
        LOGE("nativeInsertImage — FPDFImageObj_SetBitmap failed");
        FPDFPageObj_Destroy(img);
        FPDFBitmap_Destroy(bm);
        env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);
        return JNI_FALSE;
    }

    // Scale and position. PDFium images are 1x1 by default at (0,0).
    // Matrix: [a, b, c, d, e, f] -> [scaleX, 0, 0, scaleY, x, y]
    // Note: PDF Y is up, but standard transform logic applies.
    FPDFPageObj_Transform(img, jDrawW, 0, 0, jDrawH, jX, jY);

    FPDFPage_InsertObject(page.get(), img);
    FPDFPage_GenerateContent(page.get());

    FPDFBitmap_Destroy(bm);
    env->ReleaseByteArrayElements(jPixels, pixels, JNI_ABORT);

    LOGI("nativeInsertImage OK — %dx%d image at (%.1f, %.1f) scaled to %.1fx%.1f",
         jW, jH, jX, jY, jDrawW, jDrawH);
    return JNI_TRUE;
}

// ══════════════════════════════════════════════
//  TEXTBOX ANNOTATION SAVE
// ══════════════════════════════════════════════

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeInsertText(
    JNIEnv *env, jobject, jlong jDoc, jint jPageIndex,
    jstring jText, jfloat jX, jfloat jY, jfloat jSize, jint jColor) {

    std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
    auto *doc = reinterpret_cast<FPDF_DOCUMENT>(jDoc);
    if (!doc) return JNI_FALSE;

    raii::Page page(FPDF_LoadPage(doc, static_cast<int>(jPageIndex)));
    if (!page) { LOGE("nativeInsertText — FPDF_LoadPage failed"); return JNI_FALSE; }

    const char *text = env->GetStringUTFChars(jText, nullptr);
    if (!text) return JNI_FALSE;

    // Create text object using standard font (Helvetica, built into PDFium)
    FPDF_PAGEOBJECT textObj = FPDFPageObj_NewTextObj(doc, "Helvetica", static_cast<float>(jSize));
    if (!textObj) {
        env->ReleaseStringUTFChars(jText, text);
        LOGE("nativeInsertText — FPDFPageObj_NewTextObj failed");
        return JNI_FALSE;
    }

    // Convert UTF-8 (ASCII-compatible) to UTF-16LE for PDFium
    int len = strlen(text);
    std::vector<unsigned short> utf16(len + 1, 0);
    for (int i = 0; i < len; i++) {
        utf16[i] = static_cast<unsigned short>(static_cast<unsigned char>(text[i]));
    }
    utf16[len] = 0;

    FPDFText_SetText(textObj, utf16.data());
    env->ReleaseStringUTFChars(jText, text);

    // Position the text
    FPDFPageObj_Transform(textObj, 1.0, 0, 0, 1.0, jX, jY);

    // Set fill color
    int a = (jColor >> 24) & 0xFF;
    int r = (jColor >> 16) & 0xFF;
    int g = (jColor >>  8) & 0xFF;
    int b =  jColor        & 0xFF;
    FPDFPageObj_SetFillColor(textObj, r, g, b, a);

    FPDFPage_InsertObject(page.get(), textObj);
    FPDFPage_GenerateContent(page.get());

    LOGI("nativeInsertText OK — \"%s\" at (%.1f, %.1f)", text, jX, jY);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pdfallrounder_app_core_nativebridge_NativePdfBridge_nativeRenderPageToBitmap(
 JNIEnv *env, jobject,
 jlong jPage, jobject jBitmap,
 jint jStartX, jint jStartY,
 jint jSizeX, jint jSizeY,
 jint jRotate, jint jFlags) {

 std::lock_guard<std::recursive_mutex> lock(g_pdfium_mutex);
 auto *page = reinterpret_cast<FPDF_PAGE>(jPage);
 if (!page || !jBitmap) return JNI_FALSE;

 AndroidBitmapInfo info;
 void *pixels = nullptr;

 if (AndroidBitmap_getInfo(env, jBitmap, &info) < 0) return JNI_FALSE;
 if (AndroidBitmap_lockPixels(env, jBitmap, &pixels) < 0) return JNI_FALSE;

 FPDF_BITMAP fpdf_bitmap = FPDFBitmap_CreateEx(
 info.width,
 info.height,
 FPDFBitmap_BGRA,
 pixels,
 static_cast<int>(info.stride)
 );

 if (!fpdf_bitmap) {
 AndroidBitmap_unlockPixels(env, jBitmap);
 return JNI_FALSE;
 }

 // Clear background to white
 FPDFBitmap_FillRect(fpdf_bitmap, 0, 0, info.width, info.height, 0xFFFFFFFF);

 FPDF_RenderPageBitmap(
 fpdf_bitmap,
 page,
 static_cast<int>(jStartX),
 static_cast<int>(jStartY),
 static_cast<int>(jSizeX),
 static_cast<int>(jSizeY),
 static_cast<int>(jRotate),
 static_cast<int>(jFlags)
 );

 FPDFBitmap_Destroy(fpdf_bitmap);
 AndroidBitmap_unlockPixels(env, jBitmap);

 return JNI_TRUE;
}
