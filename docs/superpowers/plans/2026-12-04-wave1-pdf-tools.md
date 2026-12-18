# Wave 1 PDF Tools Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add Redact, Flatten, Crop pages, Remove blank pages, Split by count/size and Edit bookmarks, plus Fill form and Add image shortcuts, to PDF All Rounder as release 1.1.0.

**Architecture:** A small shared tool framework (stage input → run a `PdfTool` on `Dispatchers.IO` with progress and cancel inside a ViewModel → write output via temp file + rename → result screen) used by every new tool. Pure logic (naming, split planning, blank scoring, margin detection, outline tree, box geometry) lives in plain Kotlin with JVM unit tests; PDF work uses the existing PDFium JNI bridge plus three new JNI calls, and pdfbox-android for outlines and re-encryption.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), plain `ViewModel` + `viewModel()` (no Hilt), PDFium via `pdf_bridge.cpp`, pdfbox-android 2.0.27, JUnit4 + mockk + Robolectric (unit), AndroidJUnitRunner (instrumented).

**Spec:** `docs/superpowers/specs/2026-12-04-wave1-pdf-tools-design.md`

## Global Constraints

- Package `com.pdfallrounder.app`; release = versionCode 8, versionName "1.1.0".
- No new Android permissions. Input via system picker (`OpenDocument`, `application/pdf`) or library.
- Output folder `Documents/PDF All Rounder/`, file name `<original name without .pdf> (<tool suffix>).pdf`, de-duplicated as ` (2)`, ` (3)`…; written to `<target>.tmp` then renamed. The input file is never written.
- Password-protected input: output re-encrypted with the same password, AES-256 (`StandardProtectionPolicy`, `encryptionKeyLength = 256`).
- All user-facing text in `res/values/strings.xml`; no hard-coded UI strings.
- Never hold a PDFium page handle outside `PDFRenderer`'s lock; edits that change the page tree go through `PDFRenderer.withExclusiveDocument`; native saves only via `SaveDocAtomically`.
- Process page by page; never keep more than one full-size page bitmap alive. Render cap: longest side 4000 px.
- Redaction: rasterise pages that have boxes at 200 DPI, boxes painted solid black (`0xFF000000`), page stored as JPEG quality 90; metadata cleared; outline kept. Redact is Premium; all other Wave 1 tools free.
- Stirling-PDF: reference only `app/core`, `app/common` (MIT). If an algorithm is ported, add the MIT notice to `app/src/main/assets/licenses/third_party_notices.txt`. Never use `app/proprietary`, `app/saas`, `engine`, `frontend/src/editor/{proprietary,desktop,saas,cloud}`, `frontend/src/processor`. No "Stirling" text or assets anywhere in the app.
- Ads only after a finished job: `InterstitialAdManager.showPostActionAd(activity, isPremium, actionName) { … }`.
- Build commands use `--offline` (this PC's JDK fails TLS to Maven): `export JAVA_HOME="/c/Program Files/Microsoft/jdk-21.0.12.8-hotspot"` then `./gradlew <task> --offline --console=plain`.

## Review Focus

1. **Corrupt or non-PDF input** (renamed .jpg, truncated file): user sees "This file can't be opened as a PDF", no output file, no crash. Test in Task 1 (`ToolRunnerViewModelTest.failingToolReportsErrorAndLeavesNoOutput`).
2. **Write fails mid-save** (disk full, folder removed): the `.tmp` file is deleted, no half file at the target, input untouched. Test in Task 1 (`ToolOutputWriterTest.failedWriteRemovesTempAndKeepsTargetAbsent`).
3. **Rotated pages (90°/270°)** in Redact and Crop: boxes apply where the user drew them on screen. Test in Task 7 (`BoxGeometryTest.rotated90BoxMapsToPdfSpace`) and Task 9 instrumented test.
4. **Very large pages** (A0 poster, 1 m wide) in Redact / auto-trim: render size capped at 4000 px longest side, no OOM. Test in Task 7 (`BoxGeometryTest.renderSizeIsCappedAt4000`).
5. **Leaving the tool mid-job** (back press, app killed): job cancelled within one page, partial output and staged input deleted. Test in Task 1 (`ToolRunnerViewModelTest.cancelStopsBetweenPagesAndDeletesPartialOutput`).

---

### Task 0: Precondition — owner's Pipeline / Tools-screen work committed

**Files:** none (git only)

- [ ] **Step 1:** Run `git status --short`. If `ToolsScreen.kt`, `MainActivity.kt`, `strings.xml` or `PdfPipelineScreen.kt` show as modified/untracked, stop and ask the owner to commit them (or for explicit permission to commit them as `feat(tools): category tabs and PDF Pipeline tool` with the owner as author). Do not start Task 1 on a dirty tree.
- [ ] **Step 2:** Create branch `feature/wave1-tools` from the current `release/1.0.6` tip.

---

### Task 1: Tool framework core

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/PdfTool.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/ToolOutputWriter.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/ToolInputStager.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/PasswordCarrier.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/viewmodel/ToolRunnerViewModel.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/ToolOutputWriterTest.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/presentation/viewmodel/ToolRunnerViewModelTest.kt`

**Interfaces:**
- Produces:
  - `class ToolCancelledException : CancellationException`
  - `class ToolUserException(val userMessageRes: Int) : Exception()` — expected failures shown to the user.
  - `fun interface PdfTool<O> { suspend fun run(input: StagedInput, options: O, ctx: ToolContext): ToolResult }`
  - `data class StagedInput(val file: File, val displayName: String, val password: String?)`
  - `class ToolContext(val tempDir: File, val reportProgress: (Float) -> Unit, val ensureActive: () -> Unit)` — `ensureActive()` throws `ToolCancelledException` when cancelled; tools call it between pages.
  - `data class ToolResult(val outputs: List<File>, val pageCount: Int, val summary: String? = null)`
  - `object ToolOutputWriter { fun targetFor(dir: File, displayName: String, suffix: String, part: Int? = null, partsTotal: Int? = null): File; fun <T> writeAtomically(target: File, write: (tmp: File) -> T): T }` — `part` names `"<name> (part 2 of 5).pdf"`.
  - `class ToolInputStager(context: Context) { suspend fun stage(uri: Uri, displayName: String): File; fun clear() }` — copies into `cacheDir/tool-in/`.
  - `object PdfOpen { fun open(input: StagedInput): Long }` — every tool opens its input through this; returns a PDFium handle, throws `ToolUserException(R.string.tool_error_not_pdf)` for unreadable files and `ToolUserException(R.string.tool_error_wrong_password)` ("That password isn't right.") for a bad password.
  - `object PasswordCarrier { fun reapply(output: File, password: String?) }` — no-op for null; otherwise pdfbox load + `StandardProtectionPolicy(password, password, AccessPermission())`, 256-bit, `writeAtomically`.
  - `sealed interface ToolState { data object Idle; data class Running(val progress: Float, val message: String?); data class Done(val result: ToolResult); data class Failed(val messageRes: Int) }`
  - `open class ToolRunnerViewModel(app: Application) : AndroidViewModel(app) { val state: StateFlow<ToolState>; fun <O> start(tool: PdfTool<O>, input: StagedInput, options: O); fun cancel() }` — output dir defaults to `Documents/PDF All Rounder/`; constructor-injectable `outputDir: File` and `dispatcher: CoroutineDispatcher` for tests (secondary constructor).

- [ ] **Step 1: Write failing tests**

`ToolOutputWriterTest` (JVM, `TemporaryFolder`):
- `targetUsesSuffixAndPdfExtension`: `targetFor(dir, "Contract.pdf", "redacted")` → `File(dir, "Contract (redacted).pdf")`.
- `targetDeduplicates`: with `Contract (redacted).pdf` existing → `Contract (redacted) (2).pdf`; with that too → `(3)`.
- `targetForPart`: `targetFor(dir, "Big.pdf", "split", part = 2, partsTotal = 5)` → `Big (part 2 of 5).pdf`.
- `writeAtomicallyRenamesTempOnSuccess`: write "abc" to tmp → target contains "abc", no `.tmp` left.
- `failedWriteRemovesTempAndKeepsTargetAbsent` (Review Focus 2): lambda writes then throws `IOException` → exception propagates, target does not exist, no `*.tmp` in dir.

`ToolRunnerViewModelTest` (Robolectric, `StandardTestDispatcher`):
- `successGoesRunningThenDone`: fake tool reports 0.5 then returns one output → states `Running(0.5f, …)` then `Done` with that file.
- `failingToolReportsErrorAndLeavesNoOutput` (Review Focus 1): fake tool throws `ToolUserException(R.string.tool_error_not_pdf)` → `Failed(R.string.tool_error_not_pdf)`, output dir empty.
- `unexpectedExceptionMapsToGenericError`: tool throws `IllegalStateException` → `Failed(R.string.tool_error_generic)`.
- `cancelStopsBetweenPagesAndDeletesPartialOutput` (Review Focus 5): fake 10-page tool writes a partial file in `ctx.tempDir` and calls `ensureActive()` each page; `cancel()` after page 3 → state `Idle`, fewer than 5 pages processed, temp dir empty.
- `onClearedCancelsRunningJob`: start, then call `onCleared()` via `ViewModelStore.clear()` → tool observed cancellation.

- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --offline --console=plain --tests "*ToolOutputWriterTest" --tests "*ToolRunnerViewModelTest"` → FAIL (unresolved references).
- [ ] **Step 3:** Implement the interfaces above. Strings to add: `tool_error_not_pdf` = "This file can't be opened as a PDF.", `tool_error_generic` = "Something went wrong. Your original file was not changed.", `tool_error_storage` = "Couldn't save the result. Check that your phone has free space.", `tool_progress_page` = "Page %1$d of %2$d". `ToolRunnerViewModel` maps `IOException` from writing to `tool_error_storage`, deletes `ctx.tempDir` in `finally`, and calls `ToolInputStager.clear()` on `onCleared`.
- [ ] **Step 4:** Re-run the command → PASS.
- [ ] **Step 5:** Commit `feat(tools): shared tool runner, output writer and input staging`.

---

### Task 2: Shared tool UI (pick → options → progress → result)

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/common/ToolScaffold.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/common/ToolResultView.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/presentation/ui/tools/common/ToolScaffoldTest.kt`

**Interfaces:**
- Consumes: `ToolState`, `ToolResult`, `StagedInput` (Task 1).
- Produces:
  - `@Composable fun ToolScaffold(title: String, state: ToolState, onBack: () -> Unit, onPickedFile: (Uri, String) -> Unit, onCancel: () -> Unit, onOpenResult: (File) -> Unit, onDone: () -> Unit, picked: StagedInput?, needsPassword: Boolean, onPasswordEntered: (String) -> Unit, content: @Composable (StagedInput) -> Unit)` — shows a "Choose PDF" button until `picked != null`; password dialog when `needsPassword`; `content` (tool options + Start button) when idle; progress bar + Cancel when running; `ToolResultView` when done; error card with "Try again" when failed. Back while running = cancel then back.
  - `@Composable fun ToolResultView(result: ToolResult, inputSizeBytes: Long, onOpen: (File) -> Unit, onShareAll: (List<File>) -> Unit, onDone: () -> Unit)` — share via `FileProvider` authority `${applicationId}.fileprovider`, multiple files with `ACTION_SEND_MULTIPLE`.
  - `object PdfPasswordProbe { fun needsPassword(file: File): Boolean }` — `NativePdfBridge.nativeOpenDocument` returns 0 and `nativeGetLastError() == ERR_PASSWORD` (4).

- [ ] **Step 1: Write failing Compose tests** (Robolectric, same setup as `PaywallScreenTest`):
  - `runningShowsProgressAndCancel`: state `Running(0.4f, "Page 2 of 5")` → text "Page 2 of 5" displayed; clicking "Cancel" invokes `onCancel`.
  - `doneShowsOpenAndShare`: `Done(ToolResult(listOf(File("x (redacted).pdf")), 3))` → "x (redacted).pdf", "Open", "Share" displayed.
  - `failedShowsMessage`: `Failed(R.string.tool_error_generic)` → that text displayed.
  - `idleWithoutFileShowsChoosePdf`: picked null → "Choose PDF" displayed.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --offline --console=plain --tests "*ToolScaffoldTest"` → FAIL.
- [ ] **Step 3:** Implement. Strings: `tool_choose_pdf` "Choose PDF", `tool_start` "Start", `tool_cancel` "Cancel", `tool_open` "Open", `tool_share` "Share", `tool_done` "Done", `tool_try_again` "Try again", `tool_enter_password` "This PDF is password-protected. Enter its password.", `tool_size_change` "%1$s → %2$s". Reuse Material 3 components used by `AddPageNumbersScreen`.
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): shared tool scaffold and result view`.

---

### Task 3: New JNI calls (flatten, crop box, JPEG page at index)

**Files:**
- Modify: `app/src/main/cpp/pdf_bridge.cpp` (append three functions after `nativeExportPages`)
- Modify: `app/src/main/java/com/pdfallrounder/app/core/nativebridge/NativePdfBridge.kt`
- Test: `app/src/androidTest/java/com/pdfallrounder/app/core/nativebridge/NewNativeCallsTest.kt`

**Interfaces:**
- Produces (Kotlin, all take the global native mutex in C++):
  - `external fun nativeFlattenPage(docHandle: Long, pageIndex: Int): Int` — loads page, `FPDFPage_Flatten(page, FLAT_PRINT)`, closes page; returns `FLATTEN_FAIL`(0) / `FLATTEN_SUCCESS`(1) / `FLATTEN_NOTHINGTODO`(2). PDFium requires reloading the page after flatten; the function must not reuse the handle.
  - `external fun nativeSetCropBox(docHandle: Long, pageIndex: Int, left: Float, bottom: Float, right: Float, top: Float): Boolean` — `FPDFPage_SetCropBox`, unrotated PDF user space.
  - `external fun nativeInsertJpegPage(docHandle: Long, index: Int, widthPt: Float, heightPt: Float, jpeg: ByteArray): Boolean` — `FPDFPage_New(doc, index, w, h)`, image object via `FPDFImageObj_LoadJpegFileInline` with an `FPDF_FILEACCESS` over the byte array, matrix scaled to `w × h`, `FPDFPage_InsertObject`, `FPDFPage_GenerateContent`, close page.
  - `external fun nativeGetPageRotation(docHandle: Long, pageIndex: Int): Int` — `FPDFPage_GetRotation` × 90 → degrees.
  - `external fun nativeNewDocumentFromPages(srcDoc: Long, pageIndices: IntArray): Long` — `FPDF_CreateNewDocument` + `FPDF_ImportPagesByIndex`; returns handle or 0. Caller closes with `nativeCloseDocument`.

- [ ] **Step 1: Write failing instrumented tests** (fixture PDFs built in the test with `nativeCreateEmptyDocument` + `nativeAddPageFromImage` + `nativeInsertText`/`nativeInsertHighlight`, saved to `context.cacheDir`):
  - `flattenRemovesAnnotations`: page with a highlight → `nativeFlattenPage` returns 1; after save + reopen, a second call returns 2.
  - `setCropBoxIsPersisted`: set (50, 60, 300, 400) → save, reopen → `nativeGetPageDimensions` reflects 250×340.
  - `insertJpegPageAtIndex`: 3-page doc, insert at index 1 a 612×792 JPEG page → page count 4, page 1 size 612×792, its text (`nativeGetPageText`) is empty.
  - `newDocumentFromPagesCopiesOnlyChosen`: 5-page doc, indices [0, 2, 4] → 3 pages.
- [ ] **Step 2:** Run `./gradlew :app:connectedDebugAndroidTest --offline --console=plain -Pandroid.testInstrumentationRunnerArguments.class=com.pdfallrounder.app.core.nativebridge.NewNativeCallsTest` with a device/emulator attached → FAIL. If no device is available, record "instrumented tests not run: no device" in the task report and continue; the owner runs them before release (Task 11).
- [ ] **Step 3:** Implement in C++ and declare in `NativePdfBridge.kt`. Include `fpdf_flatten.h` and `fpdf_transformpage.h`.
- [ ] **Step 4:** Re-run → PASS. Also run `./gradlew :app:assembleDebug --offline --console=plain` → BUILD SUCCESSFUL.
- [ ] **Step 5:** Commit `feat(native): flatten, crop box, JPEG page insert, page subset`.

---

### Task 4: Flatten tool

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/FlattenTool.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/FlattenScreen.kt`
- Test: `app/src/androidTest/java/com/pdfallrounder/app/data/tools/FlattenToolTest.kt`

