import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // com.android.test ships with the AGP artifact already on the build classpath,
    // so it is applied by id without a version (avoids classpath compatibility checks).
    id("com.android.test")
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.pdfallrounder.app.benchmark"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The module under test — benchmarks and baseline-profile generation run against :app
    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(26)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":app"))
    implementation(libs.androidx.benchmark.macro)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.runner)
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
