package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.UuidGen

@Composable
fun UuidToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.UUID.name}")
    var uppercase by rememberSaveable { mutableStateOf(false) }
    val count = vm.inputs["count"] ?: "1"

    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.UUID.titleRes),
        onBack = leave,
        result = vm.inputs["result"],
        error = null,
        busy = false,
        onClear = { vm.clearInputs() },
    ) {
        OutlinedTextField(
            value = count,
            onValueChange = { text -> vm.inputs["count"] = text.filter { it.isDigit() }.take(3) },
            label = { Text(stringResource(R.string.devtools_uuid_count)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.devtools_uuid_uppercase))
            Switch(checked = uppercase, onCheckedChange = { uppercase = it })
        }
        Button(
            onClick = {
                val n = (count.toIntOrNull() ?: 1).coerceIn(1, 100)
                vm.inputs["result"] = UuidGen.generate(n, uppercase).joinToString("\n")
                vm.usedTool = true
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.devtools_uuid_generate)) }
    }
}
