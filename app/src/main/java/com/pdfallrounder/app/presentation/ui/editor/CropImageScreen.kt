package com.pdfallrounder.app.presentation.ui.editor

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.R

/**
 * Launches Android's built-in crop activity for an image URI.
 * Returns the cropped image URI via [onCropped] callback.
 */
object CropImageHelper {

    fun createCropIntent(uri: Uri, outputX: Int = 1024, outputY: Int = 1024): android.content.Intent {
        return android.content.Intent("com.android.camera.action.CROP").apply {
            setDataAndType(uri, "image/*")
            putExtra("crop", "true")
            putExtra("scale", true)
            putExtra("scaleUpIfNeeded", true)
            putExtra("outputX", outputX)
            putExtra("outputY", outputY)
            putExtra("return-data", true)
        }
    }

    /**
     * Check if the device has a crop activity available.
     */
    fun hasCropActivity(context: Context): Boolean {
        val intent = createCropIntent(Uri.EMPTY)
        return intent.resolveActivity(context.packageManager) != null
    }
}
