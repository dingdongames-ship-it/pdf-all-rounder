package com.pdfallrounder.app.presentation.ui.tools.common

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import java.io.File

/**
 * Shared frame for every PDF tool: pick a file, show [content] (options + Start) while idle,
 * progress with Cancel while running, the result when done, and an error card with retry on failure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(
    title: String,
    state: ToolState,
    onBack: () -> Unit,
    onPickedFile: (Uri, String) -> Unit,
    onCancel: () -> Unit,
    onOpenResult: (File) -> Unit,
    onDone: () -> Unit,
    picked: StagedInput?,
    needsPassword: Boolean,
    onPasswordEntered: (String) -> Unit,
    inputErrorRes: Int? = null,
    onDismissInputError: () -> Unit = {},
    wrongPassword: Boolean = false,
    content: @Composable (StagedInput) -> Unit,
) {
    val context = LocalContext.current
    val running = state is ToolState.Running
    // "Try again" only hides the error card; the picked file and options stay as they were.
    var dismissedFailure by remember(state) { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickedFile(uri, displayNameOf(context, uri))
    }

    BackHandler(enabled = running) {
        onCancel()
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (running) onCancel()
                        onBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.tool_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state is ToolState.Running -> RunningPanel(state, onCancel)
                state is ToolState.Done -> ToolResultView(
                    result = state.result,
                    inputSizeBytes = picked?.file?.length() ?: 0L,
                    onOpen = onOpenResult,
                    onShareAll = { shareToolOutputs(context, it) },
                    onDone = onDone,
                )
                state is ToolState.Failed && !dismissedFailure -> FailedCard(state.messageRes) {
                    dismissedFailure = true
                }
                // The picked file could not be read: say why and let the user choose another.
                inputErrorRes != null -> FailedCard(
                    messageRes = inputErrorRes,
                    actionRes = R.string.tool_choose_another,
                    onAction = onDismissInputError,
                )
                picked == null -> OutlinedButton(
                    onClick = { launcher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                    Text(stringResource(R.string.tool_choose_pdf), modifier = Modifier.padding(start = 8.dp))
                }
                // Nothing to show behind the password dialog until the file is unlocked.
                needsPassword -> Unit
                else -> content(picked)
            }
        }
    }

    if (needsPassword && !running) {
        PasswordDialog(wrongPassword = wrongPassword, onSubmit = onPasswordEntered, onCancel = onBack)
    }
}

@Composable
private fun RunningPanel(state: ToolState.Running, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        LinearProgressIndicator(
            progress = { state.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.tool_cancel)) }
    }
}

@Composable
private fun FailedCard(
    messageRes: Int,
    actionRes: Int = R.string.tool_try_again,
    onAction: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(messageRes), color = MaterialTheme.colorScheme.onErrorContainer)
            Button(onClick = onAction, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(actionRes))
            }
        }
    }
}

@Composable
private fun PasswordDialog(wrongPassword: Boolean, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.tool_enter_password))
                if (wrongPassword) {
                    Text(
                        stringResource(R.string.tool_error_wrong_password),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.tool_password_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(password) }, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.tool_unlock))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.tool_cancel)) } },
    )
}

private fun displayNameOf(context: Context, uri: Uri): String {
    val fromProvider = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
    return safeFileName(fromProvider ?: uri.lastPathSegment ?: "")
}

/**
 * [name] usable as a file name in the output folder: path separators, characters Android or a
 * FAT/exFAT card reject, and control characters become "_". A document URI's last segment can be
 * "primary:Download/report.pdf". A blank name becomes "document.pdf".
 */
internal fun safeFileName(name: String): String {
    val cleaned = name.trim().map { c -> if (c < ' ' || c in "/\\:*?\"<>|") '_' else c }.joinToString("")
    return cleaned.ifBlank { "document.pdf" }
}
