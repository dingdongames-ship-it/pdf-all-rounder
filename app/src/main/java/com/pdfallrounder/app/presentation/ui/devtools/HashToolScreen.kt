package com.pdfallrounder.app.presentation.ui.devtools

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.HashAlgorithm
import com.pdfallrounder.app.devtools.Hashes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HashToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.HASH.name}")
    val context = LocalContext.current
    // Scoped to the composition, so leaving the screen cancels an in-flight file hash.
    val scope = rememberCoroutineScope()
    var fileHashes by remember { mutableStateOf<Map<HashAlgorithm, String>?>(null) }
    var fileError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf<HashAlgorithm?>(null) }

    val input = vm.inputs["input"].orEmpty()
    val outcome by rememberOutcome(input, fallback = ErrorKind.TOO_LARGE) { Hashes.ofText(it) }
    LaunchedEffect(outcome, fileHashes) {
        if (fileHashes != null || outcome?.value != null) vm.usedTool = true
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            fileError = false
            fileHashes = null
            try {
                fileHashes = withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openInputStream(uri) ?: throw java.io.IOException("No stream")
                    stream.use { Hashes.ofStream(it) { ensureActive() } }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fileError = true
            } finally {
                busy = false
            }
        }
    }

    val shown = fileHashes ?: outcome?.value
    val error = when {
        fileError -> stringResource(R.string.devtools_file_error)
        fileHashes == null -> outcome?.error?.let { errorMessage(it) }
        else -> null
    }
    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.HASH.titleRes),
        onBack = leave,
        result = if (error == null) shown?.let { m -> HashAlgorithm.values().joinToString("\n") { "${it.jcaName}: ${m[it]}" } } else null,
        error = error,
        busy = busy,
        onClear = {
            vm.clearInputs()
            fileHashes = null
            fileError = false
            copied = null
        },
    ) {
        ToolTextField(
            input,
            {
                vm.inputs["input"] = it
                fileHashes = null
                fileError = false
                copied = null
            },
            stringResource(R.string.devtools_input_label),
        )
        OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }, enabled = !busy) {
            Text(stringResource(R.string.devtools_hash_file))
        }
        if (shown != null) {
            HashAlgorithm.values().forEach { alg ->
                val hash = shown[alg] ?: return@forEach
                HashRow(alg, hash, copied == alg) {
                    try {
                        copyToClipboard(context, hash, false)
                        copied = alg
                    } catch (e: RuntimeException) {
                        copied = null
                    }
                }
            }
        }
    }
}

@Composable
private fun HashRow(algorithm: HashAlgorithm, hash: String, copied: Boolean, onCopy: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Row(
            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(algorithm.jcaName, style = MaterialTheme.typography.labelLarge)
                SelectionContainer {
                    Text(hash, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
                if (copied) Text(stringResource(R.string.devtools_copied), style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onCopy) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.devtools_hash_copy_named, algorithm.jcaName),
                )
            }
        }
    }
}
