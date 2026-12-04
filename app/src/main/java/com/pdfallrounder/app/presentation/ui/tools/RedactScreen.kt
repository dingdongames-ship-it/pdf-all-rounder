package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
import com.pdfallrounder.app.data.tools.PdfTool
import com.pdfallrounder.app.data.tools.RedactOptions
import com.pdfallrounder.app.data.tools.RedactPlan
import com.pdfallrounder.app.data.tools.RedactTool
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import com.pdfallrounder.app.data.tools.ViewBox
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import com.pdfallrounder.app.presentation.ui.tools.common.BoxEditor
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScaffold
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Longest side of the on-screen page preview; only the current page is rendered. */
private const val PREVIEW_MAX_SIDE_PX = 1080

@Composable
fun RedactScreen(
    isPremium: Boolean,
    onUpgrade: () -> Unit,
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var picked by remember { mutableStateOf<StagedInput?>(null) }
    var needsPassword by remember { mutableStateOf(false) }

    // Adds the "N pages redacted" summary; the tool itself has no Context.
    val resources = context.resources
    val tool = remember(resources) {
        PdfTool<RedactOptions> { input, options, ctx ->
            val result = RedactTool.run(input, options, ctx)
            val pages = RedactPlan.pagesToRasterise(options).count { it < result.pageCount }
            result.copy(summary = resources.getString(R.string.redact_done_summary, pages))
        }
    }

    ToolScaffold(
        title = stringResource(R.string.tool_redact),
        state = state,
        onBack = onBack,
        onPickedFile = { uri, name ->
            scope.launch {
                try {
                    val file = ToolInputStager(context).stage(uri, name)
                    needsPassword = withContext(Dispatchers.IO) { PdfPasswordProbe.needsPassword(file) }
                    picked = StagedInput(file, name, null)
                } catch (_: ToolUserException) {
                    // Staging failed; the picker stays up so the user can choose another file.
                }
            }
        },
        onCancel = viewModel::cancel,
        onOpenResult = { /* Task 11 wires opening a result in the viewer. */ },
        onDone = {
            val first = (state as? ToolState.Done)?.result?.outputs?.firstOrNull()
            if (first != null) onFinished(first) else onBack()
        },
        picked = picked,
        needsPassword = needsPassword,
        onPasswordEntered = { password ->
            picked = picked?.copy(password = password)
            needsPassword = false
        },
    ) { input ->
        RedactContent(
            input = input,
            onApply = { options ->
                if (isPremium) viewModel.start(tool, input, options) else onUpgrade()
            },
            isPremium = isPremium,
        )
    }
}

@Composable
private fun RedactContent(
    input: StagedInput,
    isPremium: Boolean,
    onApply: (RedactOptions) -> Unit,
) {
    var pageCount by remember(input) { mutableIntStateOf(0) }
    var pageIndex by remember(input) { mutableIntStateOf(0) }
    var preview by remember(input) { mutableStateOf<ImageBitmap?>(null) }
    var boxesByPage by remember(input) { mutableStateOf<Map<Int, List<ViewBox>>>(emptyMap()) }
    var selected by remember(input) { mutableStateOf<Int?>(null) }
    var confirming by remember(input) { mutableStateOf(false) }

    val renderer = remember(input) { PDFRenderer() }
    LaunchedEffect(renderer) {
        val opened = if (input.password != null) {
            renderer.openWithPassword(input.file.absolutePath, input.password)
        } else {
            renderer.open(input.file.absolutePath)
        }
        if (opened.isSuccess) {
            // Burn comments, stamps and form field appearances into this in-memory copy so the
            // preview shows everything the redacted pages will contain. This document is never saved.
            withContext(Dispatchers.IO) {
                renderer.withExclusiveDocument { doc ->
                    for (i in 0 until renderer.pageCount) NativePdfBridge.nativeFlattenPage(doc, i)
                }
            }
            pageCount = renderer.pageCount
        }
    }
    DisposableEffect(renderer) {
        onDispose { CoroutineScope(Dispatchers.IO).launch { renderer.close() } }
    }
    LaunchedEffect(renderer, pageCount, pageIndex) {
        if (pageCount == 0) return@LaunchedEffect
        preview = null
        // getPageSize is the displayed (rotation-applied) size, so boxes are drawn on what the user sees.
        val (w, h) = renderer.getPageSize(pageIndex)
        if (w > 0 && h > 0) {
            val scale = PREVIEW_MAX_SIDE_PX.toFloat() / maxOf(w, h)
            val pw = (w * scale).toInt().coerceAtLeast(1)
            val ph = (h * scale).toInt().coerceAtLeast(1)
            preview = renderer.renderPage(pageIndex, pw, ph)?.asImageBitmap()
        }
    }

    val options = RedactOptions(boxesByPage)
    val total = RedactPlan.boxCount(options)
    val pageBoxes = boxesByPage[pageIndex].orEmpty()

    fun goTo(page: Int) {
        if (page == pageIndex || page !in 0 until pageCount) return
        selected = null
        pageIndex = page
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.tool_redact_desc), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.redact_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (pageCount > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { goTo(pageIndex - 1) }, enabled = pageIndex > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_page))
                }
                Text(
                    stringResource(R.string.page_number_of, pageIndex + 1, pageCount),
                    style = MaterialTheme.typography.labelLarge,
                )
                IconButton(onClick = { goTo(pageIndex + 1) }, enabled = pageIndex < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_page))
                }
            }
            PageStrip(
                pageCount = pageCount,
                current = pageIndex,
                hasBoxes = { RedactPlan.boxesFor(options, it).isNotEmpty() },
                onPick = ::goTo,
            )
        }

        val bmp = preview
        if (bmp != null) {
            BoxEditor(
                pageBitmap = bmp,
                boxes = pageBoxes,
                selected = selected,
                onBoxesChange = { list ->
                    boxesByPage = if (list.isEmpty()) boxesByPage - pageIndex else boxesByPage + (pageIndex to list)
                },
                onSelect = { selected = it },
                maxBoxes = Int.MAX_VALUE,
            )
        } else {
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        OutlinedButton(
            enabled = selected != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val s = selected
                if (s != null && s in pageBoxes.indices) {
                    val rest = pageBoxes.filterIndexed { idx, _ -> idx != s }
                    boxesByPage = if (rest.isEmpty()) boxesByPage - pageIndex else boxesByPage + (pageIndex to rest)
                }
                selected = null
            },
        ) { Text(stringResource(R.string.redact_delete_selected)) }

        Button(
            enabled = total > 0 && pageCount > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = { if (isPremium) confirming = true else onApply(options) },
        ) { Text(stringResource(R.string.redact_apply, total)) }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.redact_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.redact_confirm_body))
                    Text(
                        stringResource(R.string.redact_confirm_bookmarks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onApply(RedactOptions(boxesByPage))
                }) { Text(stringResource(R.string.redact_apply, total)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun PageStrip(pageCount: Int, current: Int, hasBoxes: (Int) -> Boolean, onPick: (Int) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(current) { listState.animateScrollToItem(current) }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pageCount) { i ->
            val marked = hasBoxes(i)
            val label = if (marked) {
                stringResource(R.string.redact_page_has_boxes, i + 1)
            } else {
                stringResource(R.string.page_number_of, i + 1, pageCount)
            }
            val shape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 52.dp)
                    .border(
                        width = if (i == current) 2.dp else 1.dp,
                        color = if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = shape,
                    )
                    .clickable { onPick(i) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text("${i + 1}", style = MaterialTheme.typography.labelLarge)
                if (marked) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.error, CircleShape),
                    )
                }
            }
        }
    }
}
