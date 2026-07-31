package com.pdfallrounder.app

import android.app.Application
import com.pdfallrounder.app.data.local.db.PDFDatabase

class PDFAllRounderApp : Application() {

    /** Lazy-initialized Room database — single instance for the process. */
    val database: PDFDatabase by lazy { PDFDatabase.getInstance(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // PDFium library initialisation — once per process
        com.pdfallrounder.app.native.PDFBridge.nativeInit()
    }

    companion object {
        lateinit var instance: PDFAllRounderApp
            private set
    }
}
