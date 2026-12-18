#pragma once

#include <android/bitmap.h>
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <memory>
#include "fpdf_edit.h"
#include "fpdf_flatten.h"
#include "fpdf_formfill.h"
#include "fpdfview.h"

namespace pdfallrounder {

// --- PDFium Handle Deleters ---
struct DocumentDeleter {
    void operator()(FPDF_DOCUMENT doc) const noexcept {
        if (doc) FPDF_CloseDocument(doc);
    }
};

struct PageDeleter {
    void operator()(FPDF_PAGE page) const noexcept {
        if (page) FPDF_ClosePage(page);
    }
};

struct BitmapDeleter {
    void operator()(FPDF_BITMAP bmp) const noexcept {
        if (bmp) FPDFBitmap_Destroy(bmp);
    }
};

struct FormHandleDeleter {
    void operator()(FPDF_FORMHANDLE form) const noexcept {
        if (form) FPDFDOC_ExitFormFillEnvironment(form);
    }
};

using ScopedPdfDocument = std::unique_ptr<std::remove_pointer_t<FPDF_DOCUMENT>, DocumentDeleter>;
using ScopedPdfPage     = std::unique_ptr<std::remove_pointer_t<FPDF_PAGE>, PageDeleter>;
using ScopedPdfBitmap   = std::unique_ptr<std::remove_pointer_t<FPDF_BITMAP>, BitmapDeleter>;
using ScopedFormHandle  = std::unique_ptr<std::remove_pointer_t<FPDF_FORMHANDLE>, FormHandleDeleter>;

// --- Zero-Copy Android Bitmap Lock Guard ---
class ScopedBitmapPixels {
public:
    ScopedBitmapPixels(JNIEnv* env, jobject bitmap)
        : env_(env), bitmap_(bitmap), pixels_(nullptr), locked_(false) {
        if (!env_ || !bitmap_) return;
        if (AndroidBitmap_getInfo(env_, bitmap_, &info_) != ANDROID_BITMAP_RESULT_SUCCESS) {
            return;
        }
        // Require RGBA_8888 so stride and 4-byte pixel math are guaranteed
        if (info_.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
            return;
        }
        if (AndroidBitmap_lockPixels(env_, bitmap_, &pixels_) == ANDROID_BITMAP_RESULT_SUCCESS) {
            locked_ = true;
        }
    }

    ~ScopedBitmapPixels() {
        if (locked_ && env_ && bitmap_) {
            AndroidBitmap_unlockPixels(env_, bitmap_);
        }
    }

    ScopedBitmapPixels(const ScopedBitmapPixels&) = delete;
    ScopedBitmapPixels& operator=(const ScopedBitmapPixels&) = delete;

    bool isValid() const noexcept { return locked_ && pixels_ != nullptr; }
    void* pixels() const noexcept { return pixels_; }
    uint32_t width() const noexcept { return info_.width; }
    uint32_t height() const noexcept { return info_.height; }
    uint32_t stride() const noexcept { return info_.stride; }

private:
    JNIEnv* env_;
    jobject bitmap_;
    AndroidBitmapInfo info_{};
    void* pixels_;
    bool locked_;
};

// --- DPI-Clamping Guard (Prevents A0 / Poster Native OOM) ---
struct RenderDimensions {
    int widthPx;
    int heightPx;
    double effectiveDpi;
};

inline RenderDimensions computeSafeRenderDimensions(
    double pageWidthPts,
    double pageHeightPts,
    double targetDpi = 200.0,
    int maxEdgePx = 4096,
    size_t maxBudgetBytes = 40ULL * 1024ULL * 1024ULL // 40 MB cap
) {
    if (pageWidthPts <= 0.0 || pageHeightPts <= 0.0) {
        return {1, 1, 72.0};
    }

    double scale = targetDpi / 72.0;
    double rawW = pageWidthPts * scale;
    double rawH = pageHeightPts * scale;

    // 1. Clamp longest edge
    double maxDim = std::max(rawW, rawH);
    if (maxDim > static_cast<double>(maxEdgePx)) {
        double edgeFactor = static_cast<double>(maxEdgePx) / maxDim;
        rawW *= edgeFactor;
        rawH *= edgeFactor;
        scale *= edgeFactor;
    }

    // 2. Clamp total RGBA byte budget (4 bytes per pixel)
    double maxPixels = static_cast<double>(maxBudgetBytes / 4ULL);
    double totalPixels = rawW * rawH;
    if (totalPixels > maxPixels) {
        double areaFactor = std::sqrt(maxPixels / totalPixels);
        rawW *= areaFactor;
        rawH *= areaFactor;
        scale *= areaFactor;
    }

    int finalW = std::max(1, static_cast<int>(std::floor(rawW)));
    int finalH = std::max(1, static_cast<int>(std::floor(rawH)));
    return {finalW, finalH, scale * 72.0};
}

} // namespace pdfallrounder
