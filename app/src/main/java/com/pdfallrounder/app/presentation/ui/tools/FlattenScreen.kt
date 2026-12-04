package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.FlattenTool
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScreen
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import java.io.File

@Composable
fun FlattenScreen(
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    onOpenResult: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(key = "tool-flatten"),
) {
    ToolScreen(
        title = stringResource(R.string.tool_flatten),
        viewModel = viewModel,
        onBack = onBack,
        onFinished = onFinished,
        onOpenResult = onOpenResult,
    ) { input, _ ->
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.tool_flatten_desc), style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = { viewModel.start(FlattenTool, input, Unit) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.tool_start)) }
        }
    }
}
