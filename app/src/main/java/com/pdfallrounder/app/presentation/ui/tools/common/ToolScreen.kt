package com.pdfallrounder.app.presentation.ui.tools.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import kotlinx.coroutines.launch
import java.io.File

/**
 * One Wave 1 tool screen: [ToolScaffold] wired to a [ToolRunnerViewModel] and a
 * [ToolInputController]. Every visit starts fresh: the runner is reset on entry (unless a job is
 * still running), on Back, on Done and when the screen leaves, so a finished result never shows
 * up the next time the tool is opened.
 */
@Composable
fun ToolScreen(
    title: String,
    viewModel: ToolRunnerViewModel,
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    onOpenResult: (File) -> Unit,
    content: @Composable (StagedInput, ToolInputController) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val input = rememberToolInputController()
    // Before the state is collected, so not even the first frame shows an old result.
    remember(viewModel) {
        if (viewModel.state.value !is ToolState.Running) viewModel.reset()
        true
    }
    val state by viewModel.state.collectAsState()

    fun leave() {
        viewModel.reset()
        input.clear()
    }
    DisposableEffect(viewModel) {
        onDispose { leave() }
    }

    ToolScaffold(
        title = title,
        state = state,
        onBack = {
            leave()
            onBack()
        },
        onPickedFile = { uri, name -> scope.launch { input.pick(uri, name) } },
        onCancel = viewModel::cancel,
        onOpenResult = { file ->
            leave()
            onOpenResult(file)
        },
        onDone = {
            val first = (state as? ToolState.Done)?.result?.outputs?.firstOrNull()
            leave()
            if (first != null) onFinished(first) else onBack()
        },
        picked = input.picked,
        needsPassword = input.needsPassword,
        onPasswordEntered = input::enterPassword,
    ) { staged -> content(staged, input) }
}
