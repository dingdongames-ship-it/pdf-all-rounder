package com.pdfallrounder.app.presentation.ui.tools

import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_CENTER("Top Center"),
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left")
}

private enum class PageNumberFormat(val label: String) {
    NUMBER_ONLY("1"),
    PAGE_PREFIX("Page 1"),
    OF_TOTAL("1 / N"),
    PAGE_OF_TOTAL("Page 1 of N")
}

/**
 * Stamps configurable page numbers onto a PDF document using PdfBox-Android.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPageNumbersScreen(
    onBack: () -> Unit,
    onPdfSaved: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var fileName by remember { mutableStateOf("") }
    var totalPages by remember { mutableIntStateOf(0) }
    var selectedPosition by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var selectedFormat by remember { mutableStateOf(PageNumberFormat.NUMBER_ONLY) }
    var fontSize by remember { mutableFloatStateOf(12f) }
    var startPageText by remember { mutableStateOf("1") }

    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var resultPath by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        resultPath = null
        statusMessage = ""
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = File(context.cacheDir, "pagenum_in_${System.currentTimeMillis()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                    PDDocument.load(tmp).use { doc -> tmp to doc.numberOfPages }
                }
            }
            loaded.onSuccess { (file, count) ->
                sourceFile = file
                totalPages = count
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: file.name
            }.onFailure { err ->
                statusMessage = "Failed to open PDF: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Add Page Numbers", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (resultPath != null) {
                        IconButton(onClick = {
                            val file = File(resultPath!!)
                            val shareUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Share PDF"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Share")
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                onClick = { if (!isProcessing) launcher.launch("application/pdf") },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (fileName.isNotEmpty()) fileName else "Select a PDF file",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = if (totalPages > 0) "$totalPages pages" else "Tap to choose a PDF",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (sourceFile != null) {
                Text("Position", fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PageNumberPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = selectedPosition == pos,
                            onClick = { selectedPosition = pos },
                            label = { Text(pos.label) }
                        )
                    }
                }

                Text("Format", fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PageNumberFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = startPageText,
                        onValueChange = { v -> startPageText = v.filter { it.isDigit() } },
                        label = { Text("Start page") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Column(modifier = Modifier.weight(1.5f)) {
                        Text("Font size: ${fontSize.toInt()} pt", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = fontSize,
                            onValueChange = { fontSize = it },
                            valueRange = 8f..22f
                        )
                    }
                }

                Button(
                    onClick = {
                        val src = sourceFile ?: return@Button
                        isProcessing = true
                        statusMessage = ""
                        val startPage = (startPageText.toIntOrNull() ?: 1).coerceIn(1, totalPages.coerceAtLeast(1))
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    val outDir = File(
                                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                                        "PDFAllRounder"
                                    ).apply { mkdirs() }
                                    val outFile = File(outDir, "numbered_${System.currentTimeMillis()}.pdf")
                                    PDDocument.load(src).use { doc ->
                                        val count = doc.numberOfPages
                                        val font = PDType1Font.HELVETICA
                                        val margin = 28f
                                        for (idx in (startPage - 1) until count) {
                                            val page = doc.getPage(idx)
                                            val box = page.mediaBox
                                            val pageNum = idx + 1
                                            val label = when (selectedFormat) {
                                                PageNumberFormat.NUMBER_ONLY -> "$pageNum"
                                                PageNumberFormat.PAGE_PREFIX -> "Page $pageNum"
                                                PageNumberFormat.OF_TOTAL -> "$pageNum / $count"
                                                PageNumberFormat.PAGE_OF_TOTAL -> "Page $pageNum of $count"
                                            }
                                            val textWidth = font.getStringWidth(label) / 1000f * fontSize
                                            val x = when (selectedPosition) {
                                                PageNumberPosition.BOTTOM_LEFT, PageNumberPosition.TOP_LEFT -> box.lowerLeftX + margin
                                                PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER -> box.lowerLeftX + (box.width - textWidth) / 2f
                                                PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT -> box.upperRightX - margin - textWidth
                                            }
                                            val y = when (selectedPosition) {
                                                PageNumberPosition.BOTTOM_LEFT, PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.BOTTOM_RIGHT ->
                                                    box.lowerLeftY + margin
                                                PageNumberPosition.TOP_LEFT, PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT ->
                                                    box.upperRightY - margin - fontSize
                                            }
                                            PDPageContentStream(
                                                doc,
                                                page,
                                                PDPageContentStream.AppendMode.APPEND,
                                                true,
                                                true
                                            ).use { cs ->
                                                cs.beginText()
                                                cs.setFont(font, fontSize)
                                                cs.setNonStrokingColor(0.15f, 0.15f, 0.15f)
                                                cs.newLineAtOffset(x, y)
                                                cs.showText(label)
                                                cs.endText()
                                            }
                                        }
                                        doc.save(outFile)
                                    }
                                    outFile.absolutePath
                                }
                            }
                            isProcessing = false
                            saved.onSuccess { path ->
                                resultPath = path
                                statusMessage = "Saved numbered PDF to:\n$path"
                                onPdfSaved(path)
                            }.onFailure { err ->
                                statusMessage = "Failed: ${err.localizedMessage ?: "Unknown error"}"
                            }
                        }
                    },
                    enabled = !isProcessing,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Icon(Icons.Default.FormatListNumbered, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Apply Page Numbers")
                }
            }

            if (statusMessage.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (resultPath != null) Color(0xFF1B5E20).copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (resultPath != null) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (resultPath != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}
