package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.BoxGeometry
import com.pdfallrounder.app.data.tools.CropOptions
import com.pdfallrounder.app.data.tools.CropTool
import com.pdfallrounder.app.data.tools.PageSelection
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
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

private const val PREVIEW_WIDTH_PX = 1000

@Composable
fun CropPagesScreen(
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var picked by remember { mutableStateOf<StagedInput?>(null) }
    var needsPassword by remember { mutableStateOf(false) }

    ToolScaffold(
        title = stringResource(R.string.tool_crop),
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
        CropContent(input) { options -> viewModel.start(CropTool, input, options) }
    }
}

@Composable
private fun CropContent(input: StagedInput, onStart: (CropOptions) -> Unit) {
    val scope = rememberCoroutineScope()

    var pageCount by remember(input) { mutableIntStateOf(0) }
    var pageIndex by remember(input) { mutableIntStateOf(0) }
    var preview by remember(input) { mutableStateOf<ImageBitmap?>(null) }
    var boxes by remember(input) { mutableStateOf<List<ViewBox>>(emptyList()) }
    var selected by remember(input) { mutableStateOf<Int?>(null) }
    var applyAll by remember(input) { mutableStateOf(true) }
    var trimming by remember(input) { mutableStateOf(false) }
    var messageRes by remember(input) { mutableStateOf<Int?>(null) }

    val renderer = remember(input) { PDFRenderer() }
    LaunchedEffect(renderer) {
        val opened = if (input.password != null) {
            renderer.openWithPassword(input.file.absolutePath, input.password)
        } else {
            renderer.open(input.file.absolutePath)
        }
        if (opened.isSuccess) pageCount = renderer.pageCount
    }
    DisposableEffect(renderer) {
        onDispose { CoroutineScope(Dispatchers.IO).launch { renderer.close() } }
    }
    LaunchedEffect(renderer, pageCount, pageIndex) {
        if (pageCount == 0) return@LaunchedEffect
        preview = null
        // getPageSize is the displayed (rotation-applied) size, so the preview matches the screen.
        val (w, h) = renderer.getPageSize(pageIndex)
        if (w > 0 && h > 0) {
            val height = (PREVIEW_WIDTH_PX * h.toFloat() / w).toInt().coerceAtLeast(1)
            preview = renderer.renderPage(pageIndex, PREVIEW_WIDTH_PX, height)?.asImageBitmap()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.tool_crop_desc), style = MaterialTheme.typography.bodyLarge)

        if (pageCount > 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { pageIndex-- }, enabled = pageIndex > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_page))
                }
                Text(
                    stringResource(R.string.page_number_of, pageIndex + 1, pageCount),
                    style = MaterialTheme.typography.labelLarge,
                )
                IconButton(onClick = { pageIndex++ }, enabled = pageIndex < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_page))
                }
            }
        }

        val bmp = preview
        if (bmp != null) {
            BoxEditor(
                pageBitmap = bmp,
                boxes = boxes,
                selected = selected,
                onBoxesChange = { boxes = it; messageRes = null },
                onSelect = { selected = it },
                maxBoxes = 1,
            )
        } else {
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        OutlinedButton(
            enabled = !trimming && pageCount > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                trimming = true
                messageRes = null
                val index = pageIndex
                scope.launch {
                    try {
                        val bounds = withContext(Dispatchers.IO) {
                            val bitmap = renderer.renderPageAtDpi(index, 72) ?: return@withContext null
                            val pixels = IntArray(bitmap.width * bitmap.height)
                            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                            val w = bitmap.width
                            val h = bitmap.height
                            bitmap.recycle()
                            BoxGeometry.contentBounds(pixels, w, h)
                        }
                        if (bounds == null) {
                            messageRes = R.string.crop_nothing_to_trim
                        } else {
                            boxes = listOf(bounds)
                            selected = 0
                        }
                    } finally {
                        trimming = false
                    }
                }
            },
        ) {
            if (trimming) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.crop_auto_trim))
            }
        }

        messageRes?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }

        Column(Modifier.selectableGroup()) {
            ApplyOption(stringResource(R.string.crop_apply_all), applyAll) { applyAll = true }
            ApplyOption(stringResource(R.string.crop_apply_this), !applyAll) { applyAll = false }
        }

        Text(
            stringResource(R.string.crop_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val box = boxes.firstOrNull()
        Button(
            enabled = box != null && pageCount > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (box != null) {
                    val pages = if (applyAll) PageSelection.All else PageSelection.Only(setOf(pageIndex))
                    onStart(CropOptions(box, pages))
                }
            },
        ) { Text(stringResource(R.string.tool_start)) }
    }
}

@Composable
private fun ApplyOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
