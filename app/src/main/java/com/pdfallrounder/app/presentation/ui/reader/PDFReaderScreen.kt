package com.pdfallrounder.app.presentation.ui.reader

import com.pdfallrounder.app.R
import com.pdfallrounder.app.features.TranslationFeatureLauncher
import com.pdfallrounder.app.presentation.ui.components.GoToPageDialog

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.flow.first
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Translate
import android.graphics.Bitmap
import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import com.pdfallrounder.app.domain.model.FormField
import com.pdfallrounder.app.domain.model.FormFieldType
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.pdfallrounder.app.data.local.preferences.ReaderBackground
import com.pdfallrounder.app.presentation.viewmodel.Metadata
import com.pdfallrounder.app.presentation.viewmodel.OutlineItem
import com.pdfallrounder.app.presentation.viewmodel.ReflowLine
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.presentation.viewmodel.PDFReaderViewModel
import kotlinx.coroutines.launch
import com.pdfallrounder.app.presentation.ui.ad.AdBanner
import com.pdfallrounder.app.presentation.ui.ad.AnchoredBottomBanner
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QueryStats

/**
 * Full-screen PDF reader with page navigation, zoom controls, and text search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PDFReaderScreen(
    documentPath: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isPremium: Boolean = true,
    onUpgrade: () -> Unit = {},
    openForms: Boolean = false,
    viewModel: PDFReaderViewModel = viewModel()
) {
    val currentPage by viewModel.currentPage.collectAsState()
    val pageCount by viewModel.pageCount.collectAsState()
    val pageBitmap by viewModel.pageBitmap.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val currentSearchResultIdx by viewModel.currentSearchResult.collectAsState()
    val searchHighlightRects by viewModel.searchHighlightRects.collectAsState()

    val globalSearchQuery by viewModel.globalSearchQuery.collectAsState()
    val globalSearchResults by viewModel.globalSearchResults.collectAsState()
    val isGlobalSearchActive by viewModel.isGlobalSearchActive.collectAsState()
    val isGlobalSearching by viewModel.isGlobalSearching.collectAsState()

    val isBookmarked by viewModel.isBookmarked.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()

    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val speechSpeed by viewModel.speechSpeed.collectAsState()
    val outline by viewModel.outline.collectAsState()
    val metadata by viewModel.metadata.collectAsState()

    var showBookmarksDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showOutlineDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showMetadataDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showStatsDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showShareSheet by remember { androidx.compose.runtime.mutableStateOf(false) }
    var showThumbnailsPanel by remember { androidx.compose.runtime.mutableStateOf(false) }
    val context = LocalContext.current
    val activity = remember(context) {
        var current = context
        while (current is ContextWrapper && current !is Activity) current = current.baseContext
        current as? Activity
    }
    var readerBrightness by remember { mutableStateOf(1f) }
    DisposableEffect(activity) {
        val previousBrightness = activity?.window?.attributes?.screenBrightness
        onDispose {
            if (activity != null && previousBrightness != null) {
                activity.window.attributes = activity.window.attributes.apply { screenBrightness = previousBrightness }
            }
        }
    }
    val thumbnails by viewModel.thumbnails.collectAsState()
    val isReflowActive by viewModel.isReflowActive.collectAsState()
    val reflowLines by viewModel.reflowLines.collectAsState()
    val isReflowing by viewModel.isReflowing.collectAsState()
    val pageStats by viewModel.pageStats.collectAsState()
    val totalStats by viewModel.totalStats.collectAsState()
    val formFields by viewModel.formFields.collectAsState()
    val selectedFormField by viewModel.selectedFormField.collectAsState()
    val hasFormFields by viewModel.hasFormFields.collectAsState()
    var formEditText by remember { mutableStateOf("") }
    val extractedImages by viewModel.extractedImages.collectAsState()
    val isExtracting by viewModel.isExtracting.collectAsState()
    var showImageExtractionDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var isImmersiveMode by remember { mutableStateOf(false) }
    // The page always fills the whole screen; toolbars float over it and hide themselves.
    var chromeVisible by remember { mutableStateOf(true) }
    var chromeTouch by remember { mutableStateOf(0) }
    val toggleChrome: () -> Unit = { chromeVisible = !chromeVisible; chromeTouch++ }
    HideSystemBars()
    var translateState by remember { mutableStateOf<TranslationFeatureLauncher.State?>(null) }
    val haptic = LocalHapticFeedback.current

    // On-demand translation module status (install progress / failure).
    when (translateState) {
        TranslationFeatureLauncher.State.DOWNLOADING -> {
            AlertDialog(
                onDismissRequest = { translateState = null },
                title = { Text(stringResource(R.string.translate_page)) },
                text = { Text(stringResource(R.string.downloading_translation_module)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { translateState = null }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }
        TranslationFeatureLauncher.State.FAILED -> {
            AlertDialog(
                onDismissRequest = { translateState = null },
                title = { Text(stringResource(R.string.translate_page)) },
                text = { Text(stringResource(R.string.translation_module_failed)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { translateState = null }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }
        TranslationFeatureLauncher.State.LAUNCHED -> translateState = null
        null -> Unit
    }
    // Form field edit dialog (shown when user taps a form field)
    if (selectedFormField != null) {
        val field = selectedFormField!!
        AlertDialog(
            onDismissRequest = { viewModel.clearSelectedFormField() },
            title = { Text(field.name, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "${field.type.name.lowercase().replaceFirstChar { it.uppercase() }} field",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    when (field.type) {
                        FormFieldType.TEXT -> {
                            OutlinedTextField(
                                value = formEditText.ifEmpty { field.value },
                                onValueChange = { formEditText = it },
                                label = { Text(stringResource(R.string.value)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        FormFieldType.BUTTON -> {
                            Text(
                                stringResource(R.string.checkbox_value, if (field.value == "Yes") stringResource(R.string.checked) else stringResource(R.string.unchecked)),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        FormFieldType.CHOICE -> {
                            Text(
                                stringResource(R.string.current_selection, field.value.ifBlank { stringResource(R.string.none) }),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        FormFieldType.UNKNOWN -> {
                            Text(
                                stringResource(R.string.unsupported_field_type),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                when (field.type) {
                    FormFieldType.TEXT -> {
                        TextButton(
                            onClick = {
                                viewModel.setFormFieldValue(field, formEditText.ifEmpty { field.value })
                                formEditText = ""
                            }
                        ) {
                            Text(stringResource(R.string.apply))
                        }
                    }
                    FormFieldType.BUTTON -> {
                        // Toggle checkbox state
                        val newVal = if (field.value == "Yes") "Off" else "Yes"
                        TextButton(onClick = {
                            viewModel.setFormFieldValue(field, newVal)
                        }) {
                            Text(if (field.value == "Yes") stringResource(R.string.uncheck) else stringResource(R.string.check))
                        }
                    }
                    else -> {}
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearSelectedFormField(); formEditText = "" }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Reader background from preferences
    val themePrefs = remember { com.pdfallrounder.app.data.local.preferences.ThemePreferences(context) }
    val readerBackground by themePrefs.readerBackgroundFlow
        .collectAsState(initial = ReaderBackground.WHITE)

    val readerBgColor = when (readerBackground) {
        ReaderBackground.WHITE -> Color(0xFFE8E0D8)  // Warm paper
        ReaderBackground.SEPIA -> Color(0xFFF5E6CA)   // Sepia tone
        ReaderBackground.DARK -> Color(0xFF1E1E1E)     // Dark gray
        ReaderBackground.AMOLED -> Color(0xFF000000)   // Pure black
    }

    val isNightMode = readerBackground == ReaderBackground.DARK || readerBackground == ReaderBackground.AMOLED

    val needsPassword by viewModel.needsPassword.collectAsState()
    val passwordError by viewModel.passwordError.collectAsState()

    // Password dialog
    var passwordInput by remember { mutableStateOf("") }
    if (needsPassword) {
        AlertDialog(
            onDismissRequest = { viewModel.cancelPassword() },
            title = { Text(stringResource(R.string.password_required), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.password_protected_prompt),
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
                TextButton(onClick = {
                    viewModel.cancelPassword()
                    onBack()
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Open document on first composition
    androidx.compose.runtime.LaunchedEffect(documentPath) {
        viewModel.openDocument(documentPath)
    }

    // "Fill form" shortcut: once the first page is up, tell the user if there is nothing to fill.
    // Fields are tapped directly on the page, so no extra form UI needs opening.
    val formSnackbarHostState = remember { SnackbarHostState() }
    val noFieldsMessage = stringResource(R.string.fill_form_no_fields)
    androidx.compose.runtime.LaunchedEffect(openForms, documentPath) {
        if (openForms) {
            viewModel.pageBitmap.first { it != null }
            kotlinx.coroutines.delay(600) // form fields load right after the first render
            if (!viewModel.hasFormFields.value) {
                formSnackbarHostState.showSnackbar(noFieldsMessage)
            }
        }
    }

    // Auto-hide the floating toolbars after a few seconds of no interaction, unless a menu,
    // search or read-aloud is in use.
    androidx.compose.runtime.LaunchedEffect(chromeVisible, chromeTouch, showMenu, isSearchActive, isSpeaking) {
        if (chromeVisible && !showMenu && !isSearchActive && !isSpeaking) {
            kotlinx.coroutines.delay(4000)
            chromeVisible = false
        }
    }

    Scaffold(
        containerColor = readerBgColor,
        snackbarHost = { SnackbarHost(formSnackbarHostState) },
        topBar = {
            AnimatedVisibility(
                visible = !isImmersiveMode && chromeVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) { Column {
                TopAppBar(
                    title = {
                        Text(
                            text = if (pageCount > 0) stringResource(R.string.page_indicator, currentPage + 1, pageCount) else stringResource(R.string.reader),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack() 
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    },
                    actions = {
                        // Bookmark toggle
                        IconButton(onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleBookmark() 
                        }) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = if (isBookmarked) stringResource(R.string.remove_bookmark) else stringResource(R.string.bookmark_this_page),
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Search current page
                        IconButton(onClick = { viewModel.toggleSearch() }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = if (isSearchActive) stringResource(R.string.close_search) else stringResource(R.string.search_in_page)
                            )
                        }

                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, stringResource(R.string.more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                // ... (Dropdown items)

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.bookmarks)) },
                                    onClick = { showMenu = false; showBookmarksDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Bookmarks, null) }
                                )
                                if (outline.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.table_of_contents)) },
                                        onClick = { showMenu = false; showOutlineDialog = true },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Toc, null) }
                                    )
                                }

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.extract_images)) },
                                    onClick = { showMenu = false; viewModel.extractImagesFromCurrentPage(); showImageExtractionDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Image, null) }
                                )
                                if (metadata != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.document_info)) },
                                        onClick = { showMenu = false; showMetadataDialog = true },
                                        leadingIcon = { Icon(Icons.Default.Info, null) }
                                    )
                                }

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.statistics)) },
                                    onClick = { showMenu = false; viewModel.computeStats(); showStatsDialog = true },
                                    leadingIcon = { Icon(Icons.Default.QueryStats, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(if (isSpeaking) stringResource(R.string.stop_reading) else stringResource(R.string.read_aloud)) },
                                    onClick = { showMenu = false; viewModel.toggleSpeech() },
                                    leadingIcon = { Icon(if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.translate_page)) },
                                    onClick = {
                                        showMenu = false
                                        TranslationFeatureLauncher.openTranslation(
                                            context,
                                            viewModel.getCurrentPageText(),
                                            onState = { translateState = it }
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Default.Translate, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.search_all_pages)) },
                                    onClick = { showMenu = false; viewModel.openGlobalSearch() },
                                    leadingIcon = { Icon(Icons.Default.Pageview, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(if (isReflowActive) stringResource(R.string.exit_reflow) else stringResource(R.string.text_reflow)) },
                                    onClick = { showMenu = false; viewModel.toggleReflow() },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.TextSnippet, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(if (showThumbnailsPanel) stringResource(R.string.hide_thumbnails) else stringResource(R.string.show_thumbnails)) },
                                    onClick = { showMenu = false; showThumbnailsPanel = !showThumbnailsPanel },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ViewSidebar, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(if (isImmersiveMode) "Exit fullscreen" else stringResource(R.string.fullscreen)) },
                                    onClick = { showMenu = false; isImmersiveMode = !isImmersiveMode },
                                    leadingIcon = { Icon(
                                        if (isImmersiveMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                        null
                                    ) }
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.go_to_page)) },
                                    onClick = { showMenu = false; showGoToPageDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Pageview, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.print_pdf)) },
                                    onClick = { showMenu = false; PrintPdfHelper.printPdf(context, documentPath, documentPath.substringAfterLast('/')) },
                                    leadingIcon = { Icon(Icons.Default.Share, null) }
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share)) },
                                    onClick = { showMenu = false; showShareSheet = true },
                                    leadingIcon = { Icon(Icons.Default.Share, null) }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        // Translucent so the full-screen page shows through.
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            } }
        },
        bottomBar = {
            Column {
            AnimatedVisibility(
                visible = !isImmersiveMode && chromeVisible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) { Column {
                // TTS mini-player (visible when speaking)
                if (isSpeaking) {
                    TTSSpeedBar(
                        speed = speechSpeed,
                        onSpeedChange = { viewModel.setSpeechSpeed(it) },
                        onStop = { viewModel.stopSpeaking() }
                    )
                }

                // Page navigation bar
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        // Zoom indicator
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val zoomLevel = viewModel.zoom.collectAsState()
                            Text(
                                text = "${(zoomLevel.value * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Previous page
                            IconButton(
                                onClick = { viewModel.previousPage() },
                                enabled = currentPage > 0
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.previous_page)
                                )
                            }

                            // Page slider
                            if (pageCount > 1) {
                                Slider(
                                    value = (currentPage + 1).toFloat(),
                                    onValueChange = {
                                        viewModel.goToPage(it.toInt() - 1)
                                    },
                                    valueRange = 1f..pageCount.coerceAtLeast(1).toFloat(),
                                    steps = 0,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }

                            // Next page
                            IconButton(
                                onClick = { viewModel.nextPage() },
                                enabled = currentPage < pageCount - 1
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = stringResource(R.string.next_page)
                                )
                            }
                        }
                    }
                }

            } }
                // Securely anchored bottom banner: zero overlap with navigation controls
                if (!isPremium) {
                    AnchoredBottomBanner()
                }
            }
        },
        modifier = modifier
    ) { padding ->
        // Content ignores the bar padding on purpose: the page uses the whole screen and the
        // translucent toolbars float on top of it.
        Box(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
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

            // ── PDF page area ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(readerBgColor)
            ) {
                when {
                    isReflowActive -> {
                        TextReflowPanel(
                            lines = reflowLines,
                            isLoading = isReflowing,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    isLoading && pageBitmap == null -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    error != null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Pageview,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = error ?: stringResource(R.string.unknown_error),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    else -> {
                        if (isImmersiveMode) {
                            // Immersive reader mode — auto-hiding bars, tap-to-toggle
                            com.pdfallrounder.app.presentation.ui.reader.ImmersiveReaderOverlay(
                                currentPage = currentPage,
                                totalPages = pageCount,
                                brightness = readerBrightness,
                                isFullScreen = true,
                                onBack = { isImmersiveMode = false },
                                onBrightnessChange = { value ->
                                    readerBrightness = value
                                    activity?.window?.let { window ->
                                        window.attributes = window.attributes.apply { screenBrightness = value }
                                    }
                                },
                                onToggleFullScreen = { isImmersiveMode = false },
                                onPageJump = { viewModel.goToPage(it) },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                PDFPageView(
                                    bitmap = pageBitmap,
                                    highlightRects = searchHighlightRects,
                                    currentHighlightIndex = currentSearchResultIdx,
                                    onZoomChanged = { zoom -> viewModel.setZoom(zoom) },
                                    nightMode = isNightMode,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PDFPageView(
                                bitmap = pageBitmap,
                                highlightRects = searchHighlightRects,
                                currentHighlightIndex = currentSearchResultIdx,
                                onZoomChanged = { zoom -> viewModel.setZoom(zoom) },
                                nightMode = isNightMode,
                                onTap = toggleChrome,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Form field overlays — draw highlights + handle taps
                            val currentBmp = pageBitmap
                            if (hasFormFields && currentBmp != null) {
                                val bmpW = currentBmp.width.toFloat()
                                val bmpH = currentBmp.height.toFloat()

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(formFields) {
                                            detectTapGestures { tapOffset ->
                                                val tapX = tapOffset.x / size.width * bmpW
                                                val tapY = tapOffset.y / size.height * bmpH
                                                val tappedField = formFields.find { f ->
                                                    tapX >= f.rect.left && tapX <= f.rect.right &&
                                                    tapY >= f.rect.top && tapY <= f.rect.bottom
                                                }
                                                if (tappedField != null) {
                                                    viewModel.selectFormField(tappedField)
                                                } else {
                                                    toggleChrome()
                                                }
                                            }
                                        }
                                ) {
                                    for (field in formFields) {
                                        val sx = field.rect.left / bmpW * size.width
                                        val sy = field.rect.top / bmpH * size.height
                                        val sw = (field.rect.right - field.rect.left) / bmpW * size.width
                                        val sh = (field.rect.bottom - field.rect.top) / bmpH * size.height

                                        drawRect(
                                            color = androidx.compose.ui.graphics.Color(0x336060FF),
                                            topLeft = androidx.compose.ui.geometry.Offset(sx, sy),
                                            size = androidx.compose.ui.geometry.Size(sw, sh)
                                        )
                                        drawRect(
                                            color = androidx.compose.ui.graphics.Color(0xFF4040FF),
                                            topLeft = androidx.compose.ui.geometry.Offset(sx, sy),
                                            size = androidx.compose.ui.geometry.Size(sw, sh),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                                        )
                                    }
                                }
                            }
                        }
                        } // end else (non-immersive mode)
                    }
                }
            }

            // ── Search bar overlay ──
            AnimatedVisibility(
                visible = isSearchActive,
                enter = slideInVertically() + fadeIn(),
                exit = slideOutVertically() + fadeOut()
            ) {
                SearchBar(
                    query = searchQuery,
                    resultCount = searchResults.size,
                    currentIndex = currentSearchResultIdx,
                    onQueryChange = { viewModel.search(it) },
                    onNext = { viewModel.nextSearchResult() },
                    onPrevious = { viewModel.previousSearchResult() },
                    onClearSearch = { viewModel.toggleSearch() }
                )
            }

            // ── Outline dialog ──
            if (showOutlineDialog) {
                OutlineDialog(
                    outline = outline,
                    onSelectPage = { page ->
                        showOutlineDialog = false
                        viewModel.goToPage(page)
                    },
                    onDismiss = { showOutlineDialog = false }
                )
            }

            // ── Metadata dialog ──
            val currentMetadata = metadata
            if (showMetadataDialog && currentMetadata != null) {
                MetadataDialog(
                    metadata = currentMetadata,
                    onDismiss = { showMetadataDialog = false }
                )
            }

            if (showGoToPageDialog && pageCount > 0) {
                GoToPageDialog(
                    totalPages = pageCount,
                    currentPage = currentPage,
                    onDismiss = { showGoToPageDialog = false },
                    onGoToPage = { page ->
                        viewModel.goToPage(page)
                        showGoToPageDialog = false
                    }
                )
            }

            // ── Share dialog ──
            val shareScope = rememberCoroutineScope()
            if (showShareSheet) {
                ShareExportDialog(
                    onPrint = {
                        showShareSheet = false
                        viewModel.printDocument(context)
                    },
                    onExportPng = {
                        showShareSheet = false
                        shareScope.launch {
                            val pngBytes = viewModel.exportCurrentPageAsPng()
                            if (pngBytes != null) {
                                shareBytes(context, pngBytes, "page_${currentPage + 1}.png", "image/png")
                            }
                        }
                    },
                    onExportPdf = {
                        showShareSheet = false
                        shareScope.launch {
                            val pdfPath = viewModel.exportDocumentAsPdf()
                            if (pdfPath != null) {
                                shareFile(context, pdfPath, "application/pdf")
                            }
                        }
                    },
                    onExportWord = {
                        // PDF → Word conversion is a premium feature
                        if (!isPremium) {
                            showShareSheet = false
                            onUpgrade()
                        } else {
                            showShareSheet = false
                            shareScope.launch {
                                val wordPath = viewModel.exportDocumentAsWord()
                                if (wordPath != null) {
                                    shareFile(
                                        context, wordPath,
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    )
                                }
                            }
                        }
                    },
                    onExportText = {
                        showShareSheet = false
                        shareScope.launch {
                            val textPath = viewModel.exportDocumentAsText()
                            if (textPath != null) {
                                shareFile(context, textPath, "text/plain")
                            }
                        }
                    },
                    onDismiss = { showShareSheet = false }
                )
            }

            // ── Extracted images dialog ──
            val imgShareScope = rememberCoroutineScope()
            if (showImageExtractionDialog) {
                ExtractedImagesDialog(
                    images = extractedImages,
                    isLoading = isExtracting,
                    onSaveSingle = { img ->
                        imgShareScope.launch {
                            val path = viewModel.saveExtractedImage(img)
                            if (path != null) {
                                shareFile(context, path, "image/png")
                            }
                        }
                    },
                    onDismiss = {
                        showImageExtractionDialog = false
                        viewModel.clearExtractedImages()
                    }
                )
            }

            // ── Stats dialog ──
            if (showStatsDialog) {
                StatsDialog(
                    pageStats = pageStats,
                    totalStats = totalStats,
                    pageCount = pageCount,
                    currentPage = currentPage,
                    onDismiss = { showStatsDialog = false }
                )
            }

            // ── Global search dialog ──
            val gsQuery = globalSearchQuery
            if (isGlobalSearchActive) {
                GlobalSearchDialog(
                    query = gsQuery,
                    results = globalSearchResults,
                    isSearching = isGlobalSearching,
                    onQueryChange = { viewModel.searchAllPages(it) },
                    onSelectResult = { match ->
                        viewModel.goToGlobalSearchResult(match)
                    },
                    onDismiss = { viewModel.closeGlobalSearch() }
                )
            }

            // ── Bookmarks list dialog ──
            if (showBookmarksDialog) {
                BookmarkListDialog(
                    bookmarks = bookmarks,
                    onSelectPage = { page ->
                        showBookmarksDialog = false
                        viewModel.goToBookmark(page)
                    },
                    onDismiss = { showBookmarksDialog = false },
                    onRemove = { bookmark ->
                        viewModel.removeBookmarkAt(bookmark.documentPath, bookmark.pageIndex)
                    }
                )
            }
        }

            // One translucent button floats over the full-screen page while the toolbars are
            // hidden; tapping it (or tapping the page) brings all reader tools back.
            AnimatedVisibility(
                visible = !chromeVisible && !isImmersiveMode,
                enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (isPremium) 24.dp else 80.dp)
            ) {
                FloatingToolsMenu(
                    expanded = false,
                    onExpandedChange = { chromeVisible = true; chromeTouch++ },
                    tools = emptyList(),
                    openLabel = stringResource(R.string.viewer_tools),
                    closeLabel = stringResource(R.string.viewer_close_tools)
                )
            }
        } // end full-screen Box
    }
}

@Composable
private fun SearchBar(
    query: String,
    resultCount: Int,
    currentIndex: Int,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClearSearch: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.search_in_page_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onQueryChange(query) }),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    textStyle = TextStyle(fontSize = 14.sp)
                )

                if (resultCount > 0) {
                    Text(
                        text = "${currentIndex + 1}/$resultCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.primary
                    )

                    IconButton(onClick = onPrevious, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.previous_match),
                            modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.next_match),
                            modifier = Modifier.size(20.dp))
                    }
                }

                IconButton(onClick = onClearSearch) {
                    Icon(Icons.Default.Close, stringResource(R.string.close_search), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun OutlineDialog(
    outline: List<OutlineItem>,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.table_of_contents), fontWeight = FontWeight.Bold) },
        text = {
            if (outline.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_outline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn {
                    items(outline) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (item.pageIndex >= 0)
                                        Modifier.clickable { onSelectPage(item.pageIndex) }
                                    else Modifier
                                )
                                .padding(
                                    start = (8 + item.depth * 16).dp,
                                    end = 8.dp,
                                    top = 8.dp,
                                    bottom = 8.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                tint = if (item.pageIndex >= 0)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { stringResource(R.string.untitled) },
                                    style = if (item.depth == 0)
                                        MaterialTheme.typography.bodyMedium
                                    else
                                        MaterialTheme.typography.bodySmall,
                                    fontWeight = if (item.depth == 0) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                if (item.pageIndex >= 0) {
                                    Text(
                                        text = stringResource(R.string.page_number, item.pageIndex + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
private fun MetadataDialog(
    metadata: Metadata,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.document_info), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                MetadataRow(label = stringResource(R.string.title), value = metadata.title)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                MetadataRow(label = stringResource(R.string.author), value = metadata.author)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                MetadataRow(label = stringResource(R.string.subject), value = metadata.subject)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                MetadataRow(label = stringResource(R.string.keywords), value = metadata.keywords)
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
private fun GlobalSearchDialog(
    query: String,
    results: List<PDFReaderViewModel.GlobalSearchMatch>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectResult: (PDFReaderViewModel.GlobalSearchMatch) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_all_pages), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text(stringResource(R.string.type_to_search_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (isSearching) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (results.isEmpty() && query.isNotBlank()) {
                    Text(
                        stringResource(R.string.no_matches_found),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (results.isNotEmpty()) {
                    Text(
                        "${results.size} match${if (results.size != 1) "es" else ""} found",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Group results by page
                    val grouped = results.groupBy { it.pageIndex }
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        grouped.forEach { (pageIndex, matches) ->
                            item {
                                Text(
                                    stringResource(R.string.page_matches, pageIndex + 1, matches.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            items(matches) { match ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, bottom = 2.dp)
                                        .clickable { onSelectResult(match) },
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.char_range, match.charIndex, match.charIndex + match.charCount),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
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
private fun ShareExportDialog(
    onPrint: () -> Unit = {},
    onExportPng: () -> Unit,
    onExportPdf: () -> Unit,
    onExportWord: () -> Unit = {},
    onExportText: () -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_document), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    stringResource(R.string.export_choice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onPrint),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Pageview, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.print_document), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.print_all_pages_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onExportPng),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Pageview, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.current_page_as_png), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.current_page_png_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onExportPdf),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.full_document_as_pdf), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.full_document_pdf_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onExportWord),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.export_as_word), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.export_word_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onExportText),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.export_as_text), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.export_text_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Share raw bytes as a file via Android ShareSheet. */
