package com.pdfallrounder.app.presentation.ui.tools.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.ToolResult
import java.io.File

/** Shows the finished files with Open / Share and, when meaningful, the size change. */
@Composable
fun ToolResultView(
    result: ToolResult,
    inputSizeBytes: Long,
    onOpen: (File) -> Unit,
    onShareAll: (List<File>) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val outputBytes = result.outputs.sumOf { if (it.exists()) it.length() else 0L }
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        result.summary?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (inputSizeBytes > 0 && outputBytes > 0) {
            Text(
                stringResource(
                    R.string.tool_size_change,
                    Formatter.formatShortFileSize(context, inputSizeBytes),
                    Formatter.formatShortFileSize(context, outputBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        result.outputs.forEach { file ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    file.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                )
                OutlinedButton(onClick = { onOpen(file) }) { Text(stringResource(R.string.tool_open)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onShareAll(result.outputs) }) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.tool_share), modifier = Modifier.padding(start = 8.dp))
            }
            Button(onClick = onDone) { Text(stringResource(R.string.tool_done)) }
        }
    }
}

/** Shares one file with ACTION_SEND, several with ACTION_SEND_MULTIPLE, via the app FileProvider. */
fun shareToolOutputs(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val authority = "${context.packageName}.fileprovider"
    val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(context, authority, it) })
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uris[0])
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/pdf"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.tool_share_chooser))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
