package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.UrlCodec

@Composable
fun UrlToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.URL.name}")
    var encode by rememberSaveable { mutableStateOf(true) }
    val input = vm.inputs["input"].orEmpty()
    val outcome by rememberOutcome(input, encode, fallback = ErrorKind.INVALID_URL_ENCODING) {
        if (encode) UrlCodec.encode(it) else UrlCodec.decode(it)
    }
    LaunchedEffect(outcome) { if (outcome?.value != null) vm.usedTool = true }

    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.URL.titleRes),
        onBack = leave,
        result = outcome?.value,
        error = outcome?.error?.let { errorMessage(it) },
        busy = false,
        onClear = { vm.clearInputs() },
    ) {
        TwoWaySwitch(
            stringResource(R.string.devtools_mode_encode),
            stringResource(R.string.devtools_mode_decode),
            encode,
        ) { encode = it }
        ToolTextField(input, { vm.inputs["input"] = it }, stringResource(R.string.devtools_input_label))
    }
}
