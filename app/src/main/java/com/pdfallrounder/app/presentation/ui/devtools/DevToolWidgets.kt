package com.pdfallrounder.app.presentation.ui.devtools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.ErrorKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val DEBOUNCE_MS = 300L

/** Either a [value] or the [error] that stopped it. */
internal class Outcome<T>(val value: T?, val error: DevToolException?)

/**
 * Recomputes [compute] 300 ms after [input] (or any of [keys]) last changed, off the main thread.
 * [checkSize] runs first. Empty input gives null. Unexpected failures become [fallback] instead of crashing.
 */
@Composable
internal fun <T> rememberOutcome(
    input: String,
    vararg keys: Any?,
    fallback: ErrorKind,
    compute: (String) -> T,
): State<Outcome<T>?> {
    val state = remember { mutableStateOf<Outcome<T>?>(null) }
    LaunchedEffect(input, *keys) {
        if (input.isEmpty()) {
            state.value = null
            return@LaunchedEffect
        }
        delay(DEBOUNCE_MS)
        state.value = withContext(Dispatchers.Default) {
            try {
                checkSize(input)
                Outcome(compute(input), null)
            } catch (e: DevToolException) {
                Outcome<T>(null, e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Outcome<T>(null, DevToolException(ErrorKind.TOO_LARGE))
            } catch (e: Exception) {
                Outcome<T>(null, DevToolException(fallback))
            }
        }
    }
    return state
}

@Composable
internal fun ToolTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 5,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        minLines = minLines,
        maxLines = 12,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
    )
}

/** Two-way switch drawn as a segmented button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TwoWaySwitch(
    first: String,
    second: String,
    firstSelected: Boolean,
    onChange: (firstSelected: Boolean) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = firstSelected,
            onClick = { onChange(true) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
        ) { Text(first) }
        SegmentedButton(
            selected = !firstSelected,
            onClick = { onChange(false) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
        ) { Text(second) }
    }
}
