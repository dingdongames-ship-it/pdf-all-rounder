import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// ── Release signing — keys live in app/keystore.properties (gitignored) ──
val keystorePropertiesFile = rootProject.file("app/keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

// JVM toolchain — JDK 26 (installed from the extracted OpenJDK 26 folder)
kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

android {
    // This module is the dynamic-feature base: on-demand modules (e.g.
    // :features:translate) extend it and ship their own splits.
    dynamicFeatures += listOf(":features:translate")
    namespace = "com.pdfallrounder.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pdfallrounder.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 8
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Officially documented 16 KB page-size opt-in for the native build.
        // NDK r28 aligns by default, but this keeps alignment enforced if the
        // NDK is ever downgraded. (Linker flags live in CMakeLists.txt.)
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
            }
        }
    }

    // NDK r28 — required for 16 KB page-size compliance: r28 compiles CMake
    // output aligned to 16 KB by default and ships a 16 KB-aligned libc++_shared.
    // NOTE: this exact version must be pre-installed via SDK Manager (it is not
    // auto-downloaded by AGP; a fresh machine must install NDK 28.0.13004108).
    ndkVersion = "28.0.13004108"

    // App Bundle — final output is .aab
    bundle {
        language { enableSplit = true }
        density { enableSplit = true }
        abi { enableSplit = true }
    }

    // Must be declared before buildTypes — buildTypes references it lazily by name
    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    testOptions {
        unitTests {
            // Process the merged app manifest + src/test/AndroidManifest.xml so
            // Robolectric Compose UI tests can resolve ComponentActivity.
            isIncludeAndroidResources = true
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // Keep all three ABIs in debug builds for emulator (x86_64) support
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // Ship only real-device ABIs in release — x86_64 is emulator-only and
            // bloats the universal APK by ~95 MB of native libs (OpenCV, ML Kit,
            // PDFium, TFLite) across all three copies.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign with the project keystore when available (falls back to unsigned in CI)
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // CMake native build for C++ PDFium engine
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Avoid packaging duplicates from native libs
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room schema output directory for KSP
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Export the Room schema JSONs into the androidTest APK so MigrationTestHelper
// (app/src/androidTest/.../MigrationTest.kt) can validate them on-device.
android {
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

dependencies {
    // ── AndroidX Core ──
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // ── Compose BOM ──
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.windowSizeClass)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // Debug-only leak detection — never shipped in release builds.
    debugImplementation(libs.leakcanary.android)

    // ── Navigation ──
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // ── DataStore ──
    implementation(libs.androidx.datastore.preferences)

    // ── Coroutines ──
    implementation(libs.kotlinx.coroutines.android)

    // ── Room (SQLite) ──
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // ── CameraX ──
    implementation(libs.androidx.camerax.core)
    implementation(libs.androidx.camerax.camera2)
    implementation(libs.androidx.camerax.lifecycle)
    implementation(libs.androidx.camerax.view)

    // ── LiteRT (TensorFlow Lite) removed: the scanner's edge detection now uses OpenCV
    //    (EdgeDetector.kt), so the "HED-lite" model of unknown provenance is no longer shipped.

    // ── PDF password protection: PdfBox-Android (Apache-2.0). Replaced iText 5 (AGPL-3.0),
    //    which cannot be shipped in a closed-source app without a commercial licence. ──
    implementation(libs.pdfbox.android)
    constraints {
        implementation(libs.bouncycastle.bcprov) { because("Fixes CVE-2023-33201, CVE-2024-29857, CVE-2024-30171, CVE-2024-30172 in 1.72") }
        implementation(libs.bouncycastle.bcpkix) { because("Keep Bouncy Castle modules on one version") }
        implementation(libs.bouncycastle.bcutil) { because("Keep Bouncy Castle modules on one version") }
    }

    // ── OpenCV (Manual integration often required, but using the lib for now) ──
    implementation(libs.opencv.android)
    implementation(libs.coil.compose)
    implementation(libs.lottie.compose)

    // ── ML Kit (Document scanning / OCR + on-device translation) ──
    implementation(libs.google.play.mlkit.text.recognition)
    // ML Kit inside the on-demand :features:translate split needs this in the BASE APK,
    // otherwise the feature's MlKitInitProvider crashes at startup with a
    // MissingDependencyException (ML Kit components split across APKs).
    implementation(libs.google.mlkit.playstore.dynamic.feature.support) {
        // This beta (the latest published) depends on the deprecated monolithic
        // com.google.android.play:core:1.10.0, which collides with the app's
        // modular feature-delivery / review artifacts. feature-delivery 2.1.0
        // already provides the same splitinstall / SplitCompat classes at runtime.
        exclude(group = "com.google.android.play", module = "core")
    }

    // ── Monetization (subscriptions + ads for the free tier) ──
    implementation(libs.android.billing.ktx)
    implementation(libs.google.play.services.ads)
    // Google's consent SDK (UMP): required before serving ads in the EEA, UK and Switzerland
    implementation(libs.user.messaging.platform)
    implementation(libs.play.review.ktx)
    // On-demand module delivery (SplitInstallManager) for :features:translate
    implementation(libs.play.feature.delivery)

    // ── Security ──
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.security.crypto)

    // ── Performance (Baseline Profiles) ──
    implementation(libs.androidx.profileinstaller)

    // ── Testing ──
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.robolectric)
    // Compose UI tests run under Robolectric (fast, deterministic, and CI-safe
    // vs. Espresso which breaks on API 33+ / preview emulators).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    // Room schema migration tests (MigrationTestHelper + exported JSON schemas)
    androidTestImplementation(libs.androidx.room.testing)
}

// ── Play Console upload automation (Gradle Play Publisher) ──
// Enabled only when the service-account key is present (app/play-service-account.json,
// gitignored — see docs/AUTOMATED_UPLOADS.md for how to create it). Without the key
// the plugin stays off so local builds are unaffected.
// Usage with the key in place:  ./gradlew publishReleaseBundle
// GPP defaults to the "internal" track — the internal-testing channel.
val playServiceAccountFile = rootProject.file("app/play-service-account.json")
if (playServiceAccountFile.exists()) {
    apply(plugin = "com.github.triplet.play")
    configure<com.github.triplet.gradle.play.PlayPublisherExtension> {
        serviceAccountCredentials.set(playServiceAccountFile)
        // Release notes live in app/src/main/play/release-notes/<lang>/<track>.txt
    }
}
