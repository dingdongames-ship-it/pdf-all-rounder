#ifndef PDF_ALL_ROUNDER_PDFIUM_RAII_H
#define PDF_ALL_ROUNDER_PDFIUM_RAII_H

#include <memory>
#include <fpdfview.h>
#include <fpdf_doc.h>
#include <fpdf_edit.h>
#include <fpdf_annot.h>

// ──────────────────────────────────────────────
// PDFium Resource Deleters (invoked on scope exit)
// ──────────────────────────────────────────────

struct FPDFDocumentDeleter {
    void operator()(FPDF_DOCUMENT d) noexcept {
        if (d) FPDF_CloseDocument(d);
    }
};

struct FPDFPageDeleter {
    void operator()(FPDF_PAGE p) noexcept {
        if (p) FPDF_ClosePage(p);
    }
};

struct FPDFBitmapDeleter {
    void operator()(FPDF_BITMAP b) noexcept {
        if (b) FPDFBitmap_Destroy(b);
    }
};

struct FPDFTextPageDeleter {
    void operator()(FPDF_TEXTPAGE t) noexcept {
        if (t) FPDFText_ClosePage(t);
    }
};

// ──────────────────────────────────────────────
// RAII Handles (unique_ptr with custom deleter)
// ──────────────────────────────────────────────
//
// Usage:
//   auto doc = raii::Document(FPDF_LoadDocument(...));
//   auto page = raii::Page(FPDF_LoadPage(doc.get(), 0));
//   // No manual cleanup needed — destructors fire automatically.

namespace raii {

using Document  = std::unique_ptr<std::remove_pointer_t<FPDF_DOCUMENT>, FPDFDocumentDeleter>;
using Page      = std::unique_ptr<std::remove_pointer_t<FPDF_PAGE>,     FPDFPageDeleter>;
using Bitmap    = std::unique_ptr<std::remove_pointer_t<FPDF_BITMAP>,   FPDFBitmapDeleter>;
using TextPage  = std::unique_ptr<std::remove_pointer_t<FPDF_TEXTPAGE>, FPDFTextPageDeleter>;

}  // namespace raii

#endif  // PDF_ALL_ROUNDER_PDFIUM_RAII_H
