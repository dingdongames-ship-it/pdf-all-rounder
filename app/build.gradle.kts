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

// Optional Gemini API key — read from local.properties or env, never committed.
// Used by the AI chat feature; when absent the assistant degrades to offline mode.
fun geminiApiKey(): String {
    val props = Properties()
    val localProps = rootProject.file("local.properties")
    if (localProps.exists()) {
        localProps.inputStream().use { props.load(it) }
    }
    return props.getProperty("GEMINI_API_KEY")
        ?: System.getenv("GEMINI_API_KEY")
        ?: ""
}

// JVM toolchain — JDK 26 (installed from the extracted OpenJDK 26 folder)
kotlin {
    jvmToolchain(26)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

android {
    namespace = "com.pdfallrounder.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pdfallrounder.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Gemini API key (optional, from local.properties / env). Empty in CI.
        buildConfigField("String", "GEMINI_API_KEY", "\"${geminiApiKey()}\"")
    }

    // Pin the installed NDK r26.1 — AGP 9.x defaults to NDK r28c which is
    // not installed on this machine (avoids an automatic ~600MB download).
    ndkVersion = "26.1.10909125"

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
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // ── Navigation ──
    implementation(libs.androidx.navigation.compose)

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

    // ── TFLite (CPU inference; the GPU delegate artifact is a stub that references a
    //    separate -api namespace and is not used — dropped to keep R8 + manifest clean) ──
    implementation(libs.tensorflow.lite)
    implementation(libs.tensorflow.lite.support.api)

    // ── Gemini AI ──
    implementation(libs.google.generative.ai)

    // ── iText ──
    implementation(libs.itext.pdf)

    // ── OpenCV (Manual integration often required, but using the lib for now) ──
    implementation(libs.opencv.android)
    implementation(libs.coil.compose)

    // ── ML Kit (Document scanning / OCR + on-device translation) ──
    implementation(libs.google.mlkit.text.recognition)
    implementation(libs.google.mlkit.translate)

    // ── Monetization (subscriptions + ads) ──
    implementation(libs.android.billing.ktx)
    implementation(libs.google.play.services.ads)
    implementation(libs.play.review.ktx)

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
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
