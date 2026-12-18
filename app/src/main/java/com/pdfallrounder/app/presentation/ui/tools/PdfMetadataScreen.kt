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
import androidx.compose.material.icons.filled.EditNote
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * View and edit PDF document metadata (Title, Author, Subject, Keywords, Creator, Producer)
 * using PdfBox-Android.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfMetadataScreen(
    onBack: () -> Unit,
    onPdfSaved: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceFile by remember { mutableStateOf<File?>(null) }
    var fileName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var creator by remember { mutableStateOf("") }
    var producer by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var resultPath by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        resultPath = null
        statusMessage = ""
        isLoading = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = File(context.cacheDir, "meta_in_${System.currentTimeMillis()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                    PDDocument.load(tmp).use { doc ->
                        val info = doc.documentInformation
                        listOf(
                            tmp.absolutePath,
                            info.title.orEmpty(),
                            info.author.orEmpty(),
                            info.subject.orEmpty(),
                            info.keywords.orEmpty(),
                            info.creator.orEmpty(),
                            info.producer.orEmpty()
                        )
                    }
                }
            }
            isLoading = false
            loaded.onSuccess { vals ->
                val f = File(vals[0])
                sourceFile = f
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: f.name
                title = vals[1]
                author = vals[2]
                subject = vals[3]
                keywords = vals[4]
                creator = vals[5]
                producer = vals[6]
            }.onFailure { err ->
                statusMessage = "Failed to read PDF metadata: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Edit PDF Metadata", fontWeight = FontWeight.Bold) },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                onClick = { if (!isLoading && !isSaving) launcher.launch("application/pdf") },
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
                            text = if (sourceFile != null) "Tap to choose another PDF" else "Read and update document properties",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (sourceFile != null) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = keywords,
                    onValueChange = { keywords = it },
                    label = { Text("Keywords") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = creator,
                    onValueChange = { creator = it },
                    label = { Text("Creator") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = producer,
                    onValueChange = { producer = it },
                    label = { Text("Producer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val src = sourceFile ?: return@Button
                        isSaving = true
                        statusMessage = ""
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    val outDir = File(
                                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                                        "PDFAllRounder"
                                    ).apply { mkdirs() }
                                    val outFile = File(outDir, "metadata_${System.currentTimeMillis()}.pdf")
                                    PDDocument.load(src).use { doc ->
                                        val info = doc.documentInformation
                                        info.title = title.ifBlank { null }
                                        info.author = author.ifBlank { null }
                                        info.subject = subject.ifBlank { null }
                                        info.keywords = keywords.ifBlank { null }
                                        info.creator = creator.ifBlank { null }
                                        info.producer = producer.ifBlank { null }
                                        doc.documentInformation = info
                                        doc.save(outFile)
                                    }
                                    outFile.absolutePath
                                }
                            }
                            isSaving = false
                            saved.onSuccess { path ->
                                resultPath = path
                                statusMessage = "Saved updated PDF to:\n$path"
                                onPdfSaved(path)
                            }.onFailure { err ->
                                statusMessage = "Save failed: ${err.localizedMessage ?: "Unknown error"}"
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                    } else {
                        Icon(Icons.Default.EditNote, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save Metadata")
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
