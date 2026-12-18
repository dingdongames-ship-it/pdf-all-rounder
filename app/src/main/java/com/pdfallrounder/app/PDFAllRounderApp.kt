package com.pdfallrounder.app

import android.app.Application
import android.util.Log
import com.pdfallrounder.app.data.local.db.PDFDatabase
import com.pdfallrounder.app.core.nativebridge.NativeLibLoader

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
        // Helper processes (the ':regex' worker) must not start ads, consent, native libraries or cleanup.
        if (!ProcessNames.isMain(ProcessNames.current(this), packageName)) return
        instance = this
        // Staged inputs and scratch files a killed process left behind; off the main thread.
        val startedAt = System.currentTimeMillis()
        Thread({
            try { com.pdfallrounder.app.data.tools.ToolCacheCleaner.clean(cacheDir, startedAt) } catch (_: Exception) {}
        }, "tool-cache-cleaner").start()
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
