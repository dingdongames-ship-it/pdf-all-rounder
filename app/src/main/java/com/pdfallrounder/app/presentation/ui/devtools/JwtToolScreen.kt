package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.JwtDecoder
import com.pdfallrounder.app.devtools.JwtInfo
import com.pdfallrounder.app.devtools.JwtStatus
import com.pdfallrounder.app.devtools.Timestamps
import java.util.TimeZone

@Composable
fun JwtToolScreen(onLeave: (usedTool: Boolean) -> Unit) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.JWT.name}")
    val token = vm.inputs["token"].orEmpty()
    val outcome by rememberOutcome(token, fallback = ErrorKind.INVALID_JWT) {
        JwtDecoder.decode(it, System.currentTimeMillis())
    }
    LaunchedEffect(outcome) { if (outcome?.value != null) vm.usedTool = true }
    val info = outcome?.value

    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.JWT.titleRes),
        onBack = leave,
        result = info?.payload,
        error = outcome?.error?.let { errorMessage(it) },
        busy = false,
        onClear = { vm.clearInputs() },
        sensitive = true,
    ) {
        ToolTextField(token, { vm.inputs["token"] = it }, stringResource(R.string.devtools_jwt_token))
        Text(
            stringResource(R.string.devtools_jwt_unverified),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        if (info != null) JwtDetails(info)
    }
}

@Composable
private fun JwtDetails(info: JwtInfo) {
    val statusRes = when (info.status) {
        JwtStatus.VALID -> R.string.devtools_jwt_status_valid
        JwtStatus.EXPIRED -> R.string.devtools_jwt_status_expired
        JwtStatus.NOT_YET_VALID -> R.string.devtools_jwt_status_not_yet_valid
        JwtStatus.NO_EXPIRY -> R.string.devtools_jwt_status_no_expiry
    }
    AssistChip(onClick = {}, label = { Text(stringResource(statusRes)) })
    val zone = TimeZone.getDefault()
    fun time(epochSeconds: Long): String = try {
        Timestamps.format(Math.multiplyExact(epochSeconds, 1000L), zone)
    } catch (e: ArithmeticException) {
        epochSeconds.toString()
    }
    info.exp?.let { Text(stringResource(R.string.devtools_jwt_exp, time(it))) }
    info.iat?.let { Text(stringResource(R.string.devtools_jwt_iat, time(it))) }
    info.nbf?.let { Text(stringResource(R.string.devtools_jwt_nbf, time(it))) }
    Text(stringResource(R.string.devtools_jwt_header), style = MaterialTheme.typography.labelLarge)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        SelectionContainer {
            Text(
                if (info.header.length > MAX_DISPLAY_CHARS) info.header.take(MAX_DISPLAY_CHARS) else info.header,
                modifier = Modifier.padding(16.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
