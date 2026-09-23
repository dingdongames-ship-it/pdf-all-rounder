package com.pdfallrounder.app.presentation.ui.converter

import android.content.Intent
import android.net.Uri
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
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfCompressScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var originalSize by remember { mutableLongStateOf(0L) }
    var pageCount by remember { mutableIntStateOf(0) }
    var compressionLevel by remember { mutableIntStateOf(1) } // 0=low, 1=medium, 2=high
    val levels = listOf("Low", "Medium", "High")
    val dpis = listOf(200, 150, 100) // DPI per level

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var resultPath by remember { mutableStateOf<String?>(null) }
    var compressedSize by remember { mutableLongStateOf(0L) }

    val renderer = remember { PDFRenderer() }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUri = uri
        resultPath = null
        compressedSize = 0L
        statusMessage = ""
        scope.launch {
            val path = uri?.let {
                val tmpFile = File(context.cacheDir, "compress_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(it)?.use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmpFile.exists() && tmpFile.length() > 0) tmpFile.absolutePath else null
            }
            if (path != null) {
                originalSize = File(path).length()
                renderer.open(path).onSuccess {
                    pageCount = renderer.pageCount
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { scope.launch { renderer.close() } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compress PDF", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (resultPath != null) {
                        IconButton(onClick = {
                            val uri = Uri.fromFile(File(resultPath!!))
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Share PDF"))
                        }) {
                            Icon(Icons.Default.Share, "Share")
                        }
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
                        text = if (selectedUri == null) "Select PDF File"
                        else "Selected • ${formatBytes(originalSize)} • $pageCount pages",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (selectedUri != null && pageCount > 0) {
                Spacer(Modifier.height(24.dp))

                // Compression level
                Text("Compression Level", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    levels.forEachIndexed { index, label ->
                        FilterChip(
                            selected = compressionLevel == index,
                            onClick = { compressionLevel = index },
                            label = { Text(label) },
                            leadingIcon = if (compressionLevel == index) {{
                                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                            }} else null
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = when (compressionLevel) {
                        0 -> "Smallest file size, moderate quality loss"
                        1 -> "Balanced size and quality"
                        else -> "Best quality, larger file size"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )

                Spacer(Modifier.weight(1f))

                // Result display
                if (resultPath != null && compressedSize > 0) {
                    val saved = originalSize - compressedSize
                    val pct = if (originalSize > 0) (saved * 100 / originalSize) else 0
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        color = Color(0xFFE8F5E9),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF4CAF50))
                                Spacer(Modifier.width(8.dp))
                                Text("Compression complete!", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Original: ${formatBytes(originalSize)}", style = MaterialTheme.typography.bodySmall)
                            Text("Compressed: ${formatBytes(compressedSize)}", style = MaterialTheme.typography.bodySmall)
                            Text("Saved: ${formatBytes(saved)} ($pct%)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                        }
                    }
                }

                if (isProcessing) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                }

                // Compress button
                Button(
                    onClick = {
                        scope.launch {
                            isProcessing = true
                            resultPath = null
                            val dpi = dpis[compressionLevel]
                            val outputPath = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.pdf").absolutePath
                            val docHandle = NativePdfBridge.nativeCreateEmptyDocument()
                            if (docHandle == 0L) {
                                statusMessage = "Failed to create document"
                                isProcessing = false
                                return@launch
                            }
                            var allOk = true
                            for (i in 0 until pageCount) {
                                progress = i.toFloat() / pageCount
                                statusMessage = "Compressing page ${i + 1} of $pageCount…"
                                val bitmap = withContext(Dispatchers.IO) {
                                    renderer.renderPage(i, dpi * 827 / 300, dpi * 1169 / 300) // A4 proportions
                                }
                                if (bitmap != null) {
                                    val w = bitmap.width
                                    val h = bitmap.height
                                    val pixels = ByteArray(w * h * 4)
                                    val buf = java.nio.ByteBuffer.allocate(w * h * 4)
                                    bitmap.copyPixelsToBuffer(buf)
                                    buf.rewind()
                                    buf.get(pixels)
                                    bitmap.recycle()
                                    val ok = NativePdfBridge.nativeAddPageFromImage(docHandle, w, h, pixels)
                                    if (!ok) allOk = false
                                }
                            }
                            progress = 1f
                            statusMessage = "Saving…"
                            val saved = NativePdfBridge.nativeSaveNewDocument(docHandle, outputPath)
                            if (saved && allOk) {
                                compressedSize = File(outputPath).length()
                                resultPath = outputPath
                                statusMessage = "Done!"
                            } else {
                                statusMessage = "Compression failed"
                            }
                            isProcessing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    enabled = selectedUri != null && pageCount > 0 && !isProcessing && resultPath == null,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9C27B0))
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.Compress, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Compress PDF", fontWeight = FontWeight.Bold)
                    }
                }

                // Re-compress button
                if (resultPath != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        resultPath = null
                        compressedSize = 0L
                    }) {
                        Text("Compress again")
                    }
                }
            }
        }
    }
}
