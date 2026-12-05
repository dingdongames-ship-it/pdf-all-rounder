package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.CaseStyle
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.TextCase
import com.pdfallrounder.app.devtools.TextCounts

private fun labelRes(style: CaseStyle): Int = when (style) {
    CaseStyle.UPPER -> R.string.devtools_case_upper
    CaseStyle.LOWER -> R.string.devtools_case_lower
    CaseStyle.TITLE -> R.string.devtools_case_title
    CaseStyle.CAMEL -> R.string.devtools_case_camel
    CaseStyle.SNAKE -> R.string.devtools_case_snake
    CaseStyle.KEBAB -> R.string.devtools_case_kebab
}

@Composable
fun TextCaseToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.TEXT_CASE.name}")
    val style = vm.inputs["style"]?.let { name -> CaseStyle.values().firstOrNull { it.name == name } } ?: CaseStyle.UPPER
    val input = vm.inputs["input"].orEmpty()
    val outcome by rememberOutcome(input, style, fallback = ErrorKind.TOO_LARGE) {
        Pair(TextCase.convert(it, style), TextCase.counts(it))
    }
    LaunchedEffect(outcome) { if (outcome?.value != null) vm.usedTool = true }
    val counts: TextCounts? = outcome?.value?.second

    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.TEXT_CASE.titleRes),
        onBack = leave,
        result = outcome?.value?.first,
        error = outcome?.error?.let { errorMessage(it) },
        busy = false,
        onClear = { vm.clearInputs() },
    ) {
        ToolTextField(input, { vm.inputs["input"] = it }, stringResource(R.string.devtools_input_label))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaseStyle.values().forEach { s ->
                FilterChip(
                    selected = s == style,
                    onClick = { vm.inputs["style"] = s.name },
                    label = { Text(stringResource(labelRes(s))) },
                )
            }
        }
        if (counts != null) {
            Text(
                stringResource(R.string.devtools_case_counts, counts.chars, counts.charsNoSpaces, counts.words, counts.lines),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
