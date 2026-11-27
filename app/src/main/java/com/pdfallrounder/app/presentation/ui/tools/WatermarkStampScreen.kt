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
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.CheckCircle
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
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val STAMP_PRESETS = listOf(
    "APPROVED",
    "CONFIDENTIAL",
    "DRAFT",
    "URGENT",
    "FINAL",
    "COPY",
    "VOID",
    "VERIFIED"
)

private enum class StampColor(val label: String, val r: Float, val g: Float, val b: Float) {
    RED("Red", 0.80f, 0.12f, 0.12f),
    BLUE("Blue", 0.10f, 0.35f, 0.78f),
    GREEN("Green", 0.12f, 0.55f, 0.25f),
    GRAY("Gray", 0.35f, 0.35f, 0.38f)
}

/**
 * Applies a rubber stamp or text watermark across all pages of a PDF using PdfBox-Android.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WatermarkStampScreen(
    onBack: () -> Unit,
    onPdfSaved: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var fileName by remember { mutableStateOf("") }
    var totalPages by remember { mutableIntStateOf(0) }
    var stampText by remember { mutableStateOf("CONFIDENTIAL") }
    var selectedColor by remember { mutableStateOf(StampColor.RED) }
    var opacity by remember { mutableFloatStateOf(0.28f) }
    var angleDegrees by remember { mutableFloatStateOf(45f) }
    var fontSize by remember { mutableFloatStateOf(44f) }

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
                    val tmp = File(context.cacheDir, "stamp_in_${System.currentTimeMillis()}.pdf")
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
                title = { Text("Watermark & Stamp", fontWeight = FontWeight.Bold) },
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
                Text("Rubber Stamp Presets", fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STAMP_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = stampText == preset,
                            onClick = { stampText = preset },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = stampText,
                    onValueChange = { stampText = it },
                    label = { Text("Watermark / Stamp Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Color", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StampColor.entries.forEach { c ->
                        FilterChip(
                            selected = selectedColor == c,
                            onClick = { selectedColor = c },
                            label = { Text(c.label) }
                        )
                    }
                }

                Column {
                    Text("Opacity: ${(opacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                    Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..0.85f)
                    Text("Font Size: ${fontSize.toInt()} pt", style = MaterialTheme.typography.bodySmall)
                    Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 20f..72f)
                    Text("Angle: ${angleDegrees.toInt()}°", style = MaterialTheme.typography.bodySmall)
                    Slider(value = angleDegrees, onValueChange = { angleDegrees = it }, valueRange = -60f..60f)
                }

                Button(
                    onClick = {
                        val src = sourceFile ?: return@Button
                        val label = stampText.trim()
                        if (label.isEmpty()) {
                            statusMessage = "Please enter watermark text."
                            return@Button
                        }
                        isProcessing = true
                        statusMessage = ""
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    val outDir = File(
                                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                                        "PDFAllRounder"
                                    ).apply { mkdirs() }
                                    val outFile = File(outDir, "stamped_${System.currentTimeMillis()}.pdf")
                                    PDDocument.load(src).use { doc ->
                                        val font = PDType1Font.HELVETICA_BOLD
                                        val extGState = PDExtendedGraphicsState().apply {
                                            nonStrokingAlphaConstant = opacity
                                        }
                                        val textWidth = font.getStringWidth(label) / 1000f * fontSize
                                        val rad = Math.toRadians(angleDegrees.toDouble())
                                        for (page in doc.pages) {
                                            val box = page.mediaBox
                                            val cx = box.lowerLeftX + box.width / 2f
                                            val cy = box.lowerLeftY + box.height / 2f
                                            PDPageContentStream(
                                                doc,
                                                page,
                                                PDPageContentStream.AppendMode.APPEND,
                                                true,
                                                true
                                            ).use { cs ->
                                                cs.setGraphicsStateParameters(extGState)
                                                cs.beginText()
                                                cs.setFont(font, fontSize)
                                                cs.setNonStrokingColor(selectedColor.r, selectedColor.g, selectedColor.b)
                                                val rot = Matrix.getRotateInstance(rad, cx, cy)
                                                rot.concatenate(Matrix.getTranslateInstance(-textWidth / 2f, -fontSize / 3f))
                                                cs.setTextMatrix(rot)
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
                                statusMessage = "Saved stamped PDF to:\n$path"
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
                        Icon(Icons.Default.Approval, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Apply Stamp / Watermark")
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