**Interfaces:**
- Consumes: Task 1 framework, Task 2 `ToolScaffold`, Task 3 `nativeFlattenPage`.
- Produces: `object FlattenTool : PdfTool<Unit>` (suffix `"flattened"`); `@Composable fun FlattenScreen(onBack: () -> Unit, onFinished: (File) -> Unit)`.

- [ ] **Step 1: Failing instrumented tests:** `flattenWritesNewFileAndKeepsInput` (input bytes unchanged, output exists, reopened output's pages all return 2 from `nativeFlattenPage`); `nothingToFlattenThrowsUserException` → `ToolUserException(R.string.flatten_nothing)`.
- [ ] **Step 2:** Run (device) → FAIL.
- [ ] **Step 3:** Implement: open with password if given, loop pages calling `ctx.ensureActive()` and `reportProgress`, count successes; if none → `ToolUserException(R.string.flatten_nothing)`; save with `nativeSaveCopy` into `writeAtomically`; `PasswordCarrier.reapply`. Screen: one explanation line + Start. Strings: `tool_flatten` "Flatten", `tool_flatten_desc` "Lock form answers and comments into the page", `flatten_nothing` "This PDF has no form fields or comments to flatten.".
- [ ] **Step 4:** Re-run → PASS; `./gradlew :app:testDebugUnitTest --offline` → PASS.
- [ ] **Step 5:** Commit `feat(tools): flatten forms and comments`.

---

### Task 5: Remove blank pages

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/BlankPageScorer.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/RemoveBlankPagesTool.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/RemoveBlankPagesScreen.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/BlankPageScorerTest.kt`

**Interfaces:**
- Produces:
  - `object BlankPageScorer { fun darkPixelRatio(argb: IntArray, threshold: Int = 240): Float; fun isBlank(textCharCount: Int, darkRatio: Float, sensitivity: Float): Boolean; fun ratioForSensitivity(sensitivity: Float): Float }` — sensitivity 0..1 maps linearly to allowed ratio 0.001..0.02; a pixel is dark when any of R, G, B < threshold.
  - `class RemoveBlankPagesTool : PdfTool<RemoveBlankOptions>`; `data class RemoveBlankOptions(val keepIndices: IntArray)` (suffix `"no blank pages"`).
  - `suspend fun detectBlankPages(file: File, password: String?, sensitivity: Float, ctx: ToolContext): List<Int>` in the same file — 72-DPI render via `PDFRenderer.renderPageAtDpi`, text count via `nativeLoadTextPage`/`nativeGetPageText` (non-whitespace chars).
- [ ] **Step 1: Failing unit tests:** `allWhiteIsZero`; `ratioCountsDarkPixels` (100 px, 3 at 0xFF000000 → 0.03); `textMakesPageNotBlank` (`isBlank(5, 0f, 0.5f)` false); `scanNoiseUnderLimitIsBlank` (`isBlank(0, 0.002f, 0.5f)` true); `contentOverLimitIsNotBlank` (`isBlank(0, 0.05f, 1f)` false); `sensitivityEndpoints` (0 → 0.001, 1 → 0.02).
- [ ] **Step 2:** Run `--tests "*BlankPageScorerTest"` → FAIL.
- [ ] **Step 3:** Implement. Screen: sensitivity slider (default 0.5), "Find blank pages" → thumbnail grid (reuse thumbnail rendering pattern from `PageManagerScreen`) with detected pages pre-selected and red outlined; tapping toggles; "Remove N pages" disabled when N == 0 or N == page count (message `blank_cannot_remove_all`). Tool exports kept indices with `nativeExportPages` inside `writeAtomically`, then `PasswordCarrier.reapply`. Strings: `tool_remove_blank` "Remove blank pages", `tool_remove_blank_desc` "Find and delete empty pages", `blank_find` "Find blank pages", `blank_remove_n` "Remove %1$d pages", `blank_none_found` "No blank pages found.", `blank_cannot_remove_all` "A PDF must keep at least one page.", `blank_sensitivity` "Sensitivity".
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): remove blank pages`.

---

### Task 6: Split by page count and by file size

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/SplitPlanner.kt`
- Modify: `app/src/main/java/com/pdfallrounder/app/presentation/viewmodel/MergeSplitViewModel.kt`
- Modify: `app/src/main/java/com/pdfallrounder/app/presentation/ui/merge/MergeSplitScreen.kt` (Split tab)
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/SplitPlannerTest.kt`

**Interfaces:**
- Produces:
  - `object SplitPlanner { fun byPageCount(pageCount: Int, pagesPerPart: Int): List<IntRange>; fun bySize(pageSizes: LongArray, maxBytes: Long, overhead: Double = 1.05): SizePlan }`
  - `data class SizePlan(val parts: List<IntRange>, val oversizedPages: List<Int>)` — a page whose own size × overhead exceeds the limit gets its own part and is listed in `oversizedPages`.
  - `enum class SplitMode { RANGES, EVERY_N_PAGES, MAX_SIZE }` in `MergeSplitViewModel.kt`; state gains `splitMode`, `pagesPerPart: Int = 1`, `maxSizeMb: Int = 10`.
- [ ] **Step 1: Failing unit tests:** `byPageCountEven` (10, 5 → [0..4, 5..9]); `byPageCountRemainder` (7, 3 → [0..2, 3..5, 6..6]); `byPageCountRejectsZero` (`IllegalArgumentException`); `bySizeGroupsUnderLimit` (sizes [4,4,4,4] MB, limit 10 → [0..1, 2..3]); `bySizeOversizedPageAlone` ([2, 15, 2] MB, limit 10 → [0..0, 1..1, 2..2], oversized [1]); `bySizeCoversEveryPageOnce` (random sizes: union of parts = all indices, no overlap).
- [ ] **Step 2:** Run `--tests "*SplitPlannerTest"` → FAIL.
- [ ] **Step 3:** Implement. MAX_SIZE flow in the ViewModel: export each page alone once to `cacheDir` to measure sizes, plan, export parts via existing `splitDocument`, then check each part's real size; if a multi-page part exceeds the limit, split it in half and re-check (at most 3 rounds). Name parts with `ToolOutputWriter.targetFor(..., "split", part, partsTotal)`. Show oversized pages with `split_oversized_pages`. Strings: `split_mode_ranges` "Page ranges", `split_mode_every_n` "Every N pages", `split_mode_size` "Max file size", `split_pages_per_part` "Pages per file", `split_max_mb` "Max size (MB)", `split_oversized_pages` "Pages %1$s are bigger than the limit on their own and were saved as separate files.".
- [ ] **Step 4:** Re-run → PASS; existing `MergeSplitViewModelTest` still passes.
- [ ] **Step 5:** Commit `feat(split): split every N pages or by max file size`.

---

### Task 7: Page geometry (boxes, rotation, render cap, margin detection)

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/BoxGeometry.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/BoxGeometryTest.kt`

**Interfaces:**
- Produces:
  - `data class PdfBox(val left: Float, val bottom: Float, val right: Float, val top: Float)` — unrotated PDF user space, points.
  - `data class ViewBox(val left: Float, val top: Float, val right: Float, val bottom: Float)` — fractions 0..1 of the page as displayed (rotation applied).
  - `object BoxGeometry { fun viewToPdf(box: ViewBox, pageWidthPt: Float, pageHeightPt: Float, rotationDeg: Int): PdfBox; fun pdfToBitmapRect(box: PdfBox, pageWidthPt: Float, pageHeightPt: Float, rotationDeg: Int, bitmapW: Int, bitmapH: Int): android.graphics.Rect; fun renderSize(pageWidthPt: Float, pageHeightPt: Float, rotationDeg: Int, dpi: Int = 200, maxSide: Int = 4000): Pair<Int, Int>; fun contentBounds(argb: IntArray, width: Int, height: Int, threshold: Int = 245, paddingFraction: Float = 0.02f): ViewBox? }` — `pageWidthPt/HeightPt` are the unrotated media size; `contentBounds` returns null for an all-white page.
- [ ] **Step 1: Failing unit tests** (Robolectric for `Rect`):
  - `noRotationFlipsY`: page 600×800, view box (0.1, 0.1, 0.5, 0.25) → PdfBox(60, 600, 300, 720).
  - `rotated90BoxMapsToPdfSpace` (Review Focus 3): same page rotated 90 (displayed 800 wide × 600 high), view box covering the displayed top-left quarter (0, 0, 0.5, 0.5) → PdfBox(0, 400, 300, 800).
  - `rotated180And270RoundTrip`: for 0/90/180/270, `pdfToBitmapRect(viewToPdf(b))` on a bitmap of the displayed size equals the view box scaled to pixels (±1 px).
  - `renderSizeAt200Dpi`: 612×792, rot 0 → (1700, 2200).
  - `renderSizeIsCappedAt4000` (Review Focus 4): 2384×3370 pt (A0) → longest side 4000, aspect kept (±1).
  - `renderSizeSwapsForRotation`: 612×792 rot 90 → (2200, 1700).
  - `contentBoundsFindsInk`: 100×100 white with black block at x 20..39, y 30..59 → ViewBox ≈ (0.18, 0.28, 0.42, 0.62) with 2% padding, clamped to 0..1.
  - `contentBoundsNullWhenWhite`.
- [ ] **Step 2:** Run `--tests "*BoxGeometryTest"` → FAIL.
- [ ] **Step 3:** Implement (pure arithmetic; rotation is clockwise as PDF `/Rotate`).
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): page box geometry with rotation and render cap`.

---

### Task 8: Crop pages

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/CropTool.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/CropPagesScreen.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/common/BoxEditor.kt`
- Test: `app/src/androidTest/java/com/pdfallrounder/app/data/tools/CropToolTest.kt`

**Interfaces:**
- Consumes: Task 3 `nativeSetCropBox`, `nativeGetPageRotation`; Task 7 `BoxGeometry`, `ViewBox`.
- Produces:
  - `data class CropOptions(val box: ViewBox, val pages: PageSelection)`; `sealed interface PageSelection { data object All; data class Only(val indices: Set<Int>) }` (in `CropTool.kt`, reused by Task 9).
  - `object CropTool : PdfTool<CropOptions>` (suffix `"cropped"`). For each selected page the view box is converted with that page's own size and rotation.
  - `@Composable fun BoxEditor(pageBitmap: ImageBitmap, boxes: List<ViewBox>, selected: Int?, onBoxesChange: (List<ViewBox>) -> Unit, onSelect: (Int?) -> Unit, maxBoxes: Int)` — drag on empty area creates a box (min 2% of page), drag handles resize, drag inside moves, boxes clamped to 0..1. Crop uses `maxBoxes = 1`; Redact uses `Int.MAX_VALUE`.
- [ ] **Step 1: Failing instrumented tests:** `cropAllPagesSetsBox` (2 pages 600×800, box (0.1,0.1,0.9,0.9) → each page's crop 480×640 after reopen); `cropOnlySelectedPage` (only page 1 changes); `cropRespectsRotation` (page rotated 90: cropped displayed area matches the box on screen, checked via dimensions).
- [ ] **Step 2:** Run (device) → FAIL.
- [ ] **Step 3:** Implement tool (edits inside `withExclusiveDocument` on a `PDFRenderer` opened on the staged file, save via `nativeSaveCopy` to tmp from `writeAtomically`, then `PasswordCarrier.reapply`). Screen: page preview + `BoxEditor`, "Auto-trim white margins" button (render at 72 DPI, `BoxGeometry.contentBounds`; if null show `crop_nothing_to_trim`), "Apply to: All pages / This page", note `crop_note`. Strings: `tool_crop` "Crop pages", `tool_crop_desc` "Trim page margins", `crop_auto_trim` "Auto-trim white margins", `crop_apply_all` "All pages", `crop_apply_this` "This page", `crop_nothing_to_trim` "This page has no content to trim around.", `crop_note` "Cropping hides what's outside the box. To delete content for good, use Redact.".
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): crop pages with auto-trim`.

---

### Task 9: Edit bookmarks

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/OutlineTree.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/OutlineWriter.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/EditBookmarksScreen.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/OutlineTreeTest.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/OutlineWriterTest.kt` (Robolectric; pdfbox-android runs on JVM after `PDFBoxResourceLoader.init`)

**Interfaces:**
- Produces:
  - `data class OutlineEntry(val id: Long, val title: String, val pageIndex: Int, val depth: Int)` — flat list in display order (same shape as `nativeGetOutline`'s `[title, page, depth]` triples).
  - `object OutlineTree { fun fromNative(raw: Array<String>): List<OutlineEntry>; fun add(list: List<OutlineEntry>, after: Int?, title: String, pageIndex: Int): List<OutlineEntry>; fun rename(list, id, title); fun setPage(list, id, pageIndex); fun moveUp(list, id); fun moveDown(list, id); fun indent(list, id); fun outdent(list, id); fun delete(list, id): List<OutlineEntry> }` — moves carry the entry's children; indent allowed only when a previous sibling exists (new depth = previous sibling's depth + 1); outdent moves only the entry and its children, never below depth 0; delete removes children too. All functions return a new list; invalid ops return the list unchanged.
  - `object OutlineWriter { fun write(input: File, output: File, password: String?, entries: List<OutlineEntry>) }` — pdfbox: replace `PDDocumentOutline`, `PDOutlineItem` per entry nested by depth, destination `PDPageFitDestination` to `pages[pageIndex]`, `doc.documentCatalog.pageMode = PageMode.USE_OUTLINES`; titles trimmed, empty → "Untitled"; page indices clamped to the document.
  - `fun readOutline(file: File, password: String?): List<OutlineEntry>` in `OutlineWriter.kt` (pdfbox read, for round-trip tests and for Task 10).
- [ ] **Step 1: Failing unit tests:**
  - `OutlineTreeTest`: `fromNativeParsesTriples`; `addAfterInsertsAtSameDepth`; `indentRequiresPreviousSibling` (first entry unchanged); `moveUpCarriesChildren` (A, A1, B → move B up → B, A, A1); `outdentStopsAtZero`; `deleteRemovesChildren`.
  - `OutlineWriterTest`: `roundTripKeepsTitlesPagesAndDepth` (3-page doc made with pdfbox, entries [Intro p0 d0, Part p1 d0, Detail p2 d1] → `readOutline(output)` equals input ignoring ids); `emptyTitleBecomesUntitled`; `pageIndexClampedToLastPage`; `writeKeepsInputUntouched` (input bytes identical).
- [ ] **Step 2:** Run `--tests "*OutlineTreeTest" --tests "*OutlineWriterTest"` → FAIL.
- [ ] **Step 3:** Implement. Screen: list rows (indent by depth, title, "p. N"), row menu: Rename, Change page, Move up, Move down, Indent, Outdent, Delete; FAB "Add bookmark" (dialog: title + page number); Save runs `OutlineWriter.write` through the tool runner (suffix `"bookmarks"`), then `PasswordCarrier.reapply`. Strings: `tool_edit_bookmarks` "Edit bookmarks", `tool_edit_bookmarks_desc` "Add or change the table of contents", `bookmarks_empty` "This PDF has no bookmarks yet. Tap + to add one.", `bookmark_add`, `bookmark_rename`, `bookmark_change_page`, `bookmark_move_up`, `bookmark_move_down`, `bookmark_indent`, `bookmark_outdent`, `bookmark_delete`, `bookmark_title`, `bookmark_page` (plain English labels matching their names), `bookmark_untitled` "Untitled".
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): edit PDF bookmarks`.

---

### Task 10: Redact (Premium)

**Files:**
- Create: `app/src/main/java/com/pdfallrounder/app/data/tools/RedactTool.kt`
- Create: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/RedactScreen.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/data/tools/RedactPlanTest.kt`
- Test: `app/src/androidTest/java/com/pdfallrounder/app/data/tools/RedactToolTest.kt`

**Interfaces:**
- Consumes: Task 3 `nativeNewDocumentFromPages`, `nativeInsertJpegPage`, `nativeGetPageRotation`; Task 7 `BoxGeometry`, `ViewBox`; Task 8 `BoxEditor`; Task 9 `readOutline`, `OutlineWriter.write`; existing `PDFRenderer.renderPageAtDpi`, `nativeDeletePage`.
- Produces:
  - `data class RedactOptions(val boxesByPage: Map<Int, List<ViewBox>>)`
  - `object RedactPlan { fun pagesToRasterise(options: RedactOptions): List<Int> }` — sorted indices with at least one box.
  - `object RedactTool : PdfTool<RedactOptions>` (suffix `"redacted"`).
- Algorithm (the order matters for safety):
  1. `src = open(staged)`; `out = nativeNewDocumentFromPages(src, 0 until pageCount)` (new document ⇒ no Info dictionary ⇒ metadata cleared).
  2. For each index `i` in `pagesToRasterise` (ascending): `ctx.ensureActive()`; size via `BoxGeometry.renderSize(w, h, rot)`; render page `i` of `src` into an `ARGB_8888` bitmap of that size (white background, `FPDF_ANNOT | FPDF_PRINTING` flags so annotations are included in what gets burnt); paint each box black using `pdfToBitmapRect(viewToPdf(box…))`; JPEG-encode quality 90 into a `ByteArrayOutputStream`; recycle bitmap; `nativeDeletePage(out, i)`; `nativeInsertJpegPage(out, i, displayedWidthPt, displayedHeightPt, jpeg)`.
  3. Save `out` with `nativeSaveCopy` to a temp file; close both docs.
  4. Outline: `entries = readOutline(staged, password)`; if non-empty, `OutlineWriter.write(temp, target, null, entries)`, else move temp to target — both inside `writeAtomically`.
  5. `PasswordCarrier.reapply(target, password)`.
- [ ] **Step 1: Failing tests:**
  - `RedactPlanTest`: `onlyPagesWithBoxes` ({0: [], 2: [b], 1: [b]} → [1, 2]).
  - `RedactToolTest` (instrumented; fixture: 3 pages, each with text "SECRET-n" at a known position and "PUBLIC-n" elsewhere; title metadata "Confidential"):
    - `textInsideBoxIsGone`: box around "SECRET-1" on page 1 → output page 1 text (`nativeGetPageText`) contains neither "SECRET-1" nor "PUBLIC-1" (page is an image), pages 0 and 2 still contain "SECRET-0"/"PUBLIC-0" and "SECRET-2"/"PUBLIC-2".
    - `redactedPageIsSingleImage`: output page 1 is a single image: `nativeExtractPageImages` returns exactly 1 image and the page text is empty (no new test-only JNI).
    - `metadataCleared`: `nativeGetMetadata(output)` title is null or empty.
    - `outlineKept`: source with 2 bookmarks → `readOutline(output)` has the same 2.
    - `rotatedPageRedactsVisibleArea` (Review Focus 3): page rotated 90 with "SECRET-r" → after redacting the on-screen box, text gone and output page has the displayed (swapped) size.
    - `inputUntouched`: input bytes identical.
- [ ] **Step 2:** Run unit + instrumented → FAIL.
- [ ] **Step 3:** Implement tool and screen. Screen: page viewer with page strip (dot on pages with boxes), `BoxEditor` with `maxBoxes = Int.MAX_VALUE`, delete-selected button, "Redact N areas" button. When `!isPremium`, drawing works, the Apply button calls `onUpgrade()` (pattern from `MergeSplitScreen`). Confirmation dialog `redact_confirm_title` / `redact_confirm_body` before running. Strings: `tool_redact` "Redact", `tool_redact_desc` "Permanently remove private text and images", `redact_hint` "Drag over anything you want to remove for good.", `redact_apply` "Redact %1$d areas", `redact_confirm_title` "Remove for good?", `redact_confirm_body` "Everything inside the boxes will be permanently removed. Pages with redactions become images, so their text can no longer be selected. The document's title and author info will be cleared.", `redact_done_summary` "%1$d pages redacted".
- [ ] **Step 4:** Re-run → PASS.
- [ ] **Step 5:** Commit `feat(tools): permanent redaction (premium)`.

---

### Task 11: Wire into Tools screen and navigation; shortcuts

**Files:**
- Modify: `app/src/main/java/com/pdfallrounder/app/presentation/ui/tools/ToolsScreen.kt`
- Modify: `app/src/main/java/com/pdfallrounder/app/presentation/MainActivity.kt` (`Screen` sealed class, back-target mapping near line 143, `when (screen)` block)
- Modify: `app/src/main/java/com/pdfallrounder/app/presentation/ui/reader/PDFReaderScreen.kt`, `app/src/main/java/com/pdfallrounder/app/presentation/ui/editor/PDFEditorScreen.kt`
- Test: `app/src/test/java/com/pdfallrounder/app/presentation/ui/tools/ToolsScreenWave1Test.kt`

**Interfaces:**
- Produces:
  - `Screen` entries: `data object Redact`, `data object Flatten`, `data object CropPages`, `data object RemoveBlankPages`, `data object EditBookmarks`, `data object FillFormPick`, `data object AddImagePick`; all back to `Screen.Tools`.
  - `Screen.Reader(val path: String, val openForms: Boolean = false)` and `Screen.Editor(val path: String, val startImagePlacement: Boolean = false)` — existing call sites keep compiling via defaults.
  - `ToolsScreen` new params (default `{}`): `onOpenRedact`, `onOpenFlatten`, `onOpenCrop`, `onOpenRemoveBlank`, `onOpenEditBookmarks`, `onOpenFillForm`, `onOpenAddImage`.
  - `ToolItem` gains `val isNew: Boolean = false`; badge shown while `System.currentTimeMillis() < WAVE1_NEW_UNTIL` (`const val WAVE1_NEW_UNTIL: Long` in `ToolsScreen.kt`; placeholder `Long.MAX_VALUE` here, real value = release day + 30 days set in Task 12).
  - Categories: Redact → `ToolCategory.SECURITY`; Flatten, Edit bookmarks, Fill form, Add image → `ToolCategory.EDIT`; Crop, Remove blank pages → `ToolCategory.ORGANIZE`.
- [ ] **Step 1: Failing Compose test** `ToolsScreenWave1Test`: on the "All" tab, the seven titles are present after scrolling; selecting "Organize" shows "Crop pages" and "Remove blank pages" and not "Redact"; clicking "Redact" invokes `onOpenRedact`.
- [ ] **Step 2:** Run `--tests "*ToolsScreenWave1Test"` → FAIL.
- [ ] **Step 3:** Implement. Each tool screen's `onFinished(file)` in `MainActivity`: `fileListViewModel.triggerScan()`, then `InterstitialAdManager.showPostActionAd(this, isPremium, "<tool>") { screen = Screen.Tools }`. Redact gets `isPremium` and `onUpgrade = { screen = Screen.Paywall }`. Shortcuts: pick a PDF with the existing `launchDocumentPicker` flow, import via `FileListViewModel.importDocument`, then `Screen.Reader(path, openForms = true)` / `Screen.Editor(path, startImagePlacement = true)`. Reader: when `openForms` and the document has no form fields, show snackbar `fill_form_no_fields` "This PDF has no fillable fields.". Strings: `tool_fill_form` "Fill form", `tool_fill_form_desc` "Type into PDF form fields", `tool_add_image` "Add image", `tool_add_image_desc` "Place a photo or logo on a page", `tool_new_badge` "New".
- [ ] **Step 4:** Re-run → PASS; full `./gradlew :app:testDebugUnitTest --offline --console=plain` → PASS.
- [ ] **Step 5:** Commit `feat(tools): add Wave 1 tools to Tools screen and navigation`.

---

### Task 12: Release 1.1.0

**Files:**
- Modify: `app/build.gradle.kts` (versionCode 8, versionName "1.1.0")
- Modify: `app/src/main/play/release-notes/en-US/internal.txt`
- Modify: `ToolsScreen.kt` (`WAVE1_NEW_UNTIL` = release day + 30 days, epoch ms)
- Modify (only if an algorithm was ported): `app/src/main/assets/licenses/third_party_notices.txt`

- [ ] **Step 1:** Release notes text: "New tools: Redact (permanently remove private text and images), Flatten forms, Crop pages, Remove blank pages, Edit bookmarks, and Split by page count or file size. Plus quick shortcuts to Fill form and Add image."
- [ ] **Step 2:** Licence check: `grep -ri stirling app/src` → no matches (other than the notices file if Step 3 of any task ported code).
- [ ] **Step 3:** Run in sequence: `./gradlew :app:testDebugUnitTest --offline --console=plain`, `./gradlew lintRelease --offline --console=plain`, `./gradlew bundleRelease --offline --console=plain` → all BUILD SUCCESSFUL, 0 lint errors.
- [ ] **Step 4:** With a device attached: `./gradlew :app:connectedDebugAndroidTest --offline --console=plain` → all PASS. If no device: list these instrumented tests in the hand-off as "owner must run".
- [ ] **Step 5:** `jarsigner -verify app/build/outputs/bundle/release/app-release.aab` → "jar verified."; every `base/lib/arm64-v8a/*.so` LOAD alignment 2**14.
- [ ] **Step 6:** Manual device checks (owner): 300-page PDF through every tool (no crash, Cancel works); rotate during a job; password-protected input → output asks for the same password; redacted text can't be found with the reader's search.
- [ ] **Step 7:** Commit `chore(release): 1.1.0 (versionCode 8) with Wave 1 tools`.
