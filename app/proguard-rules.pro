# ── R8 Full Mode ──
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable

# ── Mapping output (crash deobfuscation) ──
# AGP already emits app/build/outputs/mapping/release/mapping.txt for
# minified variants — upload that file with each release AAB so Play Console /
# Crashlytics can de-obfuscate release stack traces. (No -printmapping rule
# needed; it would only write a stray file.)

# ── JNI / Native (PDFium bridge) ──
-keep class com.pdfallrounder.app.native.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# ── Room (SQLite) ──
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-dontwarn androidx.room.**

# ── ML Kit ──
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# ── ONNX Runtime ──
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# ── Kotlin Coroutines ──
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# ── Compose ──
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# ── Lifecycle ──
-keep class androidx.lifecycle.** { *; }

# ── Model / Data classes used by Gson or serialization ──
-keep class com.pdfallrounder.app.domain.model.** { *; }
-keep class com.pdfallrounder.app.data.** { *; }

# ── Keep ViewModel constructors ──
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# ── Strip logging in release ──
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
