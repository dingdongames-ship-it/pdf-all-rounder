package com.pdfallrounder.app

import android.app.Application
import android.util.Log
import com.pdfallrounder.app.data.local.db.PDFDatabase
import com.pdfallrounder.app.core.nativebridge.NativeLibLoader
import com.pdfallrounder.app.presentation.security.SecurityGuard

/**
 * Main application class for the PDF All Rounder app.
 *
 * This class is responsible for global initializations that occur once per process life cycle,
 * such as loading native libraries, initializing the PDFium bridge, and setting up AdMob.
 */
class PDFAllRounderApp : Application() {

    /** Lazy-initialized Room database — single instance for the process. */
    val database: PDFDatabase by lazy { PDFDatabase.getInstance(this) }

    /**
     * Called when the application is starting, before any activity, service,
     * or receiver objects (excluding content providers) have been created.
     * 
     * Performs one-time initializations for native libraries, PDFium bridge, and Mobile Ads.
     */
    override fun onCreate() {
        super.onCreate()
        instance = this
        // PdfBox-Android (Apache-2.0) needs its bundled resources registered once.
        try { com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext) } catch (_: Throwable) {}

        // Debug-only hardening: catch accidental disk/network on the main
        // thread and unclosed resources. penaltyLog (not penaltyDeath) so the
        // app keeps running while violations surface in logcat during QA.
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build()
            )
            android.os.StrictMode.setVmPolicy(
                android.os.StrictMode.VmPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build()
            )
        }
        
        // ── Security hardening ──
        // Run all security checks early so the result is available to any
        // component that needs it (security gate, crash analytics context).
        if (!isRobolectric) {
            val securityStatus = SecurityGuard.checkAll()
            if (!BuildConfig.DEBUG && securityStatus.isCompromised) {
                // In production: log the compromise for crash analytics
                // and optionally block sensitive operations.
                Log.w("PDFAllRounder", "Security compromise detected: " +
                    "rooted=${securityStatus.isRooted}, " +
                    "emulator=${securityStatus.isEmulator}, " +
                    "debuggable=${securityStatus.isDebuggable}, " +
                    "tampered=${securityStatus.isTampered}, " +
                    "hookFramework=${securityStatus.hasHookFramework}")
            }
        }

        // Load all native libraries (OpenCV, PDFium bridge)
        if (!isRobolectric) {
            NativeLibLoader.load()
            
            // PDFium library initialisation — once per process
            com.pdfallrounder.app.core.nativebridge.NativePdfBridge.nativeInitLibrary()
        }
    }

    companion object {
        /**
         * Global instance of the [PDFAllRounderApp].
         * 
         * Accessing this property before [onCreate] will result in an [UninitializedPropertyAccessException].
         */
        lateinit var instance: PDFAllRounderApp
            private set

        /** True once [instance] has been assigned by [onCreate]. */
        val isReady: Boolean
            get() = ::instance.isInitialized

        /** True if running under Robolectric unit tests. */
        val isRobolectric: Boolean
            get() = android.os.Build.FINGERPRINT == "robolectric" || android.os.Build.DEVICE == "robolectric"
    }
}
