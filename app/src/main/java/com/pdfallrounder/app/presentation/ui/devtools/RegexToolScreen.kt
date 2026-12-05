package com.pdfallrounder.app.presentation.ui.devtools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.ErrorKind
import com.pdfallrounder.app.devtools.RegexFlag
import com.pdfallrounder.app.devtools.RegexResponse
import com.pdfallrounder.app.devtools.RegexRun
import com.pdfallrounder.app.devtools.RegexRunner
import com.pdfallrounder.app.devtools.RegexTester
import com.pdfallrounder.app.devtools.RegexWorkerClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** What the screen shows for the current inputs. */
private sealed interface RegexUi {
    object Idle : RegexUi
    class Matches(val text: String, val run: RegexRun) : RegexUi
    class Rejected(val kind: ErrorKind) : RegexUi
    object TimedOut : RegexUi
    object Failed : RegexUi
}

private const val MAX_LISTED_MATCHES = 50
private const val MAX_MATCH_PREVIEW = 100

/**
 * [runner] defaults to the worker-process client; tests pass an in-process fake. The matcher must
 * never run in this process, see [RegexWorkerClient].
 */
@Composable
fun RegexToolScreen(onLeave: (usedTool: Boolean) -> Unit, runner: RegexRunner? = null) {
    val vm: DevToolViewModel = viewModel(key = "devtool-${DevToolId.REGEX.name}")
    val context = LocalContext.current
    val active = remember(runner) { runner ?: RegexWorkerClient(context) }
    DisposableEffect(active) { onDispose { if (runner == null) active.close() } }

    val pattern = vm.inputs["pattern"].orEmpty()
    val text = vm.inputs["text"].orEmpty()
    val flagChars = vm.inputs["flags"].orEmpty()
    val flags = remember(flagChars) { flagsOf(flagChars) }

    var ui by remember { mutableStateOf<RegexUi>(RegexUi.Idle) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(pattern, text, flagChars, active) {
        if (pattern.isEmpty()) {
            ui = RegexUi.Idle
            busy = false
            return@LaunchedEffect
        }
        delay(DEBOUNCE_MS)
        busy = true
        try {
            ui = when (val r = active.run(pattern, flags, text)) {
                is RegexResponse.Done -> if (r.run.timedOut) RegexUi.TimedOut else RegexUi.Matches(text, r.run)
                is RegexResponse.Rejected -> RegexUi.Rejected(r.kind)
                RegexResponse.TimedOut -> RegexUi.TimedOut
                RegexResponse.Failed -> RegexUi.Failed
            }
            busy = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ui = RegexUi.Failed
            busy = false
        }
    }
    LaunchedEffect(ui) {
        if (ui is RegexUi.Matches) vm.usedTool = true
    }

    val shown = ui
    val highlights = (shown as? RegexUi.Matches)?.takeIf { it.text == text }?.run?.matches.orEmpty()
    val resources = LocalContext.current.resources
    val summary = remember(shown) { (shown as? RegexUi.Matches)?.let { summaryOf(it, resources) } }
    val leave = { onLeave(vm.usedTool); vm.clear() }
    BackHandler(onBack = leave)
    DevToolScaffold(
        title = stringResource(DevToolId.REGEX.titleRes),
        onBack = leave,
        result = summary,
        error = when (shown) {
            is RegexUi.Rejected -> errorMessage(DevToolException(shown.kind))
            RegexUi.TimedOut -> stringResource(R.string.devtools_timed_out)
            RegexUi.Failed -> stringResource(R.string.devtools_regex_failed)
            else -> null
        },
        busy = busy,
        onClear = { vm.clearInputs() },
    ) {
        OutlinedTextField(
            value = pattern,
            onValueChange = { vm.inputs["pattern"] = it },
            label = { Text(stringResource(R.string.devtools_regex_pattern)) },
            singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FLAG_CHIPS.forEach { (ch, labelRes) ->
                FilterChip(
                    selected = ch in flagChars,
                    onClick = {
                        vm.inputs["flags"] = if (ch in flagChars) flagChars.replace(ch.toString(), "") else flagChars + ch
                    },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }
        val highlight = MaterialTheme.colorScheme.tertiaryContainer
        OutlinedTextField(
            value = text,
            onValueChange = { vm.inputs["text"] = it.take(RegexTester.MAX_REGEX_TEXT_CHARS + 1) },
            label = { Text(stringResource(R.string.devtools_regex_text)) },
            minLines = 5,
            maxLines = 12,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace),
            visualTransformation = remember(highlights, highlight) { HighlightTransformation(highlights.map { it.range }, highlight) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (shown is RegexUi.Matches) MatchResults(shown)
        if (shown == RegexUi.TimedOut) {
            Text(stringResource(R.string.devtools_timed_out_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** One line per match, each group indented below it; null when there is nothing to copy. */
private fun summaryOf(ui: RegexUi.Matches, res: android.content.res.Resources): String? {
    val matches = ui.run.matches
    if (matches.isEmpty()) return null
    val none = res.getString(R.string.devtools_regex_group_unmatched)
    return buildString {
        matches.forEachIndexed { i, m ->
            if (i > 0) append('\n')
            val value = ui.text.substring(
                m.range.first.coerceIn(0, ui.text.length),
                (m.range.last + 1).coerceIn(0, ui.text.length),
            )
            append(res.getString(R.string.devtools_regex_summary_match, i + 1, value))
            m.groups.forEachIndexed { g, v ->
                append("\n  ").append(res.getString(R.string.devtools_regex_summary_group, g + 1, v ?: none))
            }
        }
    }
}

private val FLAG_CHIPS = listOf(
    'i' to R.string.devtools_regex_flag_i,
    'm' to R.string.devtools_regex_flag_m,
    's' to R.string.devtools_regex_flag_s,
)

private fun flagsOf(chars: String): Set<RegexFlag> = buildSet {
    if ('i' in chars) add(RegexFlag.IGNORE_CASE)
    if ('m' in chars) add(RegexFlag.MULTILINE)
    if ('s' in chars) add(RegexFlag.DOT_ALL)
}

/** Paints a background behind each match range. Ranges are clamped, so stale ones cannot crash. */
private class HighlightTransformation(
    private val ranges: List<IntRange>,
    private val color: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = buildAnnotatedString {
            append(text)
            for (r in ranges) {
                val start = r.first.coerceIn(0, text.length)
                val end = (r.last + 1).coerceIn(start, text.length)
                if (end > start) addStyle(SpanStyle(background = color), start, end)
            }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean =
        other is HighlightTransformation && other.ranges == ranges && other.color == color

    override fun hashCode(): Int = ranges.hashCode() * 31 + color.hashCode()
}

@Composable
private fun MatchResults(result: RegexUi.Matches) {
    val run = result.run
    Text(
        pluralStringResource(R.plurals.devtools_regex_count, run.matches.size, run.matches.size),
        style = MaterialTheme.typography.titleMedium,
    )
    if (run.truncated) {
        Text(stringResource(R.string.devtools_truncated), style = MaterialTheme.typography.bodySmall)
    }
    run.matches.take(MAX_LISTED_MATCHES).forEachIndexed { i, m ->
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.devtools_regex_match_n, i + 1), style = MaterialTheme.typography.labelLarge)
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val matched = result.text.substring(
                            m.range.first.coerceIn(0, result.text.length),
                            (m.range.last + 1).coerceIn(0, result.text.length),
                        )
                        Text(matched.take(MAX_MATCH_PREVIEW), fontFamily = FontFamily.Monospace)
                        m.groups.forEachIndexed { g, value ->
                            Text(
                                stringResource(R.string.devtools_regex_group_n, g + 1) + ": " +
                                    (value ?: stringResource(R.string.devtools_regex_group_unmatched)),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
    if (run.matches.size > MAX_LISTED_MATCHES) {
        Text(
            stringResource(R.string.devtools_regex_showing_first, MAX_LISTED_MATCHES),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
