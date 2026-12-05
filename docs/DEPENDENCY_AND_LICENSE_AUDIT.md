# Dependency & licence audit — PDF All Rounder

Audit date: 2026-11-19. Scope: everything packaged into the Android app (`:app`, `:features:translate`),
bundled native binaries, assets and resources. Versions are taken from `gradle/libs.versions.toml`
and `app/build.gradle.kts` as they stand after this audit. This is an engineering audit, not legal advice.

## Decisions at a glance

| Component | Version | Licence | Decision | Notes |
|---|---|---|---|---|
| **iText 5** (`com.itextpdf:itextpdf`) | 5.5.13.3 | **AGPL-3.0** or paid commercial | **Removed** | Shipping AGPL code in a closed-source app requires releasing the whole app's source under AGPL or buying a commercial licence. Replaced (see below). |
| **PdfBox-Android** (`com.tom-roush:pdfbox-android`) | 2.0.27.0 (tag `v2.0.27.0`, commit `45da926`) | Apache-2.0 | **Added** | Used only for password lock/unlock (AES-256, PDF security handler R6). Last release Jan 2023 — monitor; upstream Apache PDFBox 2.0.x. NOTICE reproduced in app. |
| Bouncy Castle `bcprov/bcpkix/bcutil-jdk15to18` | pinned **1.79** (PdfBox brings 1.72) | MIT-style (Bouncy Castle licence) | **Added (transitive, pinned)** | 1.72 is affected by CVE-2023-33201, CVE-2024-29857, CVE-2024-30171, CVE-2024-30172; pinned via Gradle `constraints`. Check for newer releases when building. |
| Android framework `android.graphics.pdf.PdfDocument` | SDK | Android SDK terms | **Adopted** | Replaces iText for text/HTML/JSON/XML → PDF (`StyledPdfWriter`). Produces real, selectable text. |
| **LiteRT / TensorFlow Lite** + `hed_lite_model_quantize.tflite` | 2.1.6 / unknown | Apache-2.0 (runtime) / **unknown (model)** | **Removed** | The model's origin and licence are undocumented (added in an AI-generated commit). Edge detection now uses OpenCV. Model moved to `_quarantine_unknown_provenance/`. |
| PDFium (prebuilt, `bblanchon/pdfium-binaries`) | "latest" at fetch time | BSD-3-Clause / Apache-2.0 (+ bundled libs below) | **Retain** | Notices now shipped. **Action:** `cpp/fetch_pdfium.sh` downloads `releases/latest` — pin a release tag and record its SHA-256 for reproducible, auditable builds. |
| ↳ FreeType | bundled in PDFium | FTL (BSD-style with credit) / GPL-2.0 | Retain under FTL | FTL requires a documentation credit — included in notices. |
| ↳ libjpeg-turbo | bundled | IJG + BSD-3-Clause + zlib | Retain | IJG requires "based in part on the work of the Independent JPEG Group" — included. |
| ↳ ICU, Little-CMS, OpenJPEG, libpng, libtiff, zlib, Abseil, AGG 2.3, fast_float, simdutf, cpu_features, libunwind, LLVM libc, Catapult | bundled | Unicode / MIT / BSD-2 / libpng / libtiff / zlib / Apache-2.0 / BSD-style | Retain | Full licence texts (shipped with pdfium-binaries) included in notices. |
| OpenCV (`org.opencv:opencv`) | 4.11.0 | Apache-2.0 | Retain | Now also used for scanner edge detection. |
| AndroidX, Compose, Room, CameraX, DataStore, Glance, Navigation, Biometric, Security-crypto, ProfileInstaller | see catalog | Apache-2.0 | Retain | |
| Kotlin stdlib, kotlinx.coroutines | 2.3.10 / 1.9.0 | Apache-2.0 | Retain | |
| Coil | 2.6.0 | Apache-2.0 | Retain | |
| Lottie | 6.4.0 | Apache-2.0 | Retain | `splash_animation.json` is referenced but not present — supply only original or properly licensed animations. |
| ML Kit text recognition / translation, Play services, Google Mobile Ads, UMP, Play Billing, Play Review, Play Feature Delivery, Install Referrer | see catalog | Google proprietary terms | Retain | Not open source; governed by Google APIs ToS / product terms and Play policies. |
| LeakCanary (debug only, if enabled), JUnit, Robolectric, MockK, Espresso | see catalog | Apache-2.0 / EPL-1.0 (JUnit 4) | Retain (not shipped in release) | |

## Assets and resources

| Item | Finding | Action |
|---|---|---|
| `res/drawable/tt_*.png` (81 files) | Byte-identical to files in the decompiled competitor APK (`All PDF Reader.apk_Decompiler.com`). Advertising-SDK artwork (ByteDance/Pangle). Not referenced anywhere. | Moved to `_quarantine_competitor_assets/`. |
| `res/mipmap-*/ic_launcher_background.png`, `ic_launcher_foreground_round.png` (10 files) | Byte-identical to the competitor's launcher assets. Not referenced (the adaptive icon uses `@drawable/ic_launcher_background` and `@mipmap/ic_launcher_foreground`). | Moved to `_quarantine_competitor_assets/`. |
| 4 strings (`feature_request_hint`, `onboarding_scan_subtitle`, `onboarding_reader_title`, `may_contain_ads`) | Word-for-word identical to the competitor's strings. | Rewritten in original wording. |
| App code | 138 distinctive long string literals in our Kotlin sources were searched for in all 16,278 decompiled competitor Java files: **0 matches**. Good evidence, not proof, that no code was copied. | — |
| Own launcher icon (`ic_launcher*.png`, `ic_launcher_foreground*.png`) | Differs from the competitor's files. Described in history as "designer artwork". | **Owner:** keep the designer's licence/assignment on file. |
| Store screenshots / feature graphic | Generated from the app UI. | — |

## Reference projects (not dependencies)

| Project | Licence | Use |
|---|---|---|
| MuPDF | AGPL-3.0 or Artifex commercial | **Reject for embedding** (same problem as iText). Reference only. |
| iText 7/8/9 | AGPL-3.0 or commercial | Reject (same as iText 5). |
| Stirling-PDF, PDF Arranger, Okular, SumatraPDF, Sioyek | mostly GPL/AGPL family | Reference only — study behaviour and UX, never copy code. |
| PDF.js, pdf-lib, pypdf, qpdf, printpdf, ReportLab | Apache-2.0 / MIT / BSD | Not needed on Android today (would add a JS/Python/Rust runtime or duplicate PDFium). pypdf was used **only as an independent test oracle** off-device. |

## How this was verified
- Whole app compiled (132 Kotlin files, Kotlin 2.3.10 + Compose compiler) against `android-36/android.jar`, the project's own compiled dependency jar with **iText and TensorFlow classes deleted**, and PdfBox-Android 2.0.27.0 built from its official source: **0 errors**.
- AES-256 lock/unlock with the same PdfBox calls verified independently with pypdf: `/Filter /Standard /V 5 /R 6 /CFM /AESV3`, wrong password rejected, correct password opens, permissions print=yes / modify=no / copy=no / accessibility=yes, unlocked output unencrypted with text intact.
- Not verified here: a Gradle build, the Android `PdfDocument` text-to-PDF path at runtime, on-device behaviour. Run `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest` and test on a device.
