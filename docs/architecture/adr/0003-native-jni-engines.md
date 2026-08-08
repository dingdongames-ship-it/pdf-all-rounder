# ADR-0003 — Native engines (PDFium / OpenCV / TFLite) via one JNI bridge

- **Status:** Accepted
- **Date:** 2026-08-08
- **Applies to:** `app/src/main/cpp/`, `CMakeLists.txt`, `app/src/main/jniLibs/`

## Context

PDF rendering, image scanning, and on-device AI features require native
libraries that cannot be delivered in pure Kotlin. The app also targets
Android 15+ devices, which require ELF LOAD segments aligned to 16 KB pages.

## Decision

- One native target `pdf_all_rounder_native` (CMake) exposes a single JNI
  bridge to Kotlin; prebuilt engines are linked/embedded:
  - PDFium (`libpdfium.so`, jniLibs) for rendering
  - OpenCV (`libopencv_java4.so`) for scanning/image pipelines
  - TensorFlow Lite (`libtensorflowlite_jni.so`) for on-device AI
  - `libc++_shared.so` shared C++ runtime
- **16 KB page-size compliance** (Android 15+ / SDK 35+):
  - `target_link_options(... "-Wl,-z,max-page-size=16384")` in CMake
  - `-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON` to CMake
  - Prebuilt jniLibs re-aligned with NDK `llvm-objcopy --page-size=16384`
- **NDK pin**: 28.0.13004108 (kept in sync with `.github/workflows/build.yml`).
- **ABIs**: arm64-v8a, armeabi-v7a, x86_64 (debug for emulators); release
  uses R8 + ABI selection.

## Consequences

- **Good**: 16 KB alignment verified end-to-end (APK check passes for all
  listed `.so` files).
- **Cost**: native debug builds are large (multi-ABI debug APK ≈ 248 MB);
  release AAB shrinks via R8/resource shrinking + per-device ABI delivery.
- **Rule**: native memory ownership stays inside the JNI layer; the Kotlin
  side treats returned handles as opaque and never frees native memory
  directly (see ADR-0004 for page-bitmap recycling).
