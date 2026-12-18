package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.FlattenTool
import com.pdfallrounder.app.data.tools.PdfTool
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
    // Adds "N pages couldn't be flattened" to the result; the tool itself has no Context.
    val resources = LocalContext.current.resources
    val tool = remember(resources) {
        PdfTool<Unit> { input, options, ctx ->
            val result = FlattenTool.run(input, options, ctx)
            result.copy(summary = FlattenTool.summary(resources, result))
        }
    }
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
                onClick = { viewModel.start(tool, input, Unit) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.tool_start)) }
        }
    }
}
