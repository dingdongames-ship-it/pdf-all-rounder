package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.DiffLine
import com.pdfallrounder.app.devtools.DiffType
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.TextDiff
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AddedTint = Color(0x332E7D32)
private val RemovedTint = Color(0x33C62828)

@Composable
fun DiffToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.DIFF.name}")
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<DiffLine>?>(null) }
    var error by remember { mutableStateOf<DevToolException?>(null) }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    val original = vm.inputs["old"].orEmpty()
    val changed = vm.inputs["new"].orEmpty()

    val compare = {
        job?.cancel()
        job = scope.launch {
            busy = true
            error = null
            lines = null
            try {
                val result = withContext(Dispatchers.Default) {
                    try {
                        checkSize(original)
                        checkSize(changed)
                        Outcome(TextDiff.diff(original, changed), null)
                    } catch (e: DevToolException) {
                        Outcome<List<DiffLine>>(null, e)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: OutOfMemoryError) {
                        Outcome<List<DiffLine>>(null, DevToolException(ErrorKind.TOO_LARGE))
                    } catch (e: Exception) {
                        Outcome<List<DiffLine>>(null, DevToolException(ErrorKind.TOO_LARGE))
                    }
                }
                lines = result.value
                error = result.error
                if (result.value != null) vm.usedTool = true
            } finally {
                busy = false
            }
        }
    }

    val unified = remember(lines) {
        lines?.joinToString("\n") { l ->
            (when (l.type) { DiffType.ADDED -> "+"; DiffType.REMOVED -> "-"; DiffType.SAME -> " " }) + l.text
        }
    }
    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.DIFF.titleRes),
        onBack = leave,
        result = if (error == null) unified else null,
        error = error?.let { errorMessage(it) },
        busy = busy,
        onClear = {
            job?.cancel()
            vm.clearInputs()
            lines = null
            error = null
        },
    ) {
        ToolTextField(original, { vm.inputs["old"] = it }, stringResource(R.string.devtools_diff_original), minLines = 4)
        ToolTextField(changed, { vm.inputs["new"] = it }, stringResource(R.string.devtools_diff_changed), minLines = 4)
        Button(onClick = { compare() }, enabled = !busy) { Text(stringResource(R.string.devtools_diff_compare)) }
        val shown = lines
        if (shown != null) {
            if (shown.all { it.type == DiffType.SAME }) {
                Text(stringResource(R.string.devtools_diff_identical))
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(shown) { DiffRow(it) }
            }
        }
    }
}

@Composable
private fun DiffRow(line: DiffLine) {
    val tint = when (line.type) {
        DiffType.ADDED -> AddedTint
        DiffType.REMOVED -> RemovedTint
        DiffType.SAME -> Color.Transparent
    }
    val prefix = when (line.type) {
        DiffType.ADDED -> "+"
        DiffType.REMOVED -> "-"
        DiffType.SAME -> " "
    }
    Row(Modifier.fillMaxWidth().background(tint).padding(horizontal = 4.dp, vertical = 1.dp)) {
        Text(
            "${line.oldLine?.toString().orEmpty().padStart(4)} ${line.newLine?.toString().orEmpty().padStart(4)} ",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "$prefix ${line.text.take(MAX_LINE_CHARS)}",
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private const val MAX_LINE_CHARS = 2_000
