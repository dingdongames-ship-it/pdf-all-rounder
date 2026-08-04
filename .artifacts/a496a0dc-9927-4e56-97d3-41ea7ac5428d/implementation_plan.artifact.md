# Bug Fixes and Stability Improvements for PDF All Rounder

This plan addresses critical bugs related to coordinate system mismatches between Android and PDFium, thread-safety issues in native resource management, and resource leaks.

## Proposed Changes

### Core Rendering & Stability
#### [MODIFY] [PDFRenderer.kt](file:///E:/Coded%20Software%20in%20Python/PDF%20All%20Rounder/app/src/main/java/com/pdfallrounder/app/presentation/ui/reader/PDFRenderer.kt)
- Synchronize access to `pageHandleCache` to prevent race conditions on `Dispatchers.IO`.
- Ensure old documents are closed before opening new ones in `open` and `openWithPassword`.

#### [MODIFY] [PDFReaderViewModel.kt](file:///E:/Coded%20Software%20in%20Python/PDF%20All%20Rounder/app/src/main/java/com/pdfallrounder/app/presentation/viewmodel/PDFReaderViewModel.kt)
- Synchronize access to `textPageHandles`.
- Fix search highlight coordinate mapping by correctly applying the `scale` factor and `pdfHeight` flip.

### Annotation & Editor (Critical Bug)
#### [MODIFY] [AnnotationOverlay.kt](file:///E:/Coded%20Software%20in%20Python/PDF%20All%20Rounder/app/src/main/java/com/pdfallrounder/app/presentation/ui/editor/AnnotationOverlay.kt)
- Add logic to convert between **Android Pixel coordinates** and **PDF Point coordinates**.
- Implement a `setPdfDimensions(width, height)` method to allow correct scaling.
- Ensure all callbacks return coordinates in PDF Point units.

#### [MODIFY] [PDFEditorViewModel.kt](file:///E:/Coded%20Software%20in%20Python/PDF%20All%20Rounder/app/src/main/java/com/pdfallrounder/app/presentation/viewmodel/PDFEditorViewModel.kt)
- Store all `PDFAnnotation` objects in **PDF Point coordinates**.
- Update `saveAnnotationsToDoc` to ensure coordinates are correctly passed to the native bridge (ensuring Y-up alignment).

### UI & UX
#### [MODIFY] [PDFReaderScreen.kt](file:///E:/Coded%20Software%20in%20Python/PDF%20All%20Rounder/app/src/main/java/com/pdfallrounder/app/presentation/ui/reader/PDFReaderScreen.kt)
- Update icons to be more descriptive where appropriate.

## Verification Plan

### Automated Tests
- Run existing unit tests (if any) to ensure no regressions.

### Manual Verification
- **Search Test:** Open a PDF, search for a word, and verify the highlight perfectly overlaps the text at different zoom levels.
- **Annotation Test:** Draw a stroke and add a highlight in the editor, save the PDF, and open it in another PDF viewer (or the app's reader) to verify the annotations are in the correct place.
- **Concurrent Access Test:** Rapidly navigate pages to ensure no `ConcurrentModificationException` occurs in the caches.