private fun shareBytes(
    context: android.content.Context,
    data: ByteArray,
    fileName: String,
    mimeType: String
) {
    try {
        val cacheDir = java.io.File(context.cacheDir, "shared")
        cacheDir.mkdirs()
        val file = java.io.File(cacheDir, fileName)
        file.writeBytes(data)
        shareFile(context, file.absolutePath, mimeType)
    } catch (e: Exception) {
        android.util.Log.w("PDFReaderScreen", "Share failed: ${e.message}")
    }
}

/** Share a file from disk via Android ShareSheet. */
private fun shareFile(
    context: android.content.Context,
    filePath: String,
    mimeType: String
) {
    try {
        val file = java.io.File(filePath)
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            android.content.Intent.createChooser(intent, context.getString(R.string.share_via))
        )
    } catch (e: Exception) {
        android.util.Log.w("PDFReaderScreen", "Share intent failed: ${e.message}")
    }
}

@Composable
private fun MetadataRow(
    label: String,
    value: String?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value ?: stringResource(R.string.not_available),
            style = MaterialTheme.typography.bodyMedium,
            color = if (value != null) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BookmarkListDialog(
    bookmarks: List<com.pdfallrounder.app.data.local.db.BookmarkEntity>,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit,
    onRemove: (com.pdfallrounder.app.data.local.db.BookmarkEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmarks), fontWeight = FontWeight.Bold) },
        text = {
            if (bookmarks.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_bookmarks_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn {
                    items(bookmarks, key = { it.id }) { bookmark ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            onClick = { onSelectPage(bookmark.pageIndex) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bookmark.label.ifBlank { stringResource(R.string.page_number, bookmark.pageIndex + 1) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (bookmark.label.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.page_number, bookmark.pageIndex + 1),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onRemove(bookmark) }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.remove_bookmark),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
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
private fun TTSSpeedBar(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onStop: () -> Unit
) {
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${(speed * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.width(36.dp)
            )
            Slider(
                value = speed,
                onValueChange = onSpeedChange,
                valueRange = 0.5f..2.0f,
                steps = 5,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    activeTrackColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
            Text(
                text = "x$speed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.width(32.dp)
            )
            IconButton(onClick = onStop, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Stop,
                    contentDescription = stringResource(R.string.stop),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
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
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.page_number, index + 1),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 140.dp),
                                    contentScale = ContentScale.Fit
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
private fun TextReflowPanel(
    lines: List<ReflowLine>,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    if (isLoading && lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (lines.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.no_text_content),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .background(Color.White)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            if (line.isParagraphBreak) {
                Spacer(modifier = Modifier.height(12.dp))
            } else {
                // Scale font size relative to a comfortable reading size
                // Base is 16sp; scale by fontSize / 12 (typical body text)
                val baseSp = 16f
                val scaleFactor = (line.fontSize / 12f).coerceIn(0.7f, 2.0f)
                val textSize = (baseSp * scaleFactor).sp

                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = textSize,
                        lineHeight = textSize * 1.5f,
                        fontWeight = if (line.fontSize >= 16f) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = Color(0xFF222222)
                )
            }
        }
    }
}

@Composable
private fun ExtractedImagesDialog(
    images: List<com.pdfallrounder.app.presentation.viewmodel.PDFReaderViewModel.ExtractedImage>,
    isLoading: Boolean,
    onSaveSingle: (com.pdfallrounder.app.presentation.viewmodel.PDFReaderViewModel.ExtractedImage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.extracted_images), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (images.isEmpty()) {
                    Text(
                        stringResource(R.string.no_embedded_images),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "${images.size} image${if (images.size != 1) "s" else ""} found on this page. Tap to save/share.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(images) { index, img ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSaveSingle(img) },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        bitmap = img.bitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.image_index, index + 1),
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(R.string.image_index, index + 1),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "${img.width} × ${img.height} px",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Default.Description,
                                        contentDescription = stringResource(R.string.save_share),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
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
private fun StatsDialog(
    pageStats: com.pdfallrounder.app.presentation.viewmodel.PDFReaderViewModel.PageStats?,
    totalStats: com.pdfallrounder.app.presentation.viewmodel.PDFReaderViewModel.PageStats?,
    pageCount: Int,
    currentPage: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.document_statistics), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                // Current page stats
                Text(
                    stringResource(R.string.page_x_of_y, currentPage + 1, pageCount),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                if (pageStats != null) {
                    StatRow(stringResource(R.string.characters), "${pageStats.charCount}")
                    StatRow(stringResource(R.string.words), "${pageStats.wordCount}")
                    val readingTime = (pageStats.wordCount / 200f).coerceAtLeast(1f).toInt()
                    StatRow(stringResource(R.string.reading_time), stringResource(R.string.reading_time_sec, readingTime))
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                // Estimated totals
                Text(
                    stringResource(R.string.estimated_totals),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                if (totalStats != null) {
                    StatRow(stringResource(R.string.characters), "${totalStats.charCount}")
                    StatRow(stringResource(R.string.words), "${totalStats.wordCount}")
                    val totalReadingTime = (totalStats.wordCount / 200f).coerceAtLeast(1f).toInt()
                    val minutes = totalReadingTime / 60
                    val seconds = totalReadingTime % 60
                    StatRow(
                        stringResource(R.string.reading_time),
                        if (minutes > 0) "~${minutes}m ${seconds}s"
                        else "~${seconds}s"
                    )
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PDFPageView(
    bitmap: Bitmap?,
    highlightRects: List<android.graphics.RectF> = emptyList(),
    currentHighlightIndex: Int = -1,
    onZoomChanged: (Float) -> Unit,
    nightMode: Boolean = false,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (bitmap == null) return

    AndroidView(
        factory = { ctx ->
            PDFView(ctx).apply {
                pageBitmap = bitmap
                this.highlightRects = highlightRects
                this.currentHighlightIndex = currentHighlightIndex
                this.onZoomChanged = { zoom -> onZoomChanged(zoom) }
                this.nightMode = nightMode
                this.onSingleTap = { onTap() }
            }
        },
        update = { view ->
            view.pageBitmap = bitmap
            view.highlightRects = highlightRects
            view.currentHighlightIndex = currentHighlightIndex
            view.onZoomChanged = { zoom -> onZoomChanged(zoom) }
            view.nightMode = nightMode
            view.onSingleTap = { onTap() }
        },
        modifier = modifier
    )
}
