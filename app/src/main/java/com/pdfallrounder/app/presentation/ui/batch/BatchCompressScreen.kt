package com.pdfallrounder.app.presentation.ui.batch

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.data.repository.DocumentRepositoryImpl
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchCompressScreen(
    onBack: () -> Unit,
    onCompressComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember {
        DocumentRepositoryImpl(PDFAllRounderApp.instance.database.pdfDao())
    }

    val documents by repo.allDocumentsFlow.collectAsState(initial = emptyList())
    val selectedIds = remember { mutableStateOf(setOf<Long>()) }
    var isProcessing by remember { mutableStateOf(false) }
    var compressionLevel by remember { mutableIntStateOf(1) } // 0=low, 1=medium, 2=high
    val levels = listOf("Low", "Medium", "High")
    val dpis = listOf(200, 150, 100)
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var processedCount by remember { mutableIntStateOf(0) }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Batch Compress", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    Text(
                        "${selectedIds.value.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(end = 16.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            )
        },
        floatingActionButton = {
            if (selectedIds.value.size >= 1 && !isProcessing) {
                FloatingActionButton(
                    onClick = {
                        isProcessing = true
                        processedCount = 0
                        val selected = documents.filter { it.id in selectedIds.value }
                        val dpi = dpis[compressionLevel]
                        scope.launch {
                            for ((idx, doc) in selected.withIndex()) {
                                progress = idx.toFloat() / selected.size
                                statusMessage = "Compressing ${idx + 1} of ${selected.size}: ${doc.fileName}"
                                val renderer = PDFRenderer()
                                try {
                                    val outputPath = File(
                                        context.cacheDir,
                                        "batch_compressed_${doc.id}_${System.currentTimeMillis()}.pdf"
                                    ).absolutePath
                                    val openResult = renderer.open(doc.path)
                                    if (openResult.isSuccess) {
                                        val pageCount = renderer.pageCount
                                        val docHandle = NativePdfBridge.nativeCreateEmptyDocument()
                                        if (docHandle != 0L) {
                                            var allOk = true
                                            for (i in 0 until pageCount) {
                                                val bitmap = withContext(Dispatchers.IO) {
                                                    renderer.renderPage(i, dpi * 827 / 300, dpi * 1169 / 300)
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
                                                    if (!NativePdfBridge.nativeAddPageFromImage(docHandle, w, h, pixels)) {
                                                        allOk = false
                                                    }
                                                }
                                            }
                                            // nativeSaveNewDocument closes docHandle internally
                                            if (NativePdfBridge.nativeSaveNewDocument(docHandle, outputPath) && allOk) {
                                                processedCount++
                                            }
                                            // Don't call renderer.close() after nativeSaveNewDocument —
                                            // the doc handle is already closed by the native save.
                                        }
                                    }
                                    renderer.close()
                                } catch (e: Exception) {
                                    android.util.Log.e("BatchCompress", "Error compressing ${doc.fileName}", e)
                                }
                            }
                            progress = 1f
                            statusMessage = "Done! Compressed $processedCount of ${selected.size} files"
                            isProcessing = false
                            if (processedCount > 0) {
                                onCompressComplete()
                            }
                        }
                    },
                    containerColor = Color(0xFF9C27B0)
                ) {
                    Icon(Icons.Default.Compress, "Compress", tint = Color.White)
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            if (isProcessing) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }

            if (!isProcessing) {
                // Compression level selector
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Compression Level", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when (compressionLevel) {
                                0 -> "Best quality, larger file size"
                                1 -> "Balanced size and quality"
                                else -> "Smallest file size, moderate quality loss"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                }
            }

            if (documents.isEmpty() && !isProcessing) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No documents found", color = Color.Gray)
                }
            } else {
                LazyColumn {
                    items(documents, key = { it.id }) { doc ->
                        val isSelected = doc.id in selectedIds.value
                        ListItem(
                            headlineContent = { Text(doc.fileName) },
                            supportingContent = {
                                Text(formatBytes(doc.fileSizeBytes))
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = {
                                        if (isSelected) selectedIds.value = selectedIds.value - doc.id
                                        else selectedIds.value = selectedIds.value + doc.id
                                    }
                                )
                            },
                            trailingContent = {
                                Icon(
                                    if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    null,
                                    tint = if (isSelected) Color(0xFF9C27B0) else Color.Gray
                                )
                            },
                            modifier = Modifier.clickable {
                                if (isSelected) selectedIds.value = selectedIds.value - doc.id
                                else selectedIds.value = selectedIds.value + doc.id
                            }
                        )
                    }
                }
            }
        }
    }
}
