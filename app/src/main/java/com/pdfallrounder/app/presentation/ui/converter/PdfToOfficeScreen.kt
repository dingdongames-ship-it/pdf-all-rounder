package com.pdfallrounder.app.presentation.ui.converter

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToOfficeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var extractedText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var isDone by remember { mutableStateOf(false) }

    var docHandle by remember { mutableLongStateOf(0L) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUri = uri
        isDone = false
        extractedText = ""
        statusMessage = ""
        // Close previous doc
        if (docHandle != 0L) {
            NativePdfBridge.nativeCloseDocument(docHandle)
            docHandle = 0L
        }
        scope.launch {
            val path = uri?.let {
                val tmpFile = File(context.cacheDir, "office_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(it)?.use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmpFile.exists() && tmpFile.length() > 0) tmpFile.absolutePath else null
            }
            if (path != null) {
                withContext(Dispatchers.IO) {
                    val h = NativePdfBridge.nativeOpenDocument(path)
                    if (h != 0L) {
                        docHandle = h
                        pageCount = NativePdfBridge.nativeGetPageCount(h)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (docHandle != 0L) NativePdfBridge.nativeCloseDocument(docHandle)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PDF to Text", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (extractedText.isNotBlank()) {
                        IconButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, extractedText)
                                putExtra(Intent.EXTRA_SUBJECT, "Extracted PDF text")
                            }
                            context.startActivity(Intent.createChooser(share, "Share text"))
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
                        text = if (selectedUri == null) "Select PDF File" else "File selected ($pageCount pages)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (selectedUri != null && pageCount > 0) {
                Spacer(Modifier.height(16.dp))

                if (isProcessing) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                }

                if (isDone && extractedText.isNotBlank()) {
                    val words = extractedText.split("\\s+".toRegex()).filter { it.isNotBlank() }.size
                    val chars = extractedText.length
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            Column {
                                Text("$chars", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Characters", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                            Column {
                                Text("$words", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Words", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                            Column {
                                Text("$pageCount", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Pages", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                        }
                    }

                    // Text preview
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFF5F5F5)
                    ) {
                        Text(
                            text = extractedText.take(5000) + if (extractedText.length > 5000) "\n\n…(truncated)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                } else if (!isDone) {
                    Spacer(Modifier.weight(1f))
                }

                if (!isDone) {
                    Spacer(Modifier.weight(1f))
                }

                // Extract button
                Button(
                    onClick = {
                        scope.launch {
                            isProcessing = true
                            isDone = false
                            val sb = StringBuilder()
                            withContext(Dispatchers.IO) {
                                for (i in 0 until pageCount) {
                                    progress = i.toFloat() / pageCount
                                    withContext(Dispatchers.Main) {
                                        statusMessage = "Extracting page ${i + 1} of $pageCount…"
                                    }
                                    val tp = NativePdfBridge.nativeLoadTextPage(docHandle, i)
                                    if (tp != 0L) {
                                        val text = NativePdfBridge.nativeGetPageText(tp)
                                        NativePdfBridge.nativeCloseTextPage(tp)
                                        if (text.isNotBlank()) {
                                            if (sb.isNotEmpty()) sb.append("\n\n--- Page ${i + 1} ---\n\n")
                                            sb.append(text)
                                        }
                                    }
                                }
                            }
                            extractedText = sb.toString()
                            if (extractedText.isBlank()) {
                                statusMessage = "No text found — this PDF may be image-based"
                            } else {
                                statusMessage = "Extraction complete"
                            }
                            progress = 1f
                            isProcessing = false
                            isDone = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    enabled = selectedUri != null && pageCount > 0 && !isProcessing,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Icon(Icons.Default.Description, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Extract Text", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
