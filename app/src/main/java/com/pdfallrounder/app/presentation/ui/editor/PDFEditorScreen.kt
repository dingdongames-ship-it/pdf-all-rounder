package com.pdfallrounder.app.presentation.ui.editor

import com.pdfallrounder.app.R

import android.graphics.Bitmap
import android.graphics.RectF
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.presentation.ui.ad.AdBanner
import com.pdfallrounder.app.presentation.ui.reader.PDFView
import com.pdfallrounder.app.presentation.viewmodel.PDFEditorViewModel

/**
 * Full-screen PDF editor with annotation overlay and tool palette.
 * Annotations remain in-memory until the user taps Save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PDFEditorScreen(
    documentPath: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isPremium: Boolean = true,
    onUpgrade: () -> Unit = {},
    onOpenReader: () -> Unit = {},
    viewModel: PDFEditorViewModel = viewModel()
) {
    val currentPage by viewModel.currentPage.collectAsState()
    val pageCount by viewModel.pageCount.collectAsState()
    val pageBitmap by viewModel.pageBitmap.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val toolMode by viewModel.toolMode.collectAsState()
    val annotations by viewModel.currentPageAnnotations.collectAsState()
    val strokeColor by viewModel.strokeColor.collectAsState()
    val strokeWidth by viewModel.strokeWidth.collectAsState()
    val pageSize by viewModel.currentPageSize.collectAsState()

    var pendingTextPosition by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textInputDialogText by remember { mutableStateOf("") }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showThumbnailsPanel by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showStatisticsDialog by remember { mutableStateOf(false) }
    var showAnnotationsDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var importExportMessage by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }

    val autoSaveRestoreAvailable by viewModel.autoSaveRestoreAvailable.collectAsState()
    val thumbnails by viewModel.thumbnails.collectAsState()
    val statistics by viewModel.statistics.collectAsState()

    val needsPassword by viewModel.needsPassword.collectAsState()
    val passwordError by viewModel.passwordError.collectAsState()
    val hasPassword by viewModel.hasPassword.collectAsState()

    // Password dialog for protected documents
    var passwordInput by remember { mutableStateOf("") }
    if (needsPassword) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelPassword(); onBack() },
            title = { Text(stringResource(R.string.password_required), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.password_protected_edit_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                        ),
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        isError = passwordError != null,
                        supportingText = if (passwordError != null) {
                            { Text(passwordError!!, color = MaterialTheme.colorScheme.error) }
                        } else null
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.retryWithPassword(passwordInput)
                        passwordInput = ""
                    },
                    enabled = passwordInput.isNotBlank()
                ) {
                    Text(stringResource(R.string.unlock))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelPassword(); onBack() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LaunchedEffect(documentPath) {
        viewModel.openDocument(documentPath)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (pageCount > 0) stringResource(R.string.page_indicator, currentPage + 1, pageCount) else stringResource(R.string.editor),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.undo() }) {
                        Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.undo))
                    }
                    IconButton(onClick = {
                        if (isPremium) showSaveDialog = true else onUpgrade()
                    }) {
                        Icon(Icons.Default.Save, stringResource(R.string.save))
                    }
                    
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.more))
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.read_mode)) },
                                onClick = { showMenu = false; onOpenReader() },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ChromeReaderMode, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.clear_page)) },
                                onClick = { showMenu = false; viewModel.clearPage() },
                                leadingIcon = { Icon(Icons.Default.Clear, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(if (showThumbnailsPanel) stringResource(R.string.hide_thumbnails) else stringResource(R.string.show_thumbnails)) },
                                onClick = { showMenu = false; showThumbnailsPanel = !showThumbnailsPanel },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ViewSidebar, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.statistics)) },
                                onClick = { showMenu = false; showStatisticsDialog = true; viewModel.computeStatistics() },
                                leadingIcon = { Icon(Icons.Default.Pageview, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.annotations)) },
                                onClick = { showMenu = false; showAnnotationsDialog = true },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.watermark)) },
                                onClick = { showMenu = false; if (isPremium) showWatermarkDialog = true else onUpgrade() },
                                leadingIcon = { Icon(Icons.Default.Description, null) }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Column {
                if (!isPremium) {
                    Surface(tonalElevation = 8.dp) {
                        AdBanner(Modifier.fillMaxWidth())
                    }
                }
                EditorBottomBar(
                    toolMode = toolMode,
                    strokeColor = strokeColor,
                    strokeWidth = strokeWidth,
                    currentPage = currentPage,
                    pageCount = pageCount,
                    onSetToolMode = { viewModel.setToolMode(it) },
                    onSetStrokeColor = { viewModel.setStrokeColor(it) },
                    onSetStrokeWidth = { viewModel.setStrokeWidth(it) },
                    onPreviousPage = { viewModel.previousPage() },
                    onNextPage = { viewModel.nextPage() },
                    onRequestSignature = {
                        // Signing is a premium feature
                        if (isPremium) showSignatureDialog = true else onUpgrade()
                    }
                )
            }
        },
        modifier = modifier
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ── Thumbnail sidebar ──
            if (showThumbnailsPanel && thumbnails.isNotEmpty()) {
                ThumbnailSidebar(
                    thumbnails = thumbnails,
                    currentPage = currentPage,
                    onSelectPage = { viewModel.goToPage(it) },
                    onClose = { showThumbnailsPanel = false }
                )
            }

            // ── Page area ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFFE8E0D8))
            ) {
                val pageBmp = pageBitmap
                when {
                    isLoading && pageBmp == null -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    pageBmp != null -> {
                        PDFPageWithAnnotations(
                            bitmap = pageBmp,
                            pdfPageSize = pageSize,
                            annotations = annotations,
                            toolMode = toolMode,
                            onStrokeCompleted = { pts ->
                                viewModel.addPathStroke(currentPage, pts)
                            },
                            onHighlightCompleted = { rect ->
                                viewModel.addHighlight(currentPage, rect)
                            },
                            onUnderlineCompleted = { rect ->
                                viewModel.addUnderline(currentPage, rect)
                            },
                            onStrikethroughCompleted = { rect ->
                                viewModel.addStrikethrough(currentPage, rect)
                            },
                            onTextPlaced = { (x, y) ->
                                pendingTextPosition = Pair(x, y)
                                textInputDialogText = ""
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Statistics dialog
            val currentStats = statistics
            if (showStatisticsDialog && currentStats != null) {
                StatisticsDialog(
                    stats = currentStats,
                    onDismiss = { showStatisticsDialog = false }
                )
            }

            // Text input dialog
            val pos = pendingTextPosition
            if (pos != null) {
                AlertDialog(
                    onDismissRequest = { pendingTextPosition = null },
                    title = { Text(stringResource(R.string.add_text)) },
                    text = {
                        OutlinedTextField(
                            value = textInputDialogText,
                            onValueChange = { textInputDialogText = it },
                            placeholder = { Text(stringResource(R.string.enter_text_hint)) },
                            singleLine = false,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (textInputDialogText.isNotBlank()) {
                                    viewModel.addTextBox(
                                        currentPage, pos.first, pos.second,
                                        textInputDialogText
                                    )
                                }
                                pendingTextPosition = null
                            }
                        ) {
                            Text(stringResource(R.string.place))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingTextPosition = null }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }

            // Auto-save restore prompt
            if (autoSaveRestoreAvailable) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissAutoSaveRestore() },
                    title = { Text(stringResource(R.string.unsaved_changes_found)) },
                    text = {
                        Text(
                            stringResource(R.string.unsaved_annotations_found)
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { viewModel.restoreFromAutoSave() }) {
                            Text(stringResource(R.string.restore))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissAutoSaveRestore() }) {
                            Text(stringResource(R.string.discard))
                        }
                    }
                )
            }

            // Signature capture dialog
            if (showSignatureDialog) {
                SignatureCaptureDialog(
                    onConfirm = { points ->
                        viewModel.addPathStroke(currentPage, points)
                        showSignatureDialog = false
                    },
                    onDismiss = { showSignatureDialog = false }
                )
            }

            // Annotations export/import dialog
            if (showAnnotationsDialog) {
                val ctx = LocalContext.current
                val scope = rememberCoroutineScope()
                AlertDialog(
                    onDismissRequest = { showAnnotationsDialog = false },
                    title = { Text(stringResource(R.string.annotations), fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            Text(
                                stringResource(R.string.annotations_export_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))

                            // Export
                            Surface(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        val file = java.io.File(
                                            ctx.cacheDir,
                                            "annotations_${System.currentTimeMillis()}.json"
                                        )
                                        viewModel.exportAnnotations(file.absolutePath) { ok ->
                                            if (ok) {
                                                // Share the exported file
                                                scope.launch {
                                                    val uri = androidx.core.content.FileProvider.getUriForFile(
                                                        ctx,
                                                        "${ctx.packageName}.fileprovider",
                                                        file
                                                    )
                                                    val intent = android.content.Intent(
                                                        android.content.Intent.ACTION_SEND
                                                    ).apply {
                                                        type = "application/json"
                                                        putExtra(
                                                            android.content.Intent.EXTRA_STREAM,
                                                            uri
                                                        )
                                                        addFlags(
                                                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                        )
                                                    }
                                                    ctx.startActivity(
                                                        android.content.Intent.createChooser(
                                                            intent,
                                                            ctx.getString(R.string.share_annotations)
                                                        )
                                                    )
                                                }
                                            } else {
                                                importExportMessage = ctx.getString(R.string.export_failed)
                                            }
                                        }
                                        showAnnotationsDialog = false
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(stringResource(R.string.export_share),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium)
                                        Text(stringResource(R.string.export_share_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Import — scan cache dir for existing annotation files
                            val cachedFiles: List<java.io.File> = remember(showAnnotationsDialog) {
                                ctx.cacheDir.listFiles()
                                    ?.filter { it.name.startsWith("annotations_") && it.name.endsWith(".json") }
                                    ?: emptyList()
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        if (cachedFiles.isNotEmpty()) {
                                            viewModel.importAnnotations(
                                                cachedFiles.first().absolutePath
                                            ) { count ->
                                                importExportMessage = if (count > 0)
                                                    ctx.getString(R.string.imported_count, count)
                                                else
                                                    ctx.getString(R.string.import_failed)
                                            }
                                        } else {
                                            importExportMessage = ctx.getString(R.string.no_annotation_files)
                                        }
                                        showAnnotationsDialog = false
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(stringResource(R.string.import_from_json),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium)
                                        Text(stringResource(R.string.import_json_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            }

                            // Show cached files count
                            if (cachedFiles.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "${cachedFiles.size} annotation file${if (cachedFiles.size != 1) "s" else ""} found",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showAnnotationsDialog = false }) {
                            Text(stringResource(R.string.close))
                        }
                    }
                )
            }

            // Import/export result message
            importExportMessage?.let { msg ->
                AlertDialog(
                    onDismissRequest = { importExportMessage = null },
                    title = { Text(stringResource(R.string.annotation_operation)) },
                    text = { Text(msg) },
                    confirmButton = {
                        TextButton(onClick = { importExportMessage = null }) {
                            Text(stringResource(R.string.ok))
                        }
                    }
                )
            }

            // Watermark dialog
            if (showWatermarkDialog) {
                WatermarkDialog(
                    currentPage = currentPage,
                    onApply = { text ->
                        viewModel.addWatermark(currentPage, text)
                        showWatermarkDialog = false
                    },
                    onDismiss = { showWatermarkDialog = false }
                )
            }

            // Save dialog (with password removal option for protected docs)
            if (showSaveDialog) {
                AlertDialog(
                    onDismissRequest = { showSaveDialog = false },
                    title = { Text(stringResource(R.string.save_document), fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            Text(stringResource(R.string.save_flatten_prompt))
                            if (hasPassword) {
                                Spacer(Modifier.height(12.dp))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        androidx.compose.material3.Icon(
                                            Icons.Default.Remove,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            stringResource(R.string.password_protected_save_note),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showSaveDialog = false
                            if (hasPassword) {
                                // Save without password (FPDF_SaveAsCopy strips encryption)
                                viewModel.saveWithoutPassword(documentPath) { _ -> onBack() }
                            } else {
                                viewModel.save(documentPath) { _ -> onBack() }
                            }
                        }) {
                            Text(stringResource(R.string.save))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSaveDialog = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PDFPageWithAnnotations(
    bitmap: Bitmap,
    pdfPageSize: Pair<Int, Int>,
    annotations: List<com.pdfallrounder.app.domain.model.PDFAnnotation>,
    toolMode: AnnotationOverlay.ToolMode,
    onStrokeCompleted: (List<Pair<Float, Float>>) -> Unit,
    onHighlightCompleted: (RectF) -> Unit,
    onUnderlineCompleted: (RectF) -> Unit = {},
    onStrikethroughCompleted: (RectF) -> Unit = {},
    onTextPlaced: (Pair<Float, Float>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                val pdfView = PDFView(ctx).apply {
                    pageBitmap = bitmap
                    isEnabled = toolMode == AnnotationOverlay.ToolMode.NONE
                }
                addView(pdfView, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ))

                val overlay = AnnotationOverlay(ctx).apply {
                    this.annotations = annotations
                    this.toolMode = toolMode
                    this.setPdfPageSize(pdfPageSize.first.toFloat(), pdfPageSize.second.toFloat())
                    this.onStrokeCompleted = { pts -> onStrokeCompleted(pts) }
                    this.onHighlightCompleted = { rect -> onHighlightCompleted(rect) }
                    this.onUnderlineCompleted = { rect -> onUnderlineCompleted(rect) }
                    this.onStrikethroughCompleted = { rect -> onStrikethroughCompleted(rect) }
                    this.onTextPlaced = { pos -> onTextPlaced(pos) }
                }
                addView(overlay, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ))
            }
        },
        update = { frameLayout ->
            val pdfView = frameLayout.getChildAt(0) as PDFView
            pdfView.pageBitmap = bitmap
            pdfView.isEnabled = toolMode == AnnotationOverlay.ToolMode.NONE

            val overlay = frameLayout.getChildAt(1) as AnnotationOverlay
            overlay.annotations = annotations
            overlay.toolMode = toolMode
            overlay.setPdfPageSize(pdfPageSize.first.toFloat(), pdfPageSize.second.toFloat())
            overlay.onStrokeCompleted = { pts -> onStrokeCompleted(pts) }
            overlay.onHighlightCompleted = { rect -> onHighlightCompleted(rect) }
            overlay.onTextPlaced = { pos -> onTextPlaced(pos) }
        },
        modifier = modifier
    )
}

@Composable
private fun EditorBottomBar(
    toolMode: AnnotationOverlay.ToolMode,
    strokeColor: Int,
    strokeWidth: Float,
    currentPage: Int,
    pageCount: Int,
    onSetToolMode: (AnnotationOverlay.ToolMode) -> Unit,
    onSetStrokeColor: (Int) -> Unit,
    onSetStrokeWidth: (Float) -> Unit,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onRequestSignature: () -> Unit
) {
    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            // Tool palette row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    ToolButton(
                        icon = Icons.Default.Brush,
                        label = stringResource(R.string.draw),
                        isActive = toolMode == AnnotationOverlay.ToolMode.DRAW,
                        onClick = {
                            onSetToolMode(
                                if (toolMode == AnnotationOverlay.ToolMode.DRAW)
                                    AnnotationOverlay.ToolMode.NONE
                                else AnnotationOverlay.ToolMode.DRAW
                            )
                        }
                    )
                }
                item {
                    ToolButton(
                        icon = Icons.Default.HighlightAlt,
                        label = stringResource(R.string.highlight),
                        isActive = toolMode == AnnotationOverlay.ToolMode.HIGHLIGHT,
                        onClick = {
                            onSetToolMode(
                                if (toolMode == AnnotationOverlay.ToolMode.HIGHLIGHT)
                                    AnnotationOverlay.ToolMode.NONE
                                else AnnotationOverlay.ToolMode.HIGHLIGHT
                            )
                        }
                    )
                }
                item {
                    ToolButton(
                        icon = Icons.Default.TextFields,
                        label = stringResource(R.string.text),
                        isActive = toolMode == AnnotationOverlay.ToolMode.TEXT,
                        onClick = {
                            onSetToolMode(
                                if (toolMode == AnnotationOverlay.ToolMode.TEXT)
                                    AnnotationOverlay.ToolMode.NONE
                                else AnnotationOverlay.ToolMode.TEXT
                            )
                        }
                    )
                }
                        // Signature
                item {
                    ToolButton(
                        icon = Icons.Default.Create,
                        label = stringResource(R.string.sign),
                        isActive = false,
                        onClick = onRequestSignature
                    )
                }

                // Underline
                item {
                    ToolButton(
                        icon = Icons.Default.FormatUnderlined,
                        label = stringResource(R.string.underline),
                        isActive = toolMode == AnnotationOverlay.ToolMode.UNDERLINE,
                        onClick = {
                            onSetToolMode(
                                if (toolMode == AnnotationOverlay.ToolMode.UNDERLINE)
                                    AnnotationOverlay.ToolMode.NONE
                                else AnnotationOverlay.ToolMode.UNDERLINE
                            )
                        }
                    )
                }

                // Strikethrough
                item {
                    ToolButton(
                        icon = Icons.Default.Remove,
                        label = stringResource(R.string.strike),
                        isActive = toolMode == AnnotationOverlay.ToolMode.STRIKETHROUGH,
                        onClick = {
                            onSetToolMode(
                                if (toolMode == AnnotationOverlay.ToolMode.STRIKETHROUGH)
                                    AnnotationOverlay.ToolMode.NONE
                                else AnnotationOverlay.ToolMode.STRIKETHROUGH
                            )
                        }
                    )
                }

                // Colour swatches
                listOf(
                    0xFF0000FF.toInt(),
                    0xFFFF0000.toInt(),
                    0xFF00AA00.toInt(),
                    0xFF000000.toInt()
                ).forEach { color ->
                    item {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .then(
                                    if (strokeColor == color)
                                        Modifier.border(2.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .clickable { onSetStrokeColor(color) }
                        )
                    }
                }

            }

            // Stroke width slider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.thickness),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(60.dp)
                )
                Slider(
                    value = strokeWidth,
                    onValueChange = onSetStrokeWidth,
                    valueRange = 1f..12f,
                    steps = 10,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(strokeColor),
                        activeTrackColor = Color(strokeColor),
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(strokeColor)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size((strokeWidth * 1.2f).dp.coerceAtMost(22.dp))
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Page navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousPage, enabled = currentPage > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.previous))
                }
                Text(
                    text = "${currentPage + 1} / $pageCount",
                    style = MaterialTheme.typography.bodyMedium
                )
                IconButton(onClick = onNextPage, enabled = currentPage < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.next))
                }
            }
        }
    }
}

@Composable
private fun StatisticsDialog(
    stats: com.pdfallrounder.app.presentation.viewmodel.PDFEditorViewModel.DocStatistics,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.document_statistics), fontWeight = FontWeight.Bold) },
        text = {
            val sizeBuckets = stats.pageSizes.groupBy { (w, h) ->
                when {
                    w <= 595 && h <= 842 -> stringResource(R.string.a4_letter)
                    w <= 420 && h <= 595 -> stringResource(R.string.a5)
                    w <= 841 && h <= 1189 -> stringResource(R.string.a3)
                    else -> stringResource(R.string.custom)
                }
            }

            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                item {
                    StatRow(label = stringResource(R.string.total_pages), value = "${stats.totalPages}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    StatRow(label = stringResource(R.string.characters), value = "%,d".format(stats.totalChars))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    StatRow(label = stringResource(R.string.words), value = "%,d".format(stats.totalWords))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    StatRow(label = stringResource(R.string.sentences), value = "%,d".format(stats.totalSentences))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    // Page size distribution
                    if (sizeBuckets.isNotEmpty()) {
                        Text(
                            stringResource(R.string.page_sizes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        sizeBuckets.forEach { (label, pages) ->
                            StatRow(label = "  $label", value = "${pages.size} page${if (pages.size != 1) "s" else ""}")
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }

                    // Fonts
                    if (stats.fonts.isNotEmpty()) {
                        Text(
                            stringResource(R.string.fonts_used),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        stats.fonts.take(10).forEach { (name, size) ->
                            StatRow(label = "  $name", value = "${size}pt")
                        }
                        if (stats.fonts.size > 10) {
                            StatRow(label = "  + ${stats.fonts.size - 10} more", value = "")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun ThumbnailSidebar(
    thumbnails: List<Bitmap?>,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(120.dp)
            .fillMaxHeight(),
        shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.pages),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, stringResource(R.string.close_thumbnails), modifier = Modifier.size(16.dp))
                }
            }
            HorizontalDivider()

            // Thumbnail list
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(thumbnails) { index, bitmap ->
                    val isCurrent = index == currentPage
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isCurrent)
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                                else
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                            )
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onSelectPage(index) },
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (bitmap != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.page_number, index + 1),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 140.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(80.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatermarkDialog(
    currentPage: Int,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("DRAFT") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_watermark), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.watermark_stamp_hint, currentPage + 1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.watermark_text)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(text) },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun SignatureCaptureDialog(
    onConfirm: (List<Pair<Float, Float>>) -> Unit,
    onDismiss: () -> Unit
) {
    val points = remember { mutableStateListOf<Pair<Float, Float>>() }
    var hasDrawn by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sign_here), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    stringResource(R.string.sign_draw_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    points.clear()
                                    points.add(Pair(offset.x, offset.y))
                                    hasDrawn = true
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    points.add(Pair(
                                        change.position.x,
                                        change.position.y
                                    ))
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (points.size > 1) {
                            val path = Path().apply {
                                points.forEachIndexed { i, (x, y) ->
                                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                                }
                            }
                            drawPath(
                                path,
                                color = Color.Black,
                                style = Stroke(
                                    width = 3f,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (points.isNotEmpty()) {
                        onConfirm(points.toList())
                    }
                },
                enabled = hasDrawn
            ) {
                Text(stringResource(R.string.use_signature))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    points.clear()
                    hasDrawn = false
                }) {
                    Text(stringResource(R.string.clear))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isActive) MaterialTheme.colorScheme.primaryContainer
             else MaterialTheme.colorScheme.surfaceVariant
    val content = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = content, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}
