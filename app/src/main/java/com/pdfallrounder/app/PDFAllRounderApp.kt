package com.pdfallrounder.app

import android.app.Application
import androidx.profileinstaller.ProfileVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import com.pdfallrounder.app.data.local.db.PDFDatabase

import com.pdfallrounder.app.native.NativeLibLoader

class PDFAllRounderApp : Application() {

    /** Lazy-initialized Room database — single instance for the process. */
    val database: PDFDatabase by lazy { PDFDatabase.getInstance(this) }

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
        lateinit var instance: PDFAllRounderApp
            private set

        /** True once [instance] has been assigned by [onCreate]. */
        val isReady: Boolean
            get() = ::instance.isInitialized
    }
}
