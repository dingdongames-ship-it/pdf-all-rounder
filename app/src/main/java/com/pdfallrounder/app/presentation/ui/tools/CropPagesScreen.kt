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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.BoxGeometry
import com.pdfallrounder.app.data.tools.CropOptions
import com.pdfallrounder.app.data.tools.CropTool
import com.pdfallrounder.app.data.tools.PageSelection
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolErrors
import com.pdfallrounder.app.data.tools.ViewBox
import com.pdfallrounder.app.data.tools.openRenderer
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import com.pdfallrounder.app.presentation.ui.tools.common.BoxEditor
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScreen
import com.pdfallrounder.app.presentation.ui.tools.common.previewSize
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CropPagesScreen(
    onBack: () -> Unit,
    onFinished: (File) -> Unit,
    onOpenResult: (File) -> Unit,
    viewModel: ToolRunnerViewModel = viewModel(key = "tool-crop"),
) {
    ToolScreen(
        title = stringResource(R.string.tool_crop),
        viewModel = viewModel,
        onBack = onBack,
        onFinished = onFinished,
        onOpenResult = onOpenResult,
    ) { input, controller ->
        CropContent(input, controller::reportOpenFailure) { options -> viewModel.start(CropTool, input, options) }
    }
}

@Composable
private fun CropContent(input: StagedInput, onOpenFailed: (Int) -> Unit, onStart: (CropOptions) -> Unit) {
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
        ToolErrors.catching { openRenderer(renderer, input) }
            .onSuccess { pageCount = renderer.pageCount }
            .onFailure { onOpenFailed(ToolErrors.messageFor(it)) }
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
            // Longest side capped, so a very tall page can't ask for a huge bitmap.
            val (pw, ph) = previewSize(w, h)
            preview = renderer.renderPage(pageIndex, pw, ph)?.asImageBitmap()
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
                        val bounds = ToolErrors.catching {
                            withContext(Dispatchers.IO) {
                                val bitmap = renderer.renderPageAtDpi(index, 72) ?: return@withContext null
                                val pixels = IntArray(bitmap.width * bitmap.height)
                                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                                val w = bitmap.width
                                val h = bitmap.height
                                bitmap.recycle()
                                BoxGeometry.contentBounds(pixels, w, h)
                            }
                        }.getOrElse {
                            messageRes = ToolErrors.messageFor(it)
                            return@launch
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
