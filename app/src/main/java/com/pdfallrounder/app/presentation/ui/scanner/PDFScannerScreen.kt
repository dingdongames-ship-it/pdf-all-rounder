package com.pdfallrounder.app.presentation.ui.scanner

import com.pdfallrounder.app.R

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.data.document.ScanFilter
import com.pdfallrounder.app.presentation.viewmodel.PDFScannerViewModel
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Capture a photo from the camera and return the bitmap via [onBitmap].
 * Runs on [executor] (typically [Executors.newSingleThreadExecutor]).
 */
private fun takePhoto(
    cameraController: LifecycleCameraController,
    executor: Executor,
    onBitmap: (Bitmap?) -> Unit
) {
    cameraController.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val bitmap = imageToBitmap(image)
            image.close()
            onBitmap(bitmap)
        }

        override fun onError(exception: ImageCaptureException) {
            android.util.Log.e("PDFScannerScreen", "Capture failed", exception)
            onBitmap(null)
        }
    })
}

/**
 * Convert an [ImageProxy] to an Android [Bitmap], correcting for EXIF rotation.
 */
private fun imageToBitmap(image: ImageProxy): Bitmap? {
    val buffer = image.planes[0].buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    // Apply rotation if needed
    val rotation = image.imageInfo.rotationDegrees
    return if (rotation != 0) {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    } else {
        bitmap
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PDFScannerScreen(
    onBack: () -> Unit,
    onPdfCreated: (String) -> Unit,
    onChatWithAi: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PDFScannerViewModel = viewModel()
) {
    val capturedPages by viewModel.capturedPages.collectAsState()
    val ocrText by viewModel.latestOcrText.collectAsState()
    val isCapturing by viewModel.isCapturing.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val activeFilter by viewModel.activeFilter.collectAsState()
    val detectedCorners by viewModel.detectedCorners.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val cameraController = remember { LifecycleCameraController(context) }
    val imageExecutor = remember { Executors.newSingleThreadExecutor() }

    var useAiOcr by remember { mutableStateOf(false) }

    var pendingSavePath by remember { mutableStateOf<String?>(null) }
    var shouldChatAfterSave by remember { mutableStateOf(false) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }

    if (pendingCropBitmap != null) {
        InteractiveCropScreen(
            rawBitmap = pendingCropBitmap!!,
            initialCorners = detectedCorners,
            documentProcessor = viewModel.processor,
            onCropCompleted = { croppedBitmap, _ ->
                viewModel.addCroppedPage(croppedBitmap, ocrText)
                pendingCropBitmap = null
            },
            onRetake = {
                pendingCropBitmap?.let { if (!it.isRecycled) it.recycle() }
                pendingCropBitmap = null
            },
            modifier = modifier
        )
        return
    }


    // ── Camera permission handling ──
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    var shouldShowRationale by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) shouldShowRationale = true
    }

    // Request camera permission on first entry
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Bind camera controller only when permission is granted
    LaunchedEffect(lifecycleOwner, hasCameraPermission) {
        if (hasCameraPermission) {
            cameraController.bindToLifecycle(lifecycleOwner)
            cameraController.setImageAnalysisAnalyzer(imageExecutor) { proxy ->
                viewModel.analyzeFrame(proxy)
            }
        }
    }

    // Handle pending save
    LaunchedEffect(pendingSavePath) {
        pendingSavePath?.let { path ->
            val resultText = viewModel.saveAsPdfAndGetText(path)
            if (resultText != null) {
                if (shouldChatAfterSave) {
                    onChatWithAi(path, resultText)
                } else {
                    onPdfCreated(path)
                }
            }
            pendingSavePath = null
            shouldChatAfterSave = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.document_scanner)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (capturedPages.isNotEmpty()) {
                        IconButton(onClick = {
                            pendingSavePath = java.io.File(
                                context.cacheDir,
                                "scanned_${System.currentTimeMillis()}.pdf"
                            ).absolutePath
                        }) {
                            Icon(Icons.Default.Check, stringResource(R.string.save_pdf))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Camera viewfinder (or permission denied state)
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            controller = cameraController
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Live Scanner Overlay
                ScannerOverlay(corners = detectedCorners)

                // OCR text overlay
                if (ocrText.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(8.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0x88000000)
                    ) {
                        Text(
                            text = ocrText.take(200),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp),
                            maxLines = 3
                        )
                    }
                }

                if (statusMessage.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = statusMessage,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                FilledIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        takePhoto(cameraController, imageExecutor) { bitmap ->
                            if (bitmap != null) {
                                pendingCropBitmap = bitmap
                            }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                        .size(64.dp),
                    enabled = !isCapturing
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.CameraAlt, contentDescription = stringResource(R.string.capture), modifier = Modifier.size(32.dp))
                    }
                }
                } else {
                    // Permission denied — show rationale with retry
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Camera permission is required to scan documents",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Please grant camera access in Settings to use the scanner.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Grant Permission")
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            }
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Settings")
                        }
                    }
                }
            }

            // Enhancement filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScanFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setFilter(filter) 
                        },
                        label = { Text(filter.label) },
                        enabled = !isCapturing
                    )
                }
                
                Spacer(Modifier.weight(1f))
                
                IconButton(onClick = { 
                    useAiOcr = !useAiOcr 
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }) {
                    Icon(
                        Icons.Default.AutoAwesome, 
                        contentDescription = stringResource(R.string.ai_ocr),
                        tint = if (useAiOcr) MaterialTheme.colorScheme.primary else Color.Gray
                    )
                }
            }

            // Captured pages thumbnails
            if (capturedPages.isNotEmpty()) {
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${capturedPages.size} page(s) captured",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { viewModel.undoRemove() },
                                enabled = canUndo,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { viewModel.redoRemove() },
                                enabled = canRedo,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            itemsIndexed(capturedPages) { index, bitmap ->
                                Card(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clickable { viewModel.movePageToFront(index) },
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Box {
                                        Image(
                                            painter = BitmapPainter(bitmap.asImageBitmap()),
                                            contentDescription = stringResource(R.string.page_number, index + 1),
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = { viewModel.removePage(index) },
                                            modifier = Modifier.align(Alignment.TopEnd).size(20.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove),
                                                modifier = Modifier.size(14.dp), tint = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    shouldChatAfterSave = false
                                    pendingSavePath = java.io.File(
                                        context.cacheDir,
                                        "scanned_${System.currentTimeMillis()}.pdf"
                                    ).absolutePath
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.save_as_pdf_pages, capturedPages.size))
                            }

                            Button(
                                onClick = {
                                    shouldChatAfterSave = true
                                    pendingSavePath = java.io.File(
                                        context.cacheDir,
                                        "scanned_${System.currentTimeMillis()}.pdf"
                                    ).absolutePath
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary
                                )
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Save & Chat")
                            }
                        }
                    }
                }
            }
        }
    }
}
