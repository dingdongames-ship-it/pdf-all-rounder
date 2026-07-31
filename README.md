# PDF All Rounder

A high-performance, locally-executing PDF Reader, Editor, and Converter for Android. Built with Kotlin + Jetpack Compose + C++ (PDFium) JNI.

**Target APK size:** ~12 MB  
**Build environment:** JDK 21, Gradle 8.7, AGP 8.5.2, compileSdk 36, minSdk 24

---

## Quick Start

### Prerequisites
1. **JDK 21** — [download](https://jdk.java.net/21/)
2. **Android Studio** 2024+ with Android SDK 36
3. **NDK r26+** — install via SDK Manager → SDK Tools → NDK (Side-by-side)
4. **CMake 3.22.1+** — install via SDK Manager

### Setup
```bash
# 1. Set your SDK path
echo "sdk.dir=C\:\\Users\\<You>\\AppData\\Local\\Android\\Sdk" > local.properties

# 2. Download prebuilt PDFium binaries
bash app/src/main/cpp/fetch_pdfium.sh

# 3. Build
./gradlew :app:assembleDebug
```

The AAB output will be at `app/build/outputs/bundle/debug/app-debug.aab`.

---

## Architecture

```
                   ┌─────────────────────────┐
                   │    Compose UI Screens    │
                   │  ReaderScreen           │
                   │  PDFReaderScreen        │
                   │  PDFEditorScreen        │
                   │  PDFScannerScreen        │
                   └──────────┬──────────────┘
                              │ states & events
                   ┌──────────▼──────────────┐
                   │      ViewModels          │
                   │  FileListViewModel       │
                   │  PDFReaderViewModel      │
                   │  PDFEditorViewModel      │
                   │  PDFScannerViewModel     │
                   └──────────┬──────────────┘
                              │
              ┌───────────────┼────────────────┐
              │               │                │
   ┌──────────▼──────┐ ┌──────▼──────┐ ┌──────▼──────────┐
   │  Room (SQLite)  │ │  PDFBridge  │ │  CameraX + ML   │
   │  PDFDocument    │ │  (JNI)      │ │  Kit + ONNX      │
   │  PDFDao         │ │   14 extern │ │                  │
   └─────────────────┘ │   functions │ └─────────────────┘
                        └──────┬──────┘
                               │ JNI
                        ┌──────▼──────┐
                        │  C++ Engine │
                        │  PDFium     │
                        │  14 exports │
                        │  RAII safe  │
                        └─────────────┘
```

## File Structure (42 source files)

```
PDF All Rounder/
├── gradle/
│   ├── libs.versions.toml          # Version catalog
│   └── wrapper/
│       └── gradle-wrapper.properties
├── build.gradle.kts                # AGP 8.5.2, Kotlin 2.0.21, KSP
├── settings.gradle.kts
├── gradle.properties               # R8 fullMode, parallel, caching
├── .github/workflows/build.yml     # CI: JDK 21, NDK r26, lint + test + AAB
│
├── app/
│   ├── build.gradle.kts            # compileSdk 36, KSP, Room, CameraX, ONNX
│   ├── proguard-rules.pro          # JNI, Room, ML Kit, ONNX keep rules
│   ├── src/main/
│   │   ├── AndroidManifest.xml
│   │   ├── res/                    # Themes, colors, strings, XML config
│   │   ├── cpp/
│   │   │   ├── CMakeLists.txt
│   │   │   ├── pdfium_raii.h       # RAII wrappers (Document, Page, Bitmap)
│   │   │   ├── pdf_bridge.cpp      # 14 JNI exports
│   │   │   ├── fetch_pdfium.sh     # Prebuilt .so downloader
│   │   │   └── pdfium/             # Target dir for downloaded .so files
│   │   └── java/com/pdfallrounder/app/
│   │       ├── PDFAllRounderApp.kt
│   │       ├── native/PDFBridge.kt
│   │       ├── domain/model/
│   │       │   ├── PDFDocument.kt
│   │       │   └── PDFAnnotation.kt
│   │       ├── data/
│   │       │   ├── local/db/       # Room entity, DAO, database
│   │       │   ├── repository/     # PDFRepository
│   │       │   ├── indexer/        # PDFFileIndexer + FileObserver
│   │       │   └── ml/             # TextSummarizer (ONNX wrapper)
│   │       └── presentation/
│   │           ├── MainActivity.kt
│   │           ├── permission/     # StoragePermissionHelper
│   │           ├── viewmodel/      # 4 ViewModels
│   │           └── ui/
│   │               ├── reader/     # ReaderScreen, PDFReaderScreen, PDFView, PDFRenderer
│   │               ├── editor/     # PDFEditorScreen, AnnotationOverlay
│   │               └── scanner/    # PDFScannerScreen (CameraX)
```

---

## Features by Step

### Step 1 — Build System
- Kotlin 2.0.21 + AGP 8.5.2 + Gradle 8.7
- JDK 21 toolchain, compileSdk 36, targetSdk 36, minSdk 24
- Android App Bundle (.aab) with density+ABI splits
- R8 full mode with strict shrinking rules
- Version catalog (`gradle/libs.versions.toml`)
- KSP for Room annotation processing
- CI pipeline (GitHub Actions)

### Step 2 — Native Engine
- C++ PDFium JNI bridge with RAII wrappers (`pdfium_raii.h`)
- 14 JNI exports: init, destroy, open, close, load page, render bitmap, etc.
- LRU page handle cache (max 5 pages)
- BGRA pixel rendering with `FPDFBitmap_BGRA` + `FPDF_REVERSE_BYTE_ORDER`

### Step 3 — File Indexer
- Room database with `PDFDocumentEntity` + `PDFDao` (full CRUD + search)
- `PDFFileIndexer` — recursive filesystem scan + `FileObserver` watchers
- `PDFRepository` bridging entities ↔ domain models
- `MANAGE_EXTERNAL_STORAGE` permission flow
- File list UI with `LazyColumn`, `DocumentCard`, empty state

### Step 4 — PDF Renderer
- `PDFView` — custom `View` with pinch-to-zoom, pan, double-tap zoom toggle
- Matrix-based transform with bounded panning (`clampTransform`)
- `PDFPageView` via `AndroidView` interop
- Page slider navigation, zoom percentage indicator
- Loading and error states

### Step 5 — Editor & Annotations
- `PDFAnnotation` sealed class: `PathStroke`, `TextBox`, `Highlight`
- `AnnotationOverlay` — transparent Canvas overlay for drawing
- Tool modes: DRAW, HIGHLIGHT, TEXT
- Colour swatches, stroke width indicator
- PDFView disabled during annotation mode to prevent coordinate mismatch
- In-memory annotation storage (not written to PDF until Save)

### Step 6 — JNI Save Pipeline
- `nativeInsertPathStroke` — creates path via `FPDFPageObj_CreateNewPath`, `FPDFPath_LineTo`, `FPDFPath_SetStrokeColor`, inserts via `FPDFPage_InsertObject`, regenerates content
- `nativeInsertHighlight` — rectangle path with fill colour
- `nativeSaveCopy` — `FPDF_SaveAsCopy` via custom `FPDF_FILEWRITE`
- `FileWrite` struct + `WriteBlockCallback`

### Step 7 — Scanner & Summarization
- CameraX + ML Kit OCR (`TextRecognition`) with live text overlay
- `PDFScannerViewModel` — image capture, page reorder, PDF assembly
- `nativeCreateEmptyDocument` + `nativeAddPageFromImage` + `nativeSaveNewDocument`
- `TextSummarizer` — ONNX Runtime Mobile wrapper (model-optional, extractive fallback)
- Thumbnail strip with remove/reorder

---

## Key Technical Decisions

| Decision | Rationale |
|---|---|
| **PDFium over PdfRenderer** | PdfRenderer lacks editing/conversion. PDFium provides full read-write access. |
| **RAII wrappers** | Every native allocation (`FPDF_LoadPage`, `FPDFBitmap_CreateEx`) paired with automatic deallocation via `unique_ptr` custom deleters |
| **LRU page cache** | Prevents OOM on large documents — only 5 page handles held at once |
| **SurfaceView + Matrix zoom** | Avoids re-rendering on every zoom increment — Matrix transform is GPU-accelerated |
| **In-memory annotations** | Annotations drawn on Canvas overlay, NOT written to PDF stream until explicit Save |
| **Application-level PDFium init** | Single `nativeInit()` at process start, never destroyed — prevents cross-component lifecycle conflicts |

---

## Dependencies

| Library | Version | Purpose |
|---|---|---|
| AndroidX Core KTX | 1.13.1 | Core Android |
| Lifecycle | 2.8.6 | ViewModel + Compose integration |
| Activity Compose | 1.9.3 | `ComponentActivity` + `setContent` |
| Compose BOM | 2024.10.01 | UI toolkit |
| Navigation Compose | 2.8.3 | Screen routing |
| Room | 2.6.1 | SQLite ORM |
| CameraX | 1.4.1 | Camera preview + capture |
| ML Kit Text Recognition | 16.0.1 | OCR |
| ONNX Runtime Mobile | 1.19.0 | On-device ML inference |
| Kotlinx Coroutines | 1.9.0 | Async |
| PDFium | r26 (prebuilt) | PDF rendering + editing |
