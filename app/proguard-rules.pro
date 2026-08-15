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

# ── Google Play Billing Library 9.x ──
# Billing ships its own consumer rules; the app's BillingManager uses the API
# directly (no reflection), so keep only what is referenced. The keep below is
# a safety net for the compliance-critical flow.
-keep class com.android.billingclient.api.** { *; }
-dontwarn com.android.billingclient.api.**

# ── Google Play In-App Review ──
-keep class com.google.android.play.core.review.** { *; }
-dontwarn com.google.android.play.core.review.**

# ── Kotlin Coroutines ──
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# ── Compose, Lifecycle, ML Kit ──
# All three ship their own consumer rules and are safe under R8 full mode;
# blanket -keep ... { *; } rules were removed here because they defeat R8's
# shrinking (they were the main source of the oversized proguard.map).
-dontwarn androidx.compose.**
-dontwarn androidx.lifecycle.**
-dontwarn com.google.mlkit.**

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
