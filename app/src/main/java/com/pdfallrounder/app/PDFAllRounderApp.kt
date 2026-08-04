package com.pdfallrounder.app

import android.app.Application
import androidx.profileinstaller.ProfileVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import com.pdfallrounder.app.data.local.db.PDFDatabase

import com.pdfallrounder.app.native.NativeLibLoader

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
        
        // Load all native libraries (OpenCV, PDFium bridge)
        NativeLibLoader.load()
        
        // PDFium library initialisation — once per process
        com.pdfallrounder.app.native.PDFBridge.nativeInit()
        // AdMob
        com.google.android.gms.ads.MobileAds.initialize(this)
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
    }
}
