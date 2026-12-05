package com.pdfallrounder.app.presentation.ui.editor

import com.pdfallrounder.app.R

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as ACanvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.presentation.ui.ad.AdBanner
import com.pdfallrounder.app.presentation.ui.ad.AnchoredBottomBanner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
    onSaveSuccess: () -> Unit = onBack,
    startImagePlacement: Boolean = false,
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
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()

    var pendingTextPosition by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var textInputDialogText by remember { mutableStateOf("") }
    var showSignatureDialog by remember { mutableStateOf(false) }
    // Signature placement state: bitmap + draggable rect in PDF points
    var pendingSignatureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var signaturePlacementRect by remember { mutableStateOf<RectF?>(null) }
    var isPlacingSignature by remember { mutableStateOf(false) }
    // Tilt of the signature in degrees (0..360), applied when the signature is placed.
    var signatureRotation by remember { mutableFloatStateOf(0f) }
    // Image placement: the same move/resize/rotate overlay as signatures, plus a transparency slider.
    var placementIsImage by remember { mutableStateOf(false) }
    var placementOpacity by remember { mutableFloatStateOf(1f) }
    // When the user taps an already-placed image to edit it, keep the original so Cancel restores it.
    var editingOriginalImage by remember { mutableStateOf<com.pdfallrounder.app.domain.model.PDFAnnotation.Image?>(null) }
    var currentRenderTransform by remember { mutableStateOf(RenderTransform()) }
    var showThumbnailsPanel by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showStatisticsDialog by remember { mutableStateOf(false) }
    var showAnnotationsDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var pendingWatermarkText by remember { mutableStateOf<String?>(null) }
    var importExportMessage by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }

    val autoSaveRestoreAvailable by viewModel.autoSaveRestoreAvailable.collectAsState()
    val thumbnails by viewModel.thumbnails.collectAsState()
    val statistics by viewModel.statistics.collectAsState()

    val needsPassword by viewModel.needsPassword.collectAsState()
    val passwordError by viewModel.passwordError.collectAsState()
    val hasPassword by viewModel.hasPassword.collectAsState()

    val context = LocalContext.current
    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val bitmap = decodeImageForPlacement(context, it)
            if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                // Start in the centre of the page; the user can then drag, resize, rotate
                // and set the transparency before tapping Place.
                val pdfW = pageSize.first.toFloat()
                val pdfH = pageSize.second.toFloat()
                val aspect = bitmap.height.toFloat() / bitmap.width.toFloat()
                val drawW = min(pdfW * 0.5f, pdfH * 0.6f / aspect).coerceAtLeast(1f)
                val drawH = drawW * aspect
                val rect = RectF(
                    (pdfW - drawW) / 2f,
                    (pdfH - drawH) / 2f,
                    (pdfW + drawW) / 2f,
                    (pdfH + drawH) / 2f
                )
                viewModel.setToolMode(AnnotationOverlay.ToolMode.NONE)
                editingOriginalImage = null
                pendingSignatureBitmap = bitmap
                signaturePlacementRect = rect
                signatureRotation = 0f
                placementOpacity = 1f
                placementIsImage = true
                isPlacingSignature = true
            }
        }
    }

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

    // "Add image" shortcut: open the image picker once on entry (same path as the toolbar button).
    var startImageHandled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startImagePlacement) {
        if (startImagePlacement && !startImageHandled) {
            startImageHandled = true
            if (isPremium) imagePickerLauncher.launch("image/*") else onUpgrade()
        }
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
                    IconButton(onClick = {
                        if (hasUnsavedChanges) {
                            showExitConfirmDialog = true
                        } else {
                            onBack()
                        }
                    }) {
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
                    },
                    onAddImage = {
                        if (isPremium) {
                            imagePickerLauncher.launch("image/*")
                        } else {
                            onUpgrade()
                        }
                    }
                )
                // Disruptive Ads Compliance: ads NEVER display during active tasks (drawing, highlighting, typing)
                val isActivelyEditing = toolMode != AnnotationOverlay.ToolMode.NONE ||
                        pendingTextPosition != null ||
                        isPlacingSignature
                if (!isPremium && !isActivelyEditing) {
                    AnchoredBottomBanner()
                }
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
                            renderTransform = currentRenderTransform,
                            onTransformChanged = { currentRenderTransform = it },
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
                            onSwipeNext = { viewModel.nextPage() },
                            onSwipePrevious = { viewModel.previousPage() },
                            onTapPage = { tap ->
                                // Tap an image you already placed to move / resize / re-tint it.
                                if (!isPlacingSignature && toolMode == AnnotationOverlay.ToolMode.NONE) {
                                    val (px, py) = currentRenderTransform.screenToPdf(tap)
                                    viewModel.pickUpImageAt(currentPage, px, py)?.let { img ->
                                        editingOriginalImage = img
                                        pendingSignatureBitmap = img.bitmap
                                        signaturePlacementRect = RectF(img.rect)
                                        signatureRotation = 0f
                                        placementOpacity = img.alpha
                                        placementIsImage = true
                                        isPlacingSignature = true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Interactive signature placement directly on the document
                        val signBmp = pendingSignatureBitmap
                        if (isPlacingSignature && signBmp != null) {
                            InteractiveSignatureOverlay(
                                bitmap = signBmp,
                                rect = signaturePlacementRect,
                                pdfPageSize = pageSize,
                                renderTransform = currentRenderTransform,
                                onTapPlace = { tapOffset ->
                                    val (pdfX, pdfY) = currentRenderTransform.screenToPdf(tapOffset)
                                    val aspect = signBmp.height.toFloat() / signBmp.width.toFloat()
                                    val pdfW = pageSize.first.toFloat()
                                    val pdfH = pageSize.second.toFloat()
                                    val defW = min(min(pdfW * 0.35f, 200f), pdfH / aspect).coerceAtLeast(1f)
                                    val defH = defW * aspect
                                    val left = (pdfX - defW / 2f).coerceIn(0f, (pdfW - defW).coerceAtLeast(0f))
                                    val top = (pdfY - defH / 2f).coerceIn(0f, (pdfH - defH).coerceAtLeast(0f))
                                    signaturePlacementRect = RectF(left, top, left + defW, top + defH)
                                },
                                onRectChanged = { signaturePlacementRect = it },
                                rotationDegrees = signatureRotation,
                                onRotationChanged = { signatureRotation = it },
                                opacity = if (placementIsImage) placementOpacity else null,
                                onOpacityChanged = { placementOpacity = it },
                                onConfirm = {
                                    val r = signaturePlacementRect
                                    if (r != null) {
                                        val (rotBmp, rotRect) = rotateSignatureForPlacement(signBmp, r, signatureRotation)
                                        viewModel.addImage(
                                            currentPage, rotBmp, rotRect,
                                            alpha = if (placementIsImage) placementOpacity else 1f
                                        )
                                    }
                                    signatureRotation = 0f
                                    pendingSignatureBitmap = null
                                    signaturePlacementRect = null
                                    isPlacingSignature = false
                                    placementIsImage = false
                                    placementOpacity = 1f
                                    editingOriginalImage = null
                                },
                                onCancel = {
                                    // Cancelling an edit of an existing image puts it back unchanged.
                                    editingOriginalImage?.let { orig ->
                                        viewModel.addImage(orig.pageIndex, orig.bitmap, orig.rect, orig.alpha)
                                    }
                                    editingOriginalImage = null
                                    pendingSignatureBitmap = null
                                    signaturePlacementRect = null
                                    isPlacingSignature = false
                                    signatureRotation = 0f
                                    placementIsImage = false
                                    placementOpacity = 1f
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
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

            // ── Back handler: prompt save before exiting ──
            BackHandler(enabled = hasUnsavedChanges) {
                showExitConfirmDialog = true
            }

            if (showExitConfirmDialog) {
                AlertDialog(
                    onDismissRequest = { showExitConfirmDialog = false },
                    title = { Text(stringResource(R.string.unsaved_changes_found), fontWeight = FontWeight.Bold) },
                    text = { Text(stringResource(R.string.unsaved_annotations_found)) },
                    confirmButton = {
                        Button(onClick = {
                            showExitConfirmDialog = false
                            if (hasPassword) {
                                viewModel.saveWithoutPassword(documentPath) { ok ->
                                    if (ok) onSaveSuccess() else onBack()
                                }
                            } else {
                                viewModel.save(documentPath) { ok ->
                                    if (ok) onSaveSuccess() else onBack()
                                }
                            }
                        }) {
                            Text(stringResource(R.string.save))
                        }
                    },
                    dismissButton = {
                        Row {
                            TextButton(onClick = { showExitConfirmDialog = false }) {
                                Text(stringResource(R.string.cancel))
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = {
                                showExitConfirmDialog = false
                                onBack()
                            }) {
                                Text(
                                    stringResource(R.string.discard),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                )
            }

            // Signature capture dialog
            if (showSignatureDialog) {
                SignatureCaptureDialog(
                    onConfirm = { bitmap ->
                        pendingSignatureBitmap = bitmap
                        signaturePlacementRect = null
                        isPlacingSignature = true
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

            // Watermark dialog → placement overlay
            if (showWatermarkDialog) {
                WatermarkDialog(
                    currentPage = currentPage,
                    onApply = { text ->
                        pendingWatermarkText = text
                        showWatermarkDialog = false
                    },
                    onDismiss = { showWatermarkDialog = false }
                )
            }

            // Watermark placement overlay — drag to position, resize, confirm
            pendingWatermarkText?.let { wmText ->
                PlacementOverlay(
                    pdfPageSize = pageSize,
                    watermarkText = wmText,
                    onConfirm = { rect ->
                        viewModel.addWatermarkAtPosition(currentPage, wmText, rect)
                        pendingWatermarkText = null
                    },
                    onDismiss = { pendingWatermarkText = null },
                    modifier = Modifier.fillMaxSize().zIndex(10f)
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
                                        Icon(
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
                                viewModel.saveWithoutPassword(documentPath) { ok ->
                                    if (ok) onSaveSuccess() else onBack()
                                }
                            } else {
                                viewModel.save(documentPath) { ok ->
                                    if (ok) onSaveSuccess() else onBack()
                                }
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
    renderTransform: RenderTransform,
    onTransformChanged: (RenderTransform) -> Unit,
    modifier: Modifier = Modifier,
    onStrokeCompleted: (List<Pair<Float, Float>>) -> Unit,
    onHighlightCompleted: (RectF) -> Unit,
    onUnderlineCompleted: (RectF) -> Unit = {},
    onStrikethroughCompleted: (RectF) -> Unit = {},
    onTextPlaced: (Pair<Float, Float>) -> Unit = {},
    onSwipeNext: () -> Unit = {},
    onSwipePrevious: () -> Unit = {},
    onTapPage: (Offset) -> Unit = {}
) {
    Box(modifier = modifier) {
        // Layer 1: PDF page bitmap with pinch-to-zoom, pan, and page swipe
        ComposePdfPage(
            bitmap = bitmap,
            modifier = Modifier.fillMaxSize(),
            onTransformChanged = onTransformChanged,
            onSwipeNext = onSwipeNext,
            onSwipePrevious = onSwipePrevious,
            onTap = onTapPage
        )

        // Layer 2: Annotation overlay (draws on top of the PDF)
        val hasAnnotations = annotations.isNotEmpty()
        val toolActive = toolMode != AnnotationOverlay.ToolMode.NONE
        if (hasAnnotations || toolActive) {
            ComposeAnnotationOverlay(
                annotations = annotations,
                toolMode = toolMode,
                pdfPageSize = pdfPageSize,
                renderTransform = renderTransform,
                modifier = Modifier.fillMaxSize(),
                onStrokeCompleted = onStrokeCompleted,
                onHighlightCompleted = onHighlightCompleted,
                onUnderlineCompleted = onUnderlineCompleted,
                onStrikethroughCompleted = onStrikethroughCompleted,
                onTextPlaced = onTextPlaced
            )
        }
    }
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
    onRequestSignature: () -> Unit,
    onAddImage: () -> Unit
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

                // Add Image
                item {
                    ToolButton(
                        icon = Icons.Default.Image,
                        label = stringResource(R.string.image),
                        isActive = false,
                        onClick = onAddImage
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
                    w <= 420 && h <= 595 -> stringResource(R.string.a5)
                    w <= 595 && h <= 842 -> stringResource(R.string.a4_letter)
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
    onConfirm: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var currentStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val hasDrawn = strokes.isNotEmpty() || currentStroke.isNotEmpty()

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
                        .height(200.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentStroke = listOf(Pair(offset.x, offset.y))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentStroke = currentStroke + Pair(change.position.x, change.position.y)
                                },
                                onDragEnd = {
                                    if (currentStroke.isNotEmpty()) {
                                        strokes.add(currentStroke)
                                        currentStroke = emptyList()
                                    }
                                },
                                onDragCancel = {
                                    currentStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
                        for (stroke in allStrokes) {
                            if (stroke.size > 1) {
                                val path = Path().apply {
                                    stroke.forEachIndexed { i, (x, y) ->
                                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                                    }
                                }
                                drawPath(
                                    path,
                                    color = Color.Black,
                                    style = Stroke(
                                        width = 3.5f,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            } else if (stroke.size == 1) {
                                drawCircle(
                                    color = Color.Black,
                                    radius = 2.5f,
                                    center = Offset(stroke[0].first, stroke[0].second)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
                    val bitmap = renderSignatureToBitmap(allStrokes)
                    if (bitmap != null) {
                        onConfirm(bitmap)
                    }
                },
                enabled = hasDrawn
            ) {
                Text(stringResource(R.string.use_signature))
            }
        },
        dismissButton = {
            Row {
                if (strokes.isNotEmpty()) {
                    TextButton(onClick = {
                        strokes.removeAt(strokes.lastIndex)
                    }) {
                        Text(stringResource(R.string.undo))
                    }
                    Spacer(Modifier.width(4.dp))
                }
                TextButton(onClick = {
                    strokes.clear()
                    currentStroke = emptyList()
                }) {
                    Text(stringResource(R.string.clear))
                }
                Spacer(Modifier.width(4.dp))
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

/**
 * Render multi-stroke signature into a trimmed Bitmap with transparent background.
 */
private fun renderSignatureToBitmap(
    strokes: List<List<Pair<Float, Float>>>,
    padding: Int = 20
): Bitmap? {
    val flatPoints = strokes.flatten()
    if (flatPoints.size < 2) return null
    val minX = flatPoints.minOf { it.first }
    val minY = flatPoints.minOf { it.second }
    val maxX = flatPoints.maxOf { it.first }
    val maxY = flatPoints.maxOf { it.second }
    val w = (maxX - minX).toInt().coerceAtLeast(1)
    val h = (maxY - minY).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(
        w + padding * 2, h + padding * 2, Bitmap.Config.ARGB_8888
    )
    val canvas = ACanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (stroke in strokes) {
        if (stroke.size > 1) {
            val path = android.graphics.Path()
            stroke.forEachIndexed { i, (x, y) ->
                val nx = x - minX + padding
                val ny = y - minY + padding
                if (i == 0) path.moveTo(nx, ny) else path.lineTo(nx, ny)
            }
            canvas.drawPath(path, paint)
        } else if (stroke.size == 1) {
            val nx = stroke[0].first - minX + padding
            val ny = stroke[0].second - minY + padding
            canvas.drawCircle(nx, ny, 2.5f, paint)
        }
    }
    return bitmap
}

/**
 * In-situ overlay for signature placement directly on the PDF document.
 * Step 1: User taps document to place at desired location.
 * Step 2: Bounding box appears in-situ with reposition drag, corner resize, and Place/Cancel buttons.
 * Tapping outside the bounding box or tapping Place fixes the signature onto the document.
 */
@Composable
private fun InteractiveSignatureOverlay(
    bitmap: Bitmap,
    rect: RectF?,
    pdfPageSize: Pair<Int, Int>,
    renderTransform: RenderTransform,
    onTapPlace: (Offset) -> Unit,
    onRectChanged: (RectF) -> Unit,
    rotationDegrees: Float = 0f,
    onRotationChanged: (Float) -> Unit = {},
    /** Image opacity 0..1. When null (signatures) no transparency slider is shown. */
    opacity: Float? = null,
    onOpacityChanged: (Float) -> Unit = {},
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val latestRect by androidx.compose.runtime.rememberUpdatedState(rect)
    val latestRotation by androidx.compose.runtime.rememberUpdatedState(rotationDegrees)
    val latestTransform by androidx.compose.runtime.rememberUpdatedState(renderTransform)
    val pdfW = pdfPageSize.first.toFloat()
    val pdfH = pdfPageSize.second.toFloat()

    if (rect == null) {
        // Step 1: Tap to place on document
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        onTapPlace(tapOffset)
                    }
                }
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 6.dp,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Create,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.tap_to_place_signature),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(12.dp))
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.cancel),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    } else {
        // Step 2: Placed on document — position, resize, and fix
        val screenTL = renderTransform.pdfToScreen(rect.left, rect.top)
        val screenBR = renderTransform.pdfToScreen(rect.right, rect.bottom)
        val boxW = (screenBR.x - screenTL.x).coerceAtLeast(30f)
        val boxH = (screenBR.y - screenTL.y).coerceAtLeast(20f)
        val aspect = bitmap.height.toFloat() / bitmap.width.toFloat()

        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(screenTL.x.roundToInt(), screenTL.y.roundToInt()) }
                    .size(
                        width = with(density) { boxW.toDp() },
                        height = with(density) { boxH.toDp() }
                    )
                    .graphicsLayer { rotationZ = rotationDegrees }
                    .drawBehind {
                        drawRect(
                            color = androidx.compose.ui.graphics.Color(0xFF1976D2),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 6f))
                            )
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val rect = latestRect ?: return@detectDragGestures
                            val s = latestTransform.scale.coerceAtLeast(0.01f)
                            // Pointer deltas arrive in the box's rotated frame; turn them back into page space.
                            val rad = Math.toRadians(latestRotation.toDouble())
                            val cosA = kotlin.math.cos(rad).toFloat()
                            val sinA = kotlin.math.sin(rad).toFloat()
                            val dxScreen = dragAmount.x * cosA - dragAmount.y * sinA
                            val dyScreen = dragAmount.x * sinA + dragAmount.y * cosA
                            val dxPdf = dxScreen / s
                            val dyPdf = dyScreen / s
                            val w = rect.width()
                            val h = rect.height()
                            val newL = (rect.left + dxPdf).coerceIn(0f, (pdfW - w).coerceAtLeast(0f))
                            val newT = (rect.top + dyPdf).coerceIn(0f, (pdfH - h).coerceAtLeast(0f))
                            onRectChanged(RectF(newL, newT, newL + w, newT + h))
                        }
                    }
            ) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = if (opacity != null) "Image" else "Signature",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                        .graphicsLayer { alpha = (opacity ?: 1f).coerceIn(0f, 1f) }
                )

                // Corner resize handle at bottom-right
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val rect = latestRect ?: return@detectDragGestures
                                val s = latestTransform.scale.coerceAtLeast(0.01f)
                                val delta = (dragAmount.x + dragAmount.y * aspect) / (1f + aspect * aspect) / s
                                val maxW = min(pdfW - rect.left, (pdfH - rect.top) / aspect).coerceAtLeast(1f)
                                val newW = (rect.width() + delta).coerceIn(min(30f, maxW), maxW)
                                onRectChanged(RectF(rect.left, rect.top, rect.left + newW, rect.top + newW * aspect))
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.OpenInFull,
                        contentDescription = "Resize",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

            }

            // Rotation handle: a knob above the signature. Drag it around the centre to tilt
            // the signature to any angle (full 360°). Snaps to 0/90/180/270 within 4°.
            val centerX = screenTL.x + boxW / 2f
            val centerY = screenTL.y + boxH / 2f
            val knobRadiusPx = with(density) { 20.dp.toPx() }
            val knobDistPx = boxH / 2f + with(density) { 36.dp.toPx() }
            val knobRad = Math.toRadians(rotationDegrees.toDouble())
            val knobCx = centerX + (knobDistPx * kotlin.math.sin(knobRad)).toFloat()
            val knobCy = centerY - (knobDistPx * kotlin.math.cos(knobRad)).toFloat()
            // Thin guide line from the signature centre to the knob
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = androidx.compose.ui.graphics.Color(0xFF1976D2),
                    start = Offset(centerX, centerY),
                    end = Offset(knobCx, knobCy),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset((knobCx - knobRadiusPx).roundToInt(), (knobCy - knobRadiusPx).roundToInt()) }
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
                    .pointerInput(Unit) {
                        var pointer = Offset.Zero
                        detectDragGestures(
                            onDragStart = { start ->
                                // Absolute position of the touch, measured in the overlay's frame.
                                val r = Math.toRadians(latestRotation.toDouble())
                                val kx = centerX + (knobDistPx * kotlin.math.sin(r)).toFloat()
                                val ky = centerY - (knobDistPx * kotlin.math.cos(r)).toFloat()
                                pointer = Offset(kx - knobRadiusPx + start.x, ky - knobRadiusPx + start.y)
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            pointer += dragAmount
                            val deg = Math.toDegrees(
                                kotlin.math.atan2(
                                    (pointer.x - centerX).toDouble(),
                                    (centerY - pointer.y).toDouble()
                                )
                            ).toFloat()
                            onRotationChanged(snapSignatureAngle(normalizeAngle(deg)))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.RotateRight,
                    contentDescription = stringResource(R.string.rotate_signature),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Transparency slider (images only): 0% = solid, 90% = almost see-through.
            if (opacity != null) {
                val transparencyPct = ((1f - opacity) * 100f).roundToInt()
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = 104.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.image_transparency),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = 1f - opacity,
                            onValueChange = { t -> onOpacityChanged((1f - t).coerceIn(0.1f, 1f)) },
                            valueRange = 0f..0.9f,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text(
                            text = "$transparencyPct%",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.width(44.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End
                        )
                    }
                }
            }

            // Quick tilt controls: left / right 15°, angle readout, reset
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shadowElevation = 6.dp,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = { onRotationChanged(normalizeAngle(rotationDegrees - 15f)) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = stringResource(R.string.tilt_left), modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "${rotationDegrees.roundToInt()}°",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.width(48.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    IconButton(onClick = { onRotationChanged(normalizeAngle(rotationDegrees + 15f)) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = stringResource(R.string.tilt_right), modifier = Modifier.size(20.dp))
                    }
                    TextButton(onClick = { onRotationChanged(0f) }, enabled = rotationDegrees != 0f) {
                        Text(stringResource(R.string.reset_tilt), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            // Keep actions inside the full-screen overlay so they remain tappable.
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = onConfirm,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.place), style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.cancel),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
        }
    }
}


/**
 * Decode a picked image, scaling very large photos down (longest side ≤ 2048 px) so placing
 * them can't run the app out of memory. Also respects the photo's EXIF rotation.
 */
private fun decodeImageForPlacement(context: android.content.Context, uri: android.net.Uri): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 2048 || bounds.outHeight / (sample * 2) >= 2048) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    val degrees = try {
        context.contentResolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    } catch (e: Exception) { 0f }
    if (decoded != null && degrees != 0f) {
        val m = android.graphics.Matrix().apply { postRotate(degrees) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
    } else decoded
} catch (e: Exception) {
    android.util.Log.w("PDFEditor", "Could not open picked image: ${e.message}")
    null
}

/** Normalise any angle into the range [0, 360). */
private fun normalizeAngle(deg: Float): Float {
    val m = deg % 360f
    return if (m < 0f) m + 360f else m
}

/** Snap to the nearest right angle when within 4°, so straight signatures are easy to get back. */
private fun snapSignatureAngle(deg: Float): Float {
    for (target in floatArrayOf(0f, 90f, 180f, 270f, 360f)) {
        if (kotlin.math.abs(deg - target) <= 4f) return if (target == 360f) 0f else target
    }
    return deg
}

/**
 * Bake the user's tilt into the signature so it is saved into the PDF exactly as shown.
 * The bitmap is rotated on a transparent canvas and the target rect grows to the rotated
 * bounding box while keeping the same centre point on the page.
 */
internal fun rotateSignatureForPlacement(bitmap: Bitmap, rect: RectF, degrees: Float): Pair<Bitmap, RectF> {
    val deg = normalizeAngle(degrees)
    if (deg == 0f) return bitmap to rect
    val matrix = android.graphics.Matrix().apply { postRotate(deg) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    val rad = Math.toRadians(deg.toDouble())
    val c = kotlin.math.abs(kotlin.math.cos(rad)).toFloat()
    val sn = kotlin.math.abs(kotlin.math.sin(rad)).toFloat()
    val w = rect.width()
    val h = rect.height()
    val newW = w * c + h * sn
    val newH = w * sn + h * c
    val cx = rect.centerX()
    val cy = rect.centerY()
    return rotated to RectF(cx - newW / 2f, cy - newH / 2f, cx + newW / 2f, cy + newH / 2f)
}
