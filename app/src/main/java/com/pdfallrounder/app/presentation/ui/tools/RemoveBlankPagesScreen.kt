package com.pdfallrounder.app.presentation.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.RemoveBlankOptions
import com.pdfallrounder.app.data.tools.RemoveBlankPagesTool
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolContext
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import com.pdfallrounder.app.data.tools.detectBlankPages
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import com.pdfallrounder.app.presentation.ui.tools.common.ToolScaffold
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

private const val THUMB_WIDTH_PX = 150

@Composable
fun RemoveBlankPagesScreen(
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
        title = stringResource(R.string.tool_remove_blank),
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
        BlankPagesContent(input) { keep ->
            viewModel.start(RemoveBlankPagesTool(), input, RemoveBlankOptions(keep))
        }
    }
}

@Composable
private fun BlankPagesContent(input: StagedInput, onRemove: (IntArray) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sensitivity by remember { mutableStateOf(0.5f) }
    var scanning by remember(input) { mutableStateOf(false) }
    var scanned by remember(input) { mutableStateOf(false) }
    var errorRes by remember(input) { mutableStateOf<Int?>(null) }
    var selected by remember(input) { mutableStateOf<Set<Int>>(emptySet()) }
    var detectedCount by remember(input) { mutableIntStateOf(0) }
    var pageCount by remember(input) { mutableIntStateOf(0) }

    // One renderer for the thumbnails; detection uses its own.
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

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.tool_remove_blank_desc), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.blank_sensitivity), style = MaterialTheme.typography.labelLarge)
        Slider(value = sensitivity, onValueChange = { sensitivity = it }, enabled = !scanning)

        OutlinedButton(
            enabled = !scanning && pageCount > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scanning = true
                errorRes = null
                scope.launch {
                    try {
                        val found = withContext(Dispatchers.IO) {
                            val job = coroutineContext[Job]
                            val ctx = ToolContext(context.cacheDir, {}, { job?.ensureActive() }, context.cacheDir)
                            detectBlankPages(input.file, input.password, sensitivity, ctx)
                        }
                        selected = found.toSet()
                        detectedCount = found.size
                        scanned = true
                    } catch (e: ToolUserException) {
                        errorRes = e.userMessageRes
                    } finally {
                        scanning = false
                    }
                }
            },
        ) {
            if (scanning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.blank_find))
            }
        }

        errorRes?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }

        if (scanned && detectedCount == 0) {
            Text(stringResource(R.string.blank_none_found), style = MaterialTheme.typography.bodyMedium)
        }

        if (scanned && pageCount > 0) {
            // Bounded height so the lazy grid can live inside the scaffold's scrolling column.
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxWidth().height(420.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items((0 until pageCount).toList(), key = { it }) { index ->
                    val isSelected = index in selected
                    BlankPageThumb(
                        renderer = renderer,
                        index = index,
                        isSelected = isSelected,
                        onClick = {
                            selected = if (isSelected) selected - index else selected + index
                        },
                    )
                }
            }

            val n = selected.size
            val removeAll = pageCount > 0 && n == pageCount
            if (removeAll) {
                Text(
                    stringResource(R.string.blank_cannot_remove_all),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(
                enabled = n > 0 && !removeAll,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onRemove((0 until pageCount).filter { it !in selected }.toIntArray()) },
            ) { Text(stringResource(R.string.blank_remove_n, n)) }
        }
    }
}

@Composable
private fun BlankPageThumb(renderer: PDFRenderer, index: Int, isSelected: Boolean, onClick: () -> Unit) {
    var thumb by remember(renderer, index) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(renderer, index) {
        val (w, h) = renderer.getPageSize(index)
        if (w > 0 && h > 0) {
            thumb = renderer.renderPage(index, THUMB_WIDTH_PX, (THUMB_WIDTH_PX * h.toFloat() / w).toInt().coerceAtLeast(1))
        }
    }
    val shape = RoundedCornerShape(8.dp)
    val borderColor = if (isSelected) MaterialTheme.colorScheme.error else Color.Transparent
    Box(
        modifier = Modifier
            .clip(shape)
            .border(3.dp, borderColor, shape)
            .clickable(onClick = onClick),
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.page_number, index + 1),
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
            shape = RoundedCornerShape(4.dp),
            color = Color(0x99000000),
        ) {
            Text(
                text = "${index + 1}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
