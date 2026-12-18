# AGENTS.md — guide for AI coding assistants (ChatGPT, Codex, Claude, Gemini)

Read this whole file before changing anything. It tells you what the app is, how the code is laid
out, which free open-source projects you may build on, and the rules every change must follow.
It can also be pasted as the instructions of a custom GPT.

Last checked: 2026-12-18 (app 1.2.0, versionCode 9).

---

## 1. What the app is

**PDF All Rounder** (`com.pdfallrounder.app`) is an offline Android PDF reader and toolkit on Google Play.
It earns money from **AdMob ads for free users** and a **Premium subscription** (Play Billing) that removes ads.

Every feature must:
- work on-device, with no upload of user files to any server;
- be fast on mid-range phones;
- look premium and custom. That means no emoji used as icons and nothing that looks template-made or AI-generated.

## 2. Tech stack (do not change without a reason written in the PR)

| Area | Choice |
|---|---|
| Language / UI | Kotlin 2.3, Jetpack Compose, Material 3 |
| Architecture | Plain `ViewModel`s and repositories, no DI framework (no Hilt/Koin) |
| SDK | `minSdk 24`, `targetSdk 36`, `compileSdk 36`. **No core-library desugaring**: do not use `java.time` or `java.util.Base64` |
| Rendering | PDFium through our own JNI bridge (`app/src/main/cpp/pdf_bridge.cpp`, `pdfium_raii.h`), binaries from bblanchon/pdfium-binaries |
| Editing / writing | PdfBox-Android 2.0.27.0 (Apache-2.0) with Bouncy Castle pinned to 1.79; Android `PdfDocument` for text→PDF |
| OCR / translate | ML Kit (unbundled text recognition; translate in the `:features:translate` dynamic module) |
| Images | OpenCV 4.11 (scanner edges), Coil |
| Storage | Room, DataStore |
| Tests | JUnit 4, Robolectric 4.17-beta-2 (`@Config(sdk = [34], manifest = Config.NONE)`), MockK, instrumented tests |

## 3. Code map

```
app/src/main/java/com/pdfallrounder/app/
  core/pdf, core/nativebridge   PDFium JNI wrappers, document open/render
  data/tools                    one class per PDF tool (CropTool, RedactTool, SplitPlanner …) + shared
                                ToolInputStager / ToolOutputWriter / ToolErrors / PdfOpen
  data/document, data/indexer, data/local, data/repository, data/premium, data/ml
  domain/model                  plain data models
  devtools                      offline developer tools (pure Kotlin logic, unit-tested)
  presentation/ui/...           Compose screens; presentation/viewmodel
  presentation/MainActivity.kt  `Screen` sealed class + `when(screen)` navigation + `backTarget()`
  ui/theme, ui/components       design system — reuse these, do not invent new colours/typography
features/translate              dynamic feature module
docs/                           specs, plans, audits (read docs/DEPENDENCY_AND_LICENSE_AUDIT.md)
```

**Pattern for a new PDF tool:** pure logic class in `data/tools` (no Android UI imports) →
unit tests → ViewModel → Compose screen → `Screen` entry + back target in MainActivity → tile in
`ToolsScreen` → strings in their own `res/values/strings_<feature>.xml`.

## 4. Free open-source projects you may use

Licences were checked on GitHub on 2026-12-18. The app is closed-source and earns money, so **only
permissive licences (Apache-2.0, MIT, BSD) may be shipped.** Keep every licence notice in the in-app
open-source notices screen, and update `docs/DEPENDENCY_AND_LICENSE_AUDIT.md` when you add one.

### Already in use — extend these first

