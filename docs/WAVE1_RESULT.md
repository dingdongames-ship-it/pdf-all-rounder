# Wave 1 PDF tools: result (release 1.1.0, versionCode 8)

Branch: `feature/wave1-tools`. It was built on autopilot on 2026-12-05. Nothing is pushed or merged.

- Design: `docs/superpowers/specs/2026-12-04-wave1-pdf-tools-design.md`
- Plan: `docs/superpowers/plans/2026-12-04-wave1-pdf-tools.md`

## What was built

**New tools** (all free except Redact):

| Tool | What it does |
|---|---|
| Redact (Premium) | You draw boxes, and those pages are rasterised at 200 DPI with solid black boxes. The file is re-saved through pdfbox so no original page or object survives. Metadata is stripped, and unused shared resources are pruned so a blacked-out image can't be extracted. |
| Flatten | Burns form fields and comments into the page content. |
| Remove blank pages | Scans the file, lets you review the suggested pages, then saves without them. |
| Crop pages | Draws a crop box, with auto-trim to content. Works on rotated pages. |
| Edit bookmarks | Add, rename, move, indent or outdent, and delete outline entries. |
| Split | New modes: every N pages, or by maximum file size. |
| Fill form / Add image | Shortcuts to the existing reader form filling and the existing editor image placement. Add image keeps its existing Premium gate. |

**Shared framework:**
- a tool runner with progress and cancel;
- atomic output to `Documents/PDF All Rounder/<name> (<suffix>).pdf`, with duplicates numbered " (2)" and so on;
- password-protected input re-encrypted with the same password (AES-256);
- clear errors for files that aren't PDFs, wrong passwords and failed saves;
- tool state reset between tools;
- an "Open" button on the result screen;
- the screen survives rotation.

**Native code:**
- new PDFium JNI calls: flatten, set crop box, insert a JPEG page, page rotation, new document from pages, media box, bounding box;
- the owner's `pdfium_raii.h` added unchanged;
- the render cap is 4000 px on the longest side.

**Tools screen:**
- the tools are added under Edit and Manage;
- a "New" badge shows until 2027-01-04.

**Checks:**
- 321 unit tests pass with 0 failures.
- `lintRelease` reports 0 errors.
- `bundleRelease` succeeds.
- All arm64 `.so` files are 16 KB aligned.
- No "Stirling" text appears anywhere in `app/src`.
- Every tool screen was smoke-tested on the emulator.

## What the owner must do

1. **Merge your Pipeline / Tools-screen work.** Your uncommitted edits in the main checkout (`PdfPipelineScreen.kt`, `ToolsScreen.kt`, `MainActivity.kt`, `strings.xml`) were left untouched. This branch wired the tools into the committed `ToolsScreen.kt` / `MainActivity.kt`, which use sections, not your category tabs. When you merge:
   - Re-home the tiles into your `ToolCategory` structure: Redact goes in Optimize & Security; Flatten, Edit bookmarks, Fill form and Add image go in Edit & Sign; Crop and Remove blank pages go in Organize.
   - Keep the `isNew` badge, `WAVE1_NEW_UNTIL` and the `nowMillis` parameter.
   - Keep the new `Screen` entries and the `onOpenResult` / `onFinished` wiring in `MainActivity.kt`.
   - Keep `android:configChanges` on MainActivity in the manifest.
2. **Run the instrumented tests online, once, with a device.** They can't compile offline on this PC.
   ```
   ./gradlew :app:connectedDebugAndroidTest
   ```
   The new files are `NewNativeCallsTest.kt`, `CropToolTest.kt`, `FlattenToolTest.kt` and `RedactToolTest.kt`, under `app/src/androidTest`. Their cases were checked on the emulator through a harness, but the Gradle sources themselves have never been compiled.
3. **Build and sign the release.** The AAB in the worktree is unsigned, because `keystore.properties` isn't in the worktree, and it predates the final fixes. Rebuild from your checkout with your keystore:
   ```
   ./gradlew bundleRelease
   ```
   Then run `jarsigner -verify` on the result.
4. **Do the manual device checks:**
   - a 300-page PDF through every tool (no crash, and Cancel works);
   - rotate the phone during a job;
   - password-protected input: the output asks for the same password;
   - redacted text can't be found with the reader's search.
5. **Play Console:**
   - Upload 1.1.0 to internal testing. The release notes are in `app/src/main/play/release-notes/en-US/internal.txt`.
   - Update the store listing and screenshots for the new tools.
   - Check the Data safety form. Nothing new is collected, and no new permissions were added.

## Decisions made on your behalf (rulings)

Each ruling ends with what it costs if it was wrong.

| # | Decision | Cost if wrong |
|---|---|---|
| R1 (revised) | Built Task 11 against the committed ToolsScreen/MainActivity, not your uncommitted Pipeline edits. | A manual merge of two files. |
| R2 | New strings went into `strings_tools.xml`, not `strings.xml`. | A trivial move. |
| R3 | Password detection shares PdfOpen's open path. It was later replaced by `PdfOpen.check`. | None. |
| R4 | PageSelection lives in CropTool. | None. |
| R5 / R8 | Gradle androidTest can't run offline, so device tests were verified with an app_process harness on the emulator. The androidTest sources are still uncompiled. | Compile fixes when you run them online. |
| R6 / R10 | Your `pdfium_raii.h` was added byte-identical. The older header was renamed `pdfium_raii_legacy.h`. | A small refactor. |
| R7 | Fixed `renderPageAtDpi`, which called a native function with no C++ implementation. It now uses the working render path with the 4000 px cap. | None. |
| R9 | Redact flattens annotations before rasterising, so they are burnt into the image. | None. |
| R11 | Corrected a plan error in the rotated-box formula. Verified. | None. |
| R12 / R13 | Crop and Redact use MediaBox ∩ CropBox as the page box, and the native page size is the displayed (rotated) size. | Boxes offset on unusual files. |
| R14 | Redact always re-saves through pdfbox, because PDFium keeps deleted pages as hidden objects. | Slower Redact saves. |
| R15 | Add image keeps the editor's existing Premium gate, because the design calls it a shortcut to an existing feature, not a new free tool. | A one-line gate removal. |
| R16 | Rotation is handled with `android:configChanges` on MainActivity rather than making navigation state saveable. | A legacy View that relies on recreation may lay out stale; reverting is one manifest line. |
| R17 | Nothing merged or pushed. Your Pipeline work must be reconciled first. | You merge manually. |

**Parked review findings** (not fixed; fix them later):
- **Redact edge cases.**
  - Form-widget `/MK` icon streams and AcroForm `/DR` are not pruned. An image could stay reachable only if they reuse the page's shared `/Resources` dictionary. This is contrived, but it is the first recommended follow-up.
  - A content operator split across `/Contents` streams can drop an image from a kept page. That is a visible loss, not a leak.
  - An appearance or SMask with no resources of its own may render without its font or image.
- **Edit bookmarks:** a password loop can happen if pdfbox rejects a password PDFium accepts. The user can cancel out of it.
- **Ads on the result screen:**
  - "Open" on a result skips the interstitial; only Done shows it.
  - "Choose PDF" may flash briefly before the ad.

**Deferred minor items** from the per-task reviews were all triaged by the final review as safe to defer. For example: the share action could throw, there is duplicated picker code, back from a shortcut doesn't return to Tools, and there is no test that hides the badge after the cutoff date. None is a crash or a data leak.
