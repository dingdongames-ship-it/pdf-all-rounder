# PDF All Rounder — Build Environment (verified)

This file documents the **actual, verified** build environment for this project.
It supersedes the build-version claims in `README.md` (which are stale).

## Verified toolchain

| Component | Version / Location | Notes |
|---|---|---|
| **JDK (Gradle daemon)** | Microsoft OpenJDK 21.0.12 — `C:\Program Files\Microsoft\jdk-21.0.12.8-hotspot` | `JAVA_HOME` set permanently via `setx` (user env). Fallback daemon JVM. |
| **Gradle** | 9.6.1 (wrapper) | Auto-downloaded by the wrapper |
| **Android Gradle Plugin** | 9.3.1 | Pinned in `gradle/libs.versions.toml` |
| **Kotlin** | 2.3.10 | Pinned in `gradle/libs.versions.toml` |
| **Android SDK** | `C:\Users\nizam\AppData\Local\Android\Sdk` | Configured in `local.properties` (gitignored) |
| **compileSdk / targetSdk / minSdk** | 36 / 36 / 24 | In `app/build.gradle.kts` |
| **NDK** | **28.0.13004108** (`28.0.13004108`) | ⚠️ Must be pre-installed via SDK Manager — AGP will **not** auto-download this exact version |
| **CMake** | 3.22.1 | Pinned in `app/build.gradle.kts` |
| **JDK 26 toolchain** | Eclipse Temurin 26.0.2+10 | **Auto-provisioned** by Gradle's foojay resolver into `~/.gradle/jdks/` — no manual install |
| **Daemon JVM (this repo)** | JetBrains JDK 25 (auto-provisioned) | Pinned by committed `gradle/gradle-daemon-jvm.properties` — overrides `org.gradle.java.home` |

## Setting up a fresh machine

### 1. JDK 21 (system)
Install any JDK 21+ (Microsoft OpenJDK build recommended) and make it the
permanent JAVA_HOME:

```
setx JAVA_HOME "C:\Program Files\Microsoft\jdk-21.0.12.8-hotspot"
```

New terminals will pick it up. (Gradle's daemon JVM for this repo is actually
auto-provisioned JetBrains JDK 25, so a bare JDK 21 is sufficient to bootstrap.)

### 2. Android SDK + NDK
1. Install Android Studio (or `cmdline-tools`).
2. Install platform **android-36**.
3. Install **NDK 28.0.13004108**:
   - Android Studio → SDK Manager → SDK Tools → NDK (Side-by-side) → **28.0.13004108**.
   - Or: `sdkmanager "ndk;28.0.13004108"`.
4. Point the project at the SDK (gitignored, never commit):

```
sdk.dir=C\:\\Users\\<You>\\AppData\\Local\\Android\\Sdk
```

### 3. Build
```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:bundleRelease        # signed release AAB
./gradlew :app:testDebugUnitTest    # 108 unit tests
./gradlew :app:lintDebug            # lint
```

Outputs:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`

## Release signing (already configured)

- Keystore: `app/release-keystore.jks` (alias `pdfallrounder`, valid to Dec 2053)
- Credentials: `app/keystore.properties` — **both are gitignored; back them up
  somewhere safe — losing them permanently blocks future Play Store updates.**
- `bundleRelease` signs automatically when `app/keystore.properties` exists.

## 16 KB page-size compliance (Android 15+ / Play requirement)

All 64-bit native libs are aligned to 16 KB (`p_align = 0x4000`), verified with
`llvm-readelf`. Achieved via:
- `app/src/main/cpp/CMakeLists.txt` — `-Wl,-z,max-page-size=16384`
- `app/build.gradle.kts` — `-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON`, NDK r28
- `app/src/main/jniLibs/{arm64-v8a,x86_64,armeabi-v7a}/libc++_shared.so` — NDK r28's aligned copy (OpenCV's AAR bundles a 4 KB one)
- Dependencies: OpenCV 4.11.0, LiteRT 2.1.6 (both ship 16 KB-aligned libs)

**LiteRT note:** `app/libs/litert-api-2.1.6.jar` is `classes.jar` extracted from
the `litert-api` AAR (both `litert`/`litert-api` AARs share the manifest package,
so AGP's merger rejects them as a pair). When bumping the LiteRT version,
re-extract `classes.jar` from `litert-api:<version>.aar` into `app/libs/` and
update the `files(...)` path in `app/build.gradle.kts`.

## Verification recipe (run after any change)

```bash
export JAVA_HOME="/c/Program Files/Microsoft/jdk-21.0.12.8-hotspot"   # bash only
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:bundleRelease
```
