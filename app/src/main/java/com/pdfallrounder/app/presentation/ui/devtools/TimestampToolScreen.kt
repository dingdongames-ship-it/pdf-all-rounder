package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.EpochUnit
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.Timestamps
import java.util.TimeZone

private const val MAX_ZONE_SUGGESTIONS = 6

@Composable
fun TimestampToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.TIMESTAMP.name}")
    val zoneIds = remember { TimeZone.getAvailableIDs().toSet() }
    val deviceZone = remember { TimeZone.getDefault().id }

    val tzId = vm.inputs["tz"]?.takeIf { it in zoneIds } ?: deviceZone
    val zoneQuery = vm.inputs["tzQuery"] ?: tzId
    val zone = TimeZone.getTimeZone(tzId)

    val valueText = vm.inputs["value"].orEmpty()
    val value = valueText.trim().toLongOrNull()
    val override = vm.inputs["unit"]
    val unit = when (override) {
        "s" -> EpochUnit.SECONDS
        "ms" -> EpochUnit.MILLIS
        else -> value?.let { Timestamps.detectUnit(it) } ?: EpochUnit.SECONDS
    }
    val millis: Long? = value?.let {
        try {
            if (unit == EpochUnit.SECONDS) Math.multiplyExact(it, 1000L) else it
        } catch (e: ArithmeticException) {
            null
        }
    }
    val formatted = millis?.let { Timestamps.format(it, zone) }
    val forwardError = if (valueText.isNotBlank() && formatted == null) DevToolException(ErrorKind.INVALID_DATE) else null

    val reverseText = vm.inputs["reverse"].orEmpty()
    val reverseMillis: Long? = if (reverseText.isBlank()) null else try {
        Timestamps.parse(reverseText, zone)
    } catch (e: DevToolException) {
        null
    }
    val reverseError = if (reverseText.isNotBlank() && reverseMillis == null) DevToolException(ErrorKind.INVALID_DATE) else null

    LaunchedEffect(formatted, reverseMillis) {
        if (formatted != null || reverseMillis != null) vm.usedTool = true
    }

    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.TIMESTAMP.titleRes),
        onBack = leave,
        result = formatted,
        error = (forwardError ?: reverseError)?.let { errorMessage(it) },
        busy = false,
        onClear = { vm.clearInputs() },
    ) {
        OutlinedTextField(
            value = valueText,
            onValueChange = { vm.inputs["value"] = it.filter { c -> c.isDigit() || c == '-' }.take(20) },
            label = { Text(stringResource(R.string.devtools_timestamp_value)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        TwoWaySwitch(
            stringResource(R.string.devtools_timestamp_seconds),
            stringResource(R.string.devtools_timestamp_millis),
            unit == EpochUnit.SECONDS,
        ) { seconds -> vm.inputs["unit"] = if (seconds) "s" else "ms" }
        if (override == null) {
            Text(stringResource(R.string.devtools_timestamp_auto), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedButton(onClick = {
            val now = System.currentTimeMillis()
            vm.inputs["value"] = (if (unit == EpochUnit.MILLIS) now else Math.floorDiv(now, 1000L)).toString()
        }) { Text(stringResource(R.string.devtools_timestamp_now)) }

        OutlinedTextField(
            value = zoneQuery,
            onValueChange = {
                vm.inputs["tzQuery"] = it
                if (it in zoneIds) vm.inputs["tz"] = it
            },
            label = { Text(stringResource(R.string.devtools_timestamp_zone)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (zoneQuery != tzId || zoneQuery !in zoneIds) {
            val suggestions = remember(zoneQuery) {
                val q = zoneQuery.trim()
                zoneIds.filter { it.contains(q, ignoreCase = true) }.sorted().take(MAX_ZONE_SUGGESTIONS)
            }
            Column {
                suggestions.forEach { id ->
                    TextButton(onClick = {
                        vm.inputs["tz"] = id
                        vm.inputs["tzQuery"] = id
                    }) { Text(id) }
                }
            }
        }

        OutlinedTextField(
            value = reverseText,
            onValueChange = { vm.inputs["reverse"] = it.take(40) },
            label = { Text(stringResource(R.string.devtools_timestamp_reverse)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (reverseMillis != null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.devtools_timestamp_result_seconds, Math.floorDiv(reverseMillis, 1000L)),
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    stringResource(R.string.devtools_timestamp_result_millis, reverseMillis),
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}