| Project | Licence | Status | Use it for |
|---|---|---|---|
| [bblanchon/pdfium-binaries](https://github.com/bblanchon/pdfium-binaries) | MIT (+ PDFium BSD/Apache) | Latest `chromium/8206`, 2026-12-09 | Rendering, text extraction, search, links, form fields. **Pin a release tag and its SHA-256 in `cpp/fetch_pdfium.sh`, never "latest".** |
| [TomRoush/PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) | Apache-2.0 | v2.0.27.0, no newer release | Merge, split, rotate, encrypt/decrypt, metadata, bookmarks, form fill, watermark, page labels. Upstream [apache/pdfbox](https://github.com/apache/pdfbox) is at 3.0.8 / 2.0.37: check upstream CVEs, since the Android port lags. |
| Android `android.graphics.pdf` (`PdfRenderer`, `PdfDocument`) | Android SDK | Built in | Simple render fallback and creating PDFs from text/images |
| OpenCV | Apache-2.0 | 4.11.0 | Scanner edge detection, perspective fix, image filters |

### Good candidates to add

| Project | Licence | Status | Why / caveat |
|---|---|---|---|
| [Jetpack `androidx.pdf`](https://developer.android.com/jetpack/androidx/releases/pdf) | Apache-2.0 | **1.0.0-beta01** (2026-08-26), not stable | `PdfViewerFragment` and `EditablePdfViewerFragment` (ink annotations, highlights, form filling via `androidx.ink`). **Read/render needs minSdk 28** and our minSdk is 24, so gate it behind an API check with our PDFium viewer as fallback. Wait for 1.0.0 stable before making it the main viewer. |
| [adaptech-cz/Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) | Apache-2.0 | 4.9.0 (Tesseract 5.5.1) | Fully offline OCR for languages ML Kit lacks. Traineddata files are large: deliver them on demand (dynamic module or download with checksum), never in the base APK. |
| [zxing/zxing](https://github.com/zxing/zxing) | Apache-2.0 | 3.5.4, maintenance mode | QR code generation (for example "share as QR"). For scanning, prefer ML Kit barcode. |

### Reference only — study the behaviour, do NOT copy code

| Project | Licence | Note |
|---|---|---|
| [ArtefactApp/Artefact](https://github.com/ArtefactApp/Artefact) | MIT or Apache-2.0 | Offline Kotlin/Compose reader and editor with a Rust engine. Useful ideas for feature scope and its no-INTERNET approach. |
| [sammyZi/pdf-tools](https://github.com/sammyZi/pdf-tools) | MIT | 24 on-device tools on PdfBox-Android and androidx.pdf. Useful for a list of tools users expect. |
| [codegeasse1/docreader](https://github.com/codegeasse1/docreader) | MIT | PdfRenderer + PdfBox-Android. **Its README says a signing keystore is committed publicly: a sign of weak hygiene.** |
| [DImuthuUpe/AndroidPdfViewer](https://github.com/DImuthuUpe/AndroidPdfViewer) | Apache-2.0 | Classic PDFium view and many forks; we already have our own PDFium bridge, so adding it would duplicate ~16 MB of native code. |

Small hobby repos have unknown authorship and quality. Even with a permissive licence, write our
own implementation. If any permissive code is ever copied, keep its copyright header and add it to the notices.

### Never use

- **MuPDF, iText 5/7/8/9** (AGPL-3.0): they would force the whole app open-source.
- **GPL/AGPL apps** such as Stirling-PDF, Okular, SumatraPDF and PDF Arranger: do not copy their code, names or logos.
- **The decompiled competitor APK** and anything extracted from it: never open, read or copy it.
- Any website the idea came from: copy nothing and never name it in the app.

## 5. Clean-code rules

1. **Logic apart from UI.** Tools and parsers are pure Kotlin classes, testable on the JVM. Composables only render state and send events.
2. **One responsibility per file.** Keep files small and named after what they do. Follow the existing `XTool` / `XToolScreen` / `XViewModel` naming.
3. **State:** a `ViewModel` exposes one immutable `StateFlow<UiState>`. Long work runs on `Dispatchers.IO`/`Default`, is cancellable, and reports progress.
4. **Errors:** map failures to the typed errors in `ToolErrors` / `DevToolException`. Show friendly text from string resources. Never swallow exceptions silently, and never show stack traces to users.
5. **Native code:** every PDFium handle is owned by an RAII wrapper (`pdfium_raii.h`). Check every JNI return, and never let a C++ exception or NULL cross into Kotlin.
6. **Files:** read input through `ToolInputStager` and write output through `ToolOutputWriter` (SAF / MediaStore). Clean caches with `ToolCacheCleaner`. Never require broad storage permission for a new feature.
7. **Big inputs:** cap text length and page counts, and stream instead of loading whole files. Copy/Share must survive the Binder size limit.
8. **Strings and resources:** no hard-coded user text. Put each feature's strings in its own `strings_<feature>.xml`. Use theme tokens from `ui/theme`.
9. **Accessibility:** every icon has a content description, touch targets are at least 48 dp, and text scales.
10. **No dead code, no TODOs without an owner, no commented-out blocks.** Delete what is unused.
11. **Dependencies:** add a library only if it saves real work. Record its licence and version in the catalogue (`gradle/libs.versions.toml`) and the audit doc. Native libraries must be 16 KB page-aligned (Play requirement).

## 6. Ads, billing and Play policy

- Ads are consent-gated through UMP first.
- The banner shows only in the reader and editor chrome. An interstitial is allowed only after a finished action, paced, and **never while reading or editing**.
- Premium removes all ads. Check `isPremium` before any ad call.
- Use only the AdMob units already wired in the code. Do not create or paste other ad unit IDs.
- Keep the Data safety form true: declare ads and the advertising ID, and say that files stay on the device.

## 7. Security and secrets

- Never commit `keystore.properties`, `*.jks`, `local.properties`, API keys or passwords.
- Treat every PDF as hostile input: catch parse errors, limit decompression sizes, and never execute embedded JavaScript.
- Exported components: `exported=false` unless the component is required to be exported (the share/open intents).

## 8. Build and test (Windows, Git Bash)

```bash
export JAVA_HOME="/c/Program Files/Microsoft/jdk-21.0.12.8-hotspot"
./gradlew :app:testDebugUnitTest --offline --console=plain     # unit tests
./gradlew :app:lintRelease --offline --console=plain           # must report 0 errors
./gradlew :app:installDebug --offline --console=plain          # use :app:, not plain installDebug
./gradlew :app:connectedDebugAndroidTest --console=plain       # emulator; may need online
```

- Never run two Gradle commands at the same time.
- On this PC, online dependency downloads can fail with an SSL error. Build `--offline` when the dependencies are cached.

## 9. Definition of done for any change

- [ ] Tests written first (TDD) and passing. The unit suite stays green (429+ tests at 1.2.0).
- [ ] `lintRelease` has 0 errors.
- [ ] Checked on an emulator or phone: happy path, back navigation, rotation, a large file and a password-protected file.
- [ ] No new licence outside Apache/MIT/BSD. The notices screen and the licence audit are updated.
- [ ] Strings are in resources. No emoji icons. The UI matches the existing theme.
- [ ] `versionCode`/`versionName` and the Play release notes are bumped only in a release commit.
- [ ] Commit messages follow the conventional style: `feat(scope): …`, `fix(scope): …`, `chore(release): …`.

## 10. Suggested next features (each one is a separate branch and PR)

1. **Annotations and form filling:** `androidx.pdf` `EditablePdfViewerFragment` on API 28+ once 1.0.0 is stable; PdfBox-Android `PDAcroForm` for filling forms on all API levels.
2. **Offline OCR → searchable PDF:** ML Kit or Tesseract4Android text, written as an invisible text layer with PdfBox-Android.
3. **Compress PDF:** downsample images with PdfBox-Android plus Android `Bitmap` re-encoding, and show the size before and after.
4. **Sign PDF:** a drawn signature placed as an image stamp. Real digital signatures (PAdES) come later, with Bouncy Castle.
5. **Images ↔ PDF and PDF → images:** PDFium render plus `PdfDocument`.
6. **Pin PDFium:** pin a release and its SHA-256 in `fetch_pdfium.sh` (open item from the licence audit).
7. **Open follow-ups from 1.2.0:**
   - guard `Timestamps.format`;
   - cap the paste length in `ToolTextField`;
   - shrink the regex reply budget;
   - remove the stale comment next to `DEVTOOLS_NEW_UNTIL`.
