package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.FlattenTool
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScaffold
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FlattenScreen(
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var picked by remember { mutableStateOf<StagedInput?>(null) }
    var needsPassword by remember { mutableStateOf(false) }

    ToolScaffold(
        title = stringResource(R.string.tool_flatten),
        state = state,
        onBack = onBack,
        onPickedFile = { uri, name ->
            scope.launch {
                try {
                    val file = ToolInputStager(context).stage(uri, name)
                    needsPassword = withContext(Dispatchers.IO) { PdfPasswordProbe.needsPassword(file) }
                    picked = StagedInput(file, name, null)
                } catch (_: ToolUserException) {
                    // Staging failed; the picker stays up so the user can choose another file.
                }
            }
        },
        onCancel = viewModel::cancel,
        onOpenResult = { /* Task 11 wires opening a result in the viewer. */ },
        onDone = {
            val first = (state as? ToolState.Done)?.result?.outputs?.firstOrNull()
            if (first != null) onFinished(first) else onBack()
        },
        picked = picked,
        needsPassword = needsPassword,
        onPasswordEntered = { password ->
            picked = picked?.copy(password = password)
            needsPassword = false
        },
    ) { input ->
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.tool_flatten_desc), style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = { viewModel.start(FlattenTool, input, Unit) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.tool_start)) }
        }
    }
}
