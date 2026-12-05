package com.pdfallrounder.app.presentation.ui.converter

import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToImageScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var isPng by remember { mutableStateOf(false) }
    var quality by remember { mutableFloatStateOf(85f) }
    var exportAll by remember { mutableStateOf(true) }
    var pageRangeText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var isDone by remember { mutableStateOf(false) }

    val renderer = remember { PDFRenderer() }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUri = uri
        isDone = false
        statusMessage = ""
        scope.launch {
            val path = uri?.let {
                val tmpFile = File(context.cacheDir, "img_export_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(it)?.use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmpFile.exists() && tmpFile.length() > 0) tmpFile.absolutePath else null
            }
            if (path != null) {
                renderer.open(path).onSuccess {
                    pageCount = renderer.pageCount
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { scope.launch { renderer.close() } }
    }

    fun parsePageRange(range: String, total: Int): List<Int> {
        if (range.isBlank()) return (0 until total).toList()
        val pages = mutableSetOf<Int>()
        range.split(",").forEach { part ->
            val trimmed = part.trim()
            if (trimmed.contains("-")) {
                val (start, end) = trimmed.split("-").map { it.trim().toIntOrNull() ?: 0 }
                (start.coerceAtLeast(1)..end.coerceAtMost(total)).forEach { pages.add(it - 1) }
            } else {
                val p = trimmed.toIntOrNull() ?: 0
                if (p in 1..total) pages.add(p - 1)
            }
        }
        return pages.sorted()
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF to Image", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // File picker
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                onClick = { launcher.launch("application/pdf") }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selectedUri == null) Icons.Default.PictureAsPdf else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (selectedUri == null) Color.Gray else Color(0xFF4CAF50)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (selectedUri == null) "Select PDF File" else "File selected ($pageCount pages)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (selectedUri != null && pageCount > 0) {
                Spacer(Modifier.height(24.dp))

                // Format toggle
                Text("Format", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = !isPng,
                        onClick = { isPng = false },
                        label = { Text("JPG") },
                        leadingIcon = if (!isPng) {{ Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp)) }} else null
                    )
                    FilterChip(
                        selected = isPng,
                        onClick = { isPng = true },
                        label = { Text("PNG") },
                        leadingIcon = if (isPng) {{ Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp)) }} else null
                    )
                }

                if (!isPng) {
                    Spacer(Modifier.height(16.dp))
                    // Quality slider for JPG
                    Text("Quality: ${quality.toInt()}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Slider(
                        value = quality,
                        onValueChange = { quality = it },
                        valueRange = 10f..100f,
                        steps = 8
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Page range
                Text("Pages", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = exportAll,
                        onClick = { exportAll = true },
                        label = { Text("All ($pageCount)") }
                    )
                    FilterChip(
                        selected = !exportAll,
                        onClick = { exportAll = false },
                        label = { Text("Custom") }
                    )
                }
                if (!exportAll) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pageRangeText,
                        onValueChange = { pageRangeText = it },
                        label = { Text("Page range") },
                        placeholder = { Text("e.g. 1-5, 8, 10-12") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                // Progress
                if (isProcessing) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                }

                if (isDone) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        color = Color(0xFFE8F5E9),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50))
                            Spacer(Modifier.width(8.dp))
                            Text(statusMessage, color = Color(0xFF2E7D32))
                        }
                    }
                }

                // Export button
                Button(
                    onClick = {
                        scope.launch {
                            isProcessing = true
                            isDone = false
                            val pagesToExport = if (exportAll) {
                                (0 until pageCount).toList()
                            } else {
                                parsePageRange(pageRangeText, pageCount)
                            }
                            if (pagesToExport.isEmpty()) {
                                statusMessage = "No valid pages in range"
                                isProcessing = false
                                return@launch
                            }
                            val ext = if (isPng) "png" else "jpg"
                            var savedCount = 0
                            for ((idx, pageIdx) in pagesToExport.withIndex()) {
                                progress = (idx.toFloat() / pagesToExport.size)
                                statusMessage = "Exporting page ${idx + 1} of ${pagesToExport.size}…"
                                val bitmap = withContext(Dispatchers.IO) {
                                    renderer.renderPage(pageIdx, 2480, 3508) // A4 at 300 DPI
                                }
                                if (bitmap != null) {
                                    val saved = withContext(Dispatchers.IO) {
                                        saveBitmapToGallery(context, bitmap, "PDFPage_${pageIdx + 1}_${
                                            java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
                                        }.$ext", ext, quality.toInt())
                                    }
                                    bitmap.recycle()
                                    if (saved) savedCount++
                                }
                            }
                            progress = 1f
                            statusMessage = "Saved $savedCount image(s) to gallery"
                            isProcessing = false
                            isDone = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    enabled = selectedUri != null && pageCount > 0 && !isProcessing,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2196F3))
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.Image, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export ${if (exportAll) pageCount else "selected"} page(s)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private suspend fun saveBitmapToGallery(
    context: android.content.Context,
    bitmap: Bitmap,
    fileName: String,
    format: String,
    quality: Int
): Boolean = withContext(Dispatchers.IO) {
    try {
        val mimeType = if (format == "png") "image/png" else "image/jpeg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PDFAllRounder")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                if (format == "png") {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                }
            }
            true
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "PDFAllRounder")
            dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use { stream ->
                if (format == "png") {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
                }
            }
            // Notify gallery
            @Suppress("DEPRECATION")
            context.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, Uri.fromFile(file)))
            true
        }
    } catch (e: Exception) {
        android.util.Log.e("PdfToImage", "Save failed", e)
        false
    }
}
