<!-- Sync Impact Report: 0.0.0 (template) → 1.0.0 (initial ratification). Modified: all five placeholder principles replaced with concrete project rules. Added: "Platform & Compliance Standards" (Section 2) and "Engineering Workflow & Quality Gates" (Section 3). Removed: none. TODOs: none — all placeholders resolved; RATIFICATION_DATE set to today as the template carried no prior adoption date. -->
# PDF All Rounder Constitution

## Core Principles

### I. Factual Grounding (NON-NEGOTIABLE)
Every code change MUST be grounded in the actual repository. Never invent APIs, classes,
dependencies, or behaviors that do not exist. Verify exact class declarations, function
signatures, import paths, and build configuration in the real files before writing code. If a
library, symbol, or file is missing or ambiguous, inspect the project structure explicitly —
never fabricate placeholder code or guess API behavior. All changes MUST be traceable to
verified source; anything not verified is treated as unknown and MUST be checked before use.

### II. Read Before Write
No file MAY be modified before it has been read and understood. Read the target source files,
their dependencies, and the relevant build configuration (build.gradle.kts, CMakeLists.txt,
AndroidManifest.xml) before attempting changes. Reuse existing helpers, components, and
patterns rather than reimplementing them. Prefer the smallest possible diff that satisfies the
requirement, and follow surrounding conventions rigorously.

### III. Native & Memory Safety
All JNI / C++ PDFium pointers (FPDF_DOCUMENT, FPDF_PAGE, FPDF_BITMAP) MUST be freed in
try-finally or RAII blocks — never leaked, never double-freed. Concurrent access to native
page/document caches MUST be synchronized. Android Bitmap allocations MUST be recycled
explicitly after OCR or rendering operations. All native shared libraries MUST keep ELF LOAD
segments aligned to 16 KB page boundaries (Android 15+ requirement); prebuilt .so files MUST be
re-aligned with llvm-objcopy when updated.

### IV. Concurrency & Thread Safety
File I/O, PDF rendering, and ML/OCR processing MUST NEVER execute on Dispatchers.Main. Heavy
work MUST be offloaded to Dispatchers.IO or Dispatchers.Default. Long-running async operations
MUST be bounded (e.g., withTimeout) so a hung task cannot pin an Activity or leak resources in
long-lived scopes; Activity references in singletons MUST use WeakReference. UI state updates
MAY return to the main dispatcher, but only after heavy work completes off-thread.

### V. Continuous Verification Loop
Every code change MUST be verified before it is considered complete: run
`./gradlew :app:assembleDebug` and `./gradlew :app:testDebugUnitTest` and drive both to zero
errors and zero test failures. No task MAY be marked complete while the build fails or tests
fail. Release readiness additionally requires `./gradlew :app:bundleRelease` to succeed. When a
check fails, fix the root cause and re-run the full loop — never skip or silence a failing gate.

## Platform & Compliance Standards

Stack: Kotlin + Jetpack Compose (MVVM), native C++ PDFium via JNI/CMake, Room/DataStore for
local persistence, ML Kit for on-device OCR, CameraX for scanning. Build environment: JDK 21,
Gradle 8.7, AGP 8.5.2, compileSdk 36, minSdk 24, NDK r26+, CMake 3.22.1+.

Privacy-first: all document processing is local and on-device; user files MUST NOT leave the
device except for explicitly user-initiated AI chat calls. Release builds MUST enable R8
(minifyEnabled + shrinkResources) and replace all AdMob test IDs with production IDs before
publishing. Play Store compliance MUST be maintained: accurate Data Safety answers, justified
MANAGE_EXTERNAL_STORAGE, 16 KB page alignment, and a signed App Bundle for upload. Versioning
follows semver (versionCode increments per release; versionName per user-visible release).

## Engineering Workflow & Quality Gates

Features follow the spec-kit workflow: /speckit-specify → /speckit-plan → /speckit-tasks →
/speckit-implement → /speckit-converge, writing artifacts under specs/. Layer boundaries MUST
be respected: composables render state and emit events; business logic lives in ViewModels;
data access lives in repositories and stores. Gate logic and business rules MUST have unit
tests (testDebugUnitTest). Commits use conventional-commit style (feat:, fix:, docs:, chore:,
ci:) with a clear subject line and a body explaining the why.

## Governance

This constitution supersedes ad-hoc practice and informal convention. Amendments require a
documented change plus a version bump: MAJOR for backward-incompatible principle removals or
redefinitions, MINOR for new principles or materially expanded sections, PATCH for
clarifications and wording. Compliance is checked at the /speckit-specify and /speckit-plan
gates and during code review; any change that contradicts a principle MUST include an explicit,
documented justification. The constitution is reviewed for accuracy at every feature lifecycle.

**Version**: 1.0.0 | **Ratified**: 2026-08-06 | **Last Amended**: 2026-08-06
