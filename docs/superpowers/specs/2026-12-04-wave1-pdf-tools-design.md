# Wave 1: new PDF tools (Stirling-PDF gap list)

Date: 2026-12-04 · Status: awaiting approval · App: PDF All Rounder (`com.pdfallrounder.app`)

## Intent and why

The owner wants PDF All Rounder to earn on Google Play by standing alongside the established
PDF editors. Stirling-PDF (a popular open-source PDF web app) was used as the reference list of
tools people expect. We compared its tools with ours and are closing the gap in three waves,
each shipped as its own release. This document covers **Wave 1: the tools users search for most
that we lack**.

1.0.6 goes to closed testing first (Google's 12-testers-for-14-days requirement); Wave 1 ships
as an update to that same listing (versionCode 8+), first to closed testing.

## Goals

1. Add six tools, each reachable from the Tools screen, each working fully offline:
   1. **Redact**: permanently remove text and images inside boxes the user draws.
   2. **Flatten**: burn form fields and annotations into the page so they can't be edited.
   3. **Crop pages**: trim margins of all or selected pages.
   4. **Remove blank pages**: detect near-empty pages, let the user confirm, remove them.
   5. **Split by page count / file size**: extend the existing Split tool with two modes.
   6. **Edit bookmarks**: add, rename, reorder, delete the PDF's own outline (table of contents).
2. Add two **shortcuts** to features that already exist, so they show up where people look:
   **Fill form** (opens the reader's form filling) and **Add image** (opens the editor's image
   placement).
3. Every new tool: runs in the background with a progress bar and a Cancel button, survives
   screen rotation, never overwrites the original file, and ends on a result screen with
   Open / Share and the existing post-action interstitial.

## Non-goals (Wave 1)

- Wave 2 layout tools (N-up, booklet, resize, overlay, odd/even order, insert blank page) and
  Wave 3 pro tools (certificate signing, sanitize, repair, compare, OCR-to-searchable, Markdown/web
  to PDF). They get their own designs.
- Search-and-redact by text pattern (e.g. "all email addresses"). Possible in Wave 3.
- PDF/A, LibreOffice-quality conversions, anything needing a server or network.
- Rebuilding existing screens or the app's architecture.

## Anti-goals (would make this a failure even if it "works")

- **A redaction that leaves the text recoverable.** Drawing a black box over text is not
  redaction; the hidden text can be copied out. That would be a lawsuit-grade bug.
- Any tool that can corrupt or overwrite the user's original PDF.
- Code or assets copied from Stirling-PDF's restricted folders, or Stirling's name, logo or
  screenshots appearing in the app or store listing.
- Ads during a task (only after a finished one, as today).

## Constraints

- **Legal.** Stirling-PDF is mixed-license. Only `app/core` and `app/common` (MIT) may be used,
  and only as reference for behaviour; we write our own Kotlin/C++. If any non-trivial algorithm
  is ported, add Stirling's MIT notice to `assets/licenses/third_party_notices.txt`. Never read
  from or copy `app/proprietary`, `app/saas`, `engine`, `frontend/src/editor/{proprietary,desktop,saas,cloud}`
  or `frontend/src/processor`.
- **Play policy.** No new permissions. Files are written where existing tools write them
  (`Documents/`, via the app's own files) and picked with the system picker, so the tools work
  without All-files access.
- **Engines available.** PDFium (our JNI bridge, `pdf_bridge.cpp`; headers include
  `fpdf_edit`, `fpdf_flatten`, `fpdf_transformpage`, `fpdf_doc`, `fpdf_annot`) and
  pdfbox-android 2.0.27. PDFium cannot write outlines; pdfbox-android can.
- **Stability rules already in the code** must hold: PDFRenderer's lock (no page handle used
  outside it), saving only via temp file + rename (`SaveDocAtomically`), JNI calls under the
  native mutex.
- Devices: minSdk 24, mid-range phones; 300-page PDFs must not run out of memory (process page
  by page, never hold all page bitmaps).

## Approaches considered

| | Approach | Trade-off |
|---|---|---|
| A | **Upgrade in waves on the existing app** (chosen by the owner) | Keeps the tested viewer, editor, crash and save fixes, ads and billing; new tools ship in weeks |
| B | Rebuild the app from scratch around Stirling's tool list | Months before release; loses the fixes and setup; ends roughly where A is after Wave 3 |
| C | Port Stirling's Java code directly | Not possible: it is a server app built on desktop PDFBox 3 (AWT) and external programs (LibreOffice, Ghostscript, qpdf, Tesseract) |

**Redaction method** (my call, see "Calls made"):

| | Method | Trade-off |
|---|---|---|
| R1 | **Rasterise only the pages that have redactions**: render the page, paint the boxes black, replace the page with that image | Guaranteed nothing under a box survives (text, vector art, images, hidden layers). Those pages lose selectable text and grow in size; other pages untouched |
| R2 | Remove page objects whose bounds intersect a box | Keeps text selectable, but PDFium text objects are often whole lines, so it removes far more than the box, or (if clipped) leaves glyphs; partial overlaps of images are hard. Not safe enough as the only method |

## Design

### Shared tool framework (new, used by all six tools)

- `ToolJob` (domain): a sealed description of one operation + its input path + options.
- `ToolRunnerViewModel`: runs one `ToolJob` on `Dispatchers.IO`, exposes
  `StateFlow<ToolState>` = `Idle | Running(progress 0..1, message) | Done(outputPath, summary) |
  Failed(userMessage)`, and `cancel()`. Cancellation is checked between pages; partial output is
  deleted. Lives in the ViewModel so rotation does not restart or lose it.
- Each tool is a `PdfTool` implementation (`data/tools/…`) with
  `suspend fun run(input: File, options: T, progress: (Float) -> Unit): File`. Pure logic that
  doesn't need PDFium (page-range maths, size splitting plan, blank-score thresholds, outline tree
  edits) lives in plain Kotlin classes with unit tests.
