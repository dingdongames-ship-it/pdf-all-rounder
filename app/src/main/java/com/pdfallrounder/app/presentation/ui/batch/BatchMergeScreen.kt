package com.pdfallrounder.app.presentation.ui.batch

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchMergeScreen(
    onBack: () -> Unit,
    onMergeComplete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember {
        DocumentRepositoryImpl(PDFAllRounderApp.instance.database.pdfDao())
    }

    val documents by repo.allDocumentsFlow.collectAsState(initial = emptyList())
    val selectedIds = remember { mutableStateOf(setOf<Long>()) }
    var isProcessing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Batch Merge", fontWeight = FontWeight.Bold) },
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
            if (selectedIds.value.size >= 2 && !isProcessing) {
                FloatingActionButton(
                    onClick = {
                        isProcessing = true
                        scope.launch {
                            val selected = documents.filter { it.id in selectedIds.value }
                            val sorted = selected.sortedBy { it.lastOpenedAt }
                            val paths = sorted.map { it.path }.toTypedArray()
                            val outFile = File(
                                context.cacheDir,
                                "merged_${System.currentTimeMillis()}.pdf"
                            )
                            val success = withContext(Dispatchers.IO) {
                                NativePdfBridge.nativeMergeDocuments(paths, outFile.absolutePath)
                            }
                            isProcessing = false
                            if (success) {
                                Toast.makeText(context, "Merged ${sorted.size} PDFs", Toast.LENGTH_SHORT).show()
                                onMergeComplete()
                            } else {
                                Toast.makeText(context, "Merge failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    containerColor = Color(0xFFFF9800)
                ) {
                    Icon(Icons.Default.MergeType, "Merge", tint = Color.White)
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            if (isProcessing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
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
                                Text("${doc.fileSizeBytes / 1024} KB")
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
                                    tint = if (isSelected) Color(0xFFFF9800) else Color.Gray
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
