package com.pdfallrounder.app.core.nativebridge

import android.util.Log

object NativeLibLoader {
    private var isLoaded = false

    /**
     * Loads each native library independently so a missing optional library
     * (e.g. smart_cropper on ABIs it was not built for) never cascades and
     * prevents the core OpenCV / PDFium bridge from loading.
     *
     * [isLoaded] is only set once the critical PDFium bridge has loaded, so a
     * subsequent call can retry if the bridge was missing on first attempt.
     */
    fun load() {
        if (isLoaded) return
        // Load OpenCV (shipped by the org.opencv Gradle dependency for all ABIs)
        loadSafely("opencv_java4", "OpenCV")
        // Load PDFium bridge (critical)
        val bridgeLoaded = loadSafely("pdf_all_rounder_native", "PDFBridge")
        if (bridgeLoaded) isLoaded = true
    }

    private fun loadSafely(name: String, label: String): Boolean {
        return try {
            System.loadLibrary(name)
            Log.i("NativeLibLoader", "$label loaded successfully")
            true
        } catch (e: UnsatisfiedLinkError) {
            Log.w("NativeLibLoader", "$label not available on this device: ${e.message}")
            false
        } catch (e: Exception) {
            Log.e("NativeLibLoader", "Failed to load $label: ${e.message}")
            false
        }
    }
}
