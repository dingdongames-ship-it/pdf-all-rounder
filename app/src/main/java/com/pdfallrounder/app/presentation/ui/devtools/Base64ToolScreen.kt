package com.pdfallrounder.app.presentation.ui.devtools

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.Base64Codec
import com.pdfallrounder.app.devtools.ErrorKind
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [text] is null when the decoded bytes are not valid UTF-8. */
private class Base64Result(val text: String?)

@Composable
fun Base64ToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.BASE64.name}")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var encode by rememberSaveable { mutableStateOf(true) }
    var urlSafe by rememberSaveable { mutableStateOf(false) }
    var fileResult by remember { mutableStateOf<String?>(null) }
    var noticeRes by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    val input = vm.inputs["input"].orEmpty()
    val outcome by rememberOutcome(input, encode, urlSafe, fallback = ErrorKind.INVALID_BASE64) {
        if (encode) {
            Base64Result(Base64Codec.encode(it.toByteArray(Charsets.UTF_8), urlSafe))
        } else {
            Base64Result(Base64Codec.decodeToTextOrNull(it, urlSafe))
        }
    }
    LaunchedEffect(outcome) { if (outcome?.value != null) vm.usedTool = true }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            noticeRes = null
            try {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { readAtMost(it, Base64Codec.MAX_FILE_BYTES + 1) }
                }
                when {
                    bytes == null -> noticeRes = R.string.devtools_file_error
                    bytes.size > Base64Codec.MAX_FILE_BYTES -> {
                        fileResult = null
                        noticeRes = R.string.devtools_file_too_large
                    }
                    else -> {
                        fileResult = withContext(Dispatchers.Default) { Base64Codec.encode(bytes, urlSafe) }
                        vm.usedTool = true
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                noticeRes = R.string.devtools_file_error
            } finally {
                busy = false
            }
        }
    }

    val saveFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val source = vm.inputs["input"].orEmpty()
        val safe = urlSafe
        scope.launch {
            noticeRes = try {
                withContext(Dispatchers.IO) {
                    val bytes = Base64Codec.decode(source, safe)
                    context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                        ?: throw java.io.IOException("No stream")
                }
                R.string.devtools_file_saved
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                R.string.devtools_file_error
            }
        }
    }

    val value = outcome?.value
    val isBinary = fileResult == null && value != null && value.text == null
    val saved = noticeRes == R.string.devtools_file_saved
    val notice = noticeRes?.takeUnless { saved }?.let { stringResource(it) }
    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.BASE64.titleRes),
        onBack = leave,
        result = fileResult ?: value?.text,
        error = if (fileResult == null) (notice ?: outcome?.error?.let { errorMessage(it) }) else notice,
        busy = busy,
        onClear = {
            vm.clearInputs()
            fileResult = null
            noticeRes = null
        },
    ) {
        TwoWaySwitch(
            stringResource(R.string.devtools_mode_encode),
            stringResource(R.string.devtools_mode_decode),
            encode,
        ) {
            encode = it
            fileResult = null
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = urlSafe, onCheckedChange = { urlSafe = it; fileResult = null })
            Text(stringResource(R.string.devtools_base64_urlsafe))
        }
        ToolTextField(
            input,
            {
                vm.inputs["input"] = it
                fileResult = null
                noticeRes = null
            },
            stringResource(R.string.devtools_input_label),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }) {
                Text(stringResource(R.string.devtools_base64_encode_file))
            }
        }
        if (saved) Text(stringResource(R.string.devtools_file_saved))
        if (isBinary) {
            Text(stringResource(R.string.devtools_base64_binary))
            Button(onClick = { saveFile.launch("decoded.bin") }) {
                Text(stringResource(R.string.devtools_base64_save))
            }
        }
    }
}

/** Reads up to [limit] bytes and stops, so a huge file is never fully loaded. */
private fun readAtMost(input: InputStream, limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var remaining = limit
    while (remaining > 0) {
        val n = input.read(buffer, 0, minOf(buffer.size, remaining))
        if (n < 0) break
        out.write(buffer, 0, n)
        remaining -= n
    }
    return out.toByteArray()
}