- Input: system picker (`OpenDocument`, PDF only) or "pick from library"; the file is copied to
  `cacheDir/tool-in/` first so a content URI that disappears mid-job can't break it.
- Output: `Documents/PDF All Rounder/<original name> (<tool>).pdf`, de-duplicated with ` (2)`,
  written via temp file + rename. Added to the library index. Never overwrites the input.
- Result screen (shared composable): file name, page count, size before → after, Open, Share,
  Done. Then `InterstitialAdManager.showPostActionAd(...)` as existing tools do.
- Password-protected input: ask for the password (reuse the reader's dialog). The output keeps
  protection: it is re-encrypted with the same password (AES-256, pdfbox-android
  `StandardProtectionPolicy`, as the existing Lock tool does), so a tool never silently unlocks
  a file. Removing a password stays the job of the Unlock tool (my call).

### 1. Redact

- Screen: page viewer (reuse the reader's page rendering via `PDFRenderer`) with a "draw box"
  mode: drag to create a rectangle, tap to select, handles to resize, delete button. Boxes are
  stored per page in PDF points (convert from screen with the existing render transform).
- Page thumbnails strip shows which pages have boxes.
- Apply: confirmation dialog stating plainly that boxed content is removed for good, and that
  redacted pages become images (text on those pages is no longer selectable).
- Engine (R1): for each page with boxes, render at 200 DPI (cap longest side at 4000 px to bound
  memory), paint boxes solid black, then build the output with PDFium: copy every page from the
  source with `FPDF_ImportPages`, and replace each redacted page with a new page of the same size
  containing only the image (`FPDFPageObj_NewImageObj` + JPEG at quality 90). This needs a new
  JNI call that inserts an image page **at an index** (`FPDFPage_New(doc, index, w, h)`); the
  existing `nativeAddPageFromImage` only appends. Render with the page's rotation applied and
  give the new page the rotated width/height, with rotation 0.
- The replaced page drops that page's annotations and links (they could carry the hidden text).
- Document metadata (title, author, subject, keywords) is cleared and the user is told;
  bookmarks are kept (my call).
- Tier: **Premium** (my call). Free users can draw boxes and preview, and hit the paywall on Apply.

### 2. Flatten

- One action, no options: "Flatten forms and comments". `FPDFPage_Flatten` burns in every
  annotation, form widgets included; offering "forms only" would mean removing and re-adding
  other annotations, which isn't worth it in Wave 1 (my call).
- Engine: new JNI `nativeFlattenPage(doc, pageIndex)` wrapping
  `FPDFPage_Flatten(page, FLAT_PRINT)` (print appearance, so hidden-on-print items stay hidden).
  The page handle must not be held by `PDFRenderer` (use `withExclusiveDocument`). Save with
  `SaveDocAtomically`. If a page reports `FLATTEN_NOTHINGTODO` for every page, tell the user
  the file had nothing to flatten and write no output.
- Free.

### 3. Crop pages

- Screen: shows page 1 (or a chosen page) with a draggable crop rectangle; "Apply to: all pages /
  this page / page range". Optional "Auto-trim white margins": render at low res, find the
  bounding box of non-white pixels (threshold 245), add 2% padding.
- Engine: new JNI `nativeSetCropBox(doc, pageIndex, l, b, r, t)` wrapping `FPDFPage_SetCropBox`
  (and `FPDFPage_SetMediaBox` left untouched). Coordinates account for page rotation.
- Note in UI: crop hides content outside the box; it is not removed (for removal, use Redact).
- Free.

### 4. Remove blank pages

- Detection per page: (a) PDFium text page has 0 non-whitespace characters, and (b) a 72-DPI
  render has fewer than 0.3% pixels darker than the threshold (default 240). Both must hold.
  Sensitivity slider maps to the pixel ratio (0.1%–2%).
- Screen: grid of thumbnails with suspected-blank pages pre-selected (red outline); user can
  toggle; "Remove N pages". Refuses to remove every page.
- Engine: `nativeExportPages` with the kept indices.
- Free.

### 5. Split by page count / file size (extends existing Split)

- New modes in `MergeSplitScreen`'s Split tab: "Every N pages" and "Max file size (MB)".
- Every N pages: ranges `[0,N), [N,2N)…` → existing `splitDocument`.
- Max size: greedy: export growing ranges to a temp file and measure; when adding a page exceeds
  the limit, close the part. A single page larger than the limit becomes its own part and the
  user is told. Uses size estimation per page (export single pages once, sum sizes × 1.05) to
  avoid quadratic re-exports; verify each final part's real size.
- Outputs: `<name> (part 1 of K).pdf` …; result screen lists the parts with Share all.
- Free.

### 6. Edit bookmarks

- Screen: tree list of the existing outline (read with existing `nativeGetOutline`), each row:
  title, target page. Actions: add (current page), rename, change page, move up/down, indent /
  outdent, delete. "Add from headings" is out of scope.
- Engine: pdfbox-android: load input, replace `PDDocumentOutline` with the edited tree
  (`PDOutlineItem` with `PDPageFitDestination` to the page), set page mode to show outlines,
  save to temp then rename. Pure tree edits are a plain Kotlin model with unit tests.
- Free.

### Shortcuts

- **Fill form**: pick a PDF → open the reader with the form-filling panel open. If the PDF has
  no form fields, say so.
- **Add image**: pick a PDF → open the editor in image-placement mode.

### Tools screen

- Add the eight entries under the existing categories: Redact (Security), Flatten (Edit),
  Crop (Organize), Remove blank pages (Organize), Edit bookmarks (Edit), Fill form (Edit),
  Add image (Edit); Split modes live inside Split. A "New" badge on Wave 1 tools for 30 days.
- Builds on the owner's Tools-screen redesign (category tabs via `ToolCategory`: All, Organize,
  Convert, Edit & Sign, Optimize & Security, AI & Utilities; each `ToolItem` has title,
  description, category, icon, color) and the owner's new "PDF Pipeline" tool
  (`PdfPipelineScreen.kt`). Confirmed by the owner on 2026-12-04 to stay. That work must be
  committed (by the owner, or by me on their say-so) before Wave 1 code starts, so Wave 1's
  changes stay reviewable on their own.
- Category mapping: Redact → Optimize & Security; Flatten, Edit bookmarks, Fill form,
  Add image → Edit & Sign; Crop, Remove blank pages → Organize.
- Adding Wave 1 tools as steps inside the PDF Pipeline is out of scope for Wave 1.

### Strings and languages

All new user-facing text in `strings.xml` (no hard-coded strings), so translation later works.

## Testing

- Unit tests (JVM): page-range maths, max-size split planner, blank-page scoring from a pixel
  histogram, outline tree edits, output file naming/de-duplication, ToolRunner state transitions
  and cancel.
- Instrumented tests (device/emulator, PDFium loaded) with small fixture PDFs created in the test:
  - Redact: after redaction, `nativeGetPageText` on the redacted page returns no text from inside
    the box, and the page has exactly one image object; untouched pages keep their text.
  - Flatten: output has no widget annotations; field values visible in the render.
  - Crop: crop box equals the requested box.
  - Blank pages: a fixture with 2 blank pages among 5 → 3 pages remain, in order.
  - Bookmarks: round-trip (write, re-read with `nativeGetOutline`) matches the edited tree.
  - Split by size: every part ≤ limit (except single oversized pages), page total unchanged.
- Manual: 300-page PDF through every tool on a mid-range phone (no OOM, cancel works), rotation
  during a job, password-protected input.

## Release

- Wave 1 = versionCode 8, versionName 1.1.0, to closed testing; release notes list the new tools.
- Store listing: add the tools to the description in plain words; no competitor names.

## Calls made (owner: please check)

1. **Redaction rasterises redacted pages (R1).** Safest; costs selectable text on those pages.
2. **Redact is Premium; the other Wave 1 tools are free** (with the existing ad pacing).
3. Background work uses a ViewModel runner with progress + cancel, not WorkManager: jobs are
   seconds to a minute and must not run after the user leaves; WorkManager can come later for
   batch jobs.
4. Output goes to `Documents/PDF All Rounder/`, named `<original> (<tool>).pdf`; originals are
   never overwritten.
5. Redaction clears document metadata (title, author, subject, keywords) but keeps bookmarks.
6. Fill form and Add image are shortcuts to existing features, not new tools.
7. Flatten has a single action (forms and comments together).
8. Password-protected inputs produce outputs with the same password.

## Left to the builder

Exact layouts and icons (follow existing Material 3 tool screens), JPEG vs PNG per page based on
size, thumbnail sizes, the precise sensitivity curve for blank detection, wording of messages.
