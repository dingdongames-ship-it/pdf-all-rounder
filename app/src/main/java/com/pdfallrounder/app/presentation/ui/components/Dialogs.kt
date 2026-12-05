package com.pdfallrounder.app.presentation.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.R

/**
 * Go-to-page dialog with text input and quick-jump buttons.
 */
@Composable
fun GoToPageDialog(
    totalPages: Int,
    currentPage: Int,
    onDismiss: () -> Unit,
    onGoToPage: (Int) -> Unit
) {
    var input by remember { mutableStateOf((currentPage + 1).toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Pages, null) },
        title = { Text(stringResource(R.string.go_to_page)) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.filter { c -> c.isDigit() }
                        error = null
                    },
                    label = { Text(stringResource(R.string.page_number)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = {
                        if (error != null) Text(error!!)
                        else Text(stringResource(R.string.page_range, 1, totalPages))
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))

                // Quick jump buttons
                Text(
                    stringResource(R.string.quick_jump),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, totalPages / 4, totalPages / 2, totalPages * 3 / 4, totalPages)
                        .filter { it in 1..totalPages }
                        .distinct()
                        .forEach { page ->
                            AssistChip(
                                onClick = { input = page.toString() },
                                label = { Text(page.toString(), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val page = input.toIntOrNull()
                if (page == null || page < 1 || page > totalPages) {
                    error = "Invalid page"
                } else {
                    onGoToPage(page - 1) // Convert to 0-indexed
                    onDismiss()
                }
            }) {
                Text(stringResource(R.string.go))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/**
 * Corrupt file dialog shown when a PDF cannot be opened.
 */
@Composable
fun CorruptFileDialog(
    fileName: String,
    onDismiss: () -> Unit,
    onTryDifferent: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.BrokenImage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.corrupt_file_title)) },
        text = {
            Column {
                Text(stringResource(R.string.corrupt_file_message, fileName))
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.corrupt_file_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onTryDifferent) {
                Text(stringResource(R.string.try_different_file))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

/**
 * Export / Share file bottom sheet with options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportFileSheet(
    fileName: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onPrint: () -> Unit,
    onDuplicate: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                stringResource(R.string.export_file),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                fileName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            ListItem(
                headlineContent = { Text(stringResource(R.string.share)) },
                leadingContent = { Icon(Icons.Default.Share, null) },
                modifier = Modifier.fillMaxWidth()
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.save_to_downloads)) },
                leadingContent = { Icon(Icons.Default.Download, null) },
                modifier = Modifier.fillMaxWidth()
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.print_pdf)) },
                leadingContent = { Icon(Icons.Default.Print, null) },
                modifier = Modifier.fillMaxWidth()
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.duplicate)) },
                leadingContent = { Icon(Icons.Default.ContentCopy, null) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Feedback dialog / bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var feedbackText by remember { mutableStateOf("") }
    var feedbackType by remember { mutableStateOf("suggestion") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text(
                stringResource(R.string.feedback),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.feedback_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            // Feedback type chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("suggestion" to R.string.suggestion, "bug" to R.string.bug_report, "feature" to R.string.feature_request).forEach { (type, labelRes) ->
                    FilterChip(
                        selected = feedbackType == type,
                        onClick = { feedbackType = type },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = feedbackText,
                onValueChange = { feedbackText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                placeholder = { Text(stringResource(R.string.feedback_placeholder)) }
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    onSubmit(feedbackText)
                    onDismiss()
                },
                enabled = feedbackText.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.submit))
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
