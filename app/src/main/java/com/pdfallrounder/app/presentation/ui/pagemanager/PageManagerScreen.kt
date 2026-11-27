package com.pdfallrounder.app.presentation.ui.pagemanager

import com.pdfallrounder.app.R

import androidx.compose.ui.platform.LocalHapticFeedback
import com.pdfallrounder.app.presentation.haptics.HapticConfirmation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.presentation.viewmodel.PageItem
import com.pdfallrounder.app.presentation.viewmodel.PageManagerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageManagerScreen(
    documentPath: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PageManagerViewModel = viewModel()
) {
    val pages by viewModel.pages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val selectedPages by viewModel.selectedPages.collectAsState()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    val requestBack = { if (hasUnsavedChanges) showExitDialog = true else onBack() }

    // Edits live only in memory until saved, so never leave silently with changes.
    BackHandler(enabled = hasUnsavedChanges) { showExitDialog = true }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes_title)) },
            text = { Text(stringResource(R.string.page_manager_unsaved_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    viewModel.save { ok -> if (ok) onBack() }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showExitDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = {
                        showExitDialog = false
                        onBack()
                    }) { Text(stringResource(R.string.discard)) }
                }
            }
        )
    }
    val haptic = LocalHapticFeedback.current
    val hapticConfirmation = remember { HapticConfirmation(haptic) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(documentPath) {
        viewModel.openDocument(documentPath)
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage.isNotBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (selectedPages.isNotEmpty())
                            "${selectedPages.size} selected"
                        else
                            stringResource(R.string.page_manager_count, pages.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = requestBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (hasUnsavedChanges) {
                        IconButton(onClick = { viewModel.save { } }) {
                            Icon(Icons.Default.Save, contentDescription = stringResource(R.string.save))
                        }
                    }
                    if (pages.isNotEmpty()) {
                        IconButton(onClick = {
                            if (selectedPages.size == pages.size) viewModel.clearSelection()
                            else viewModel.selectAllPages()
                        }) {
                            Icon(
                                if (selectedPages.size == pages.size) Icons.Default.Clear
                                else Icons.Default.Clear,
                                contentDescription = stringResource(R.string.select_all_clear)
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
            if (selectedPages.isNotEmpty()) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ActionButton(
                            icon = Icons.Default.Refresh,
                            label = "90° CCW",
                            onClick = {
                                selectedPages.forEach { viewModel.rotatePage(it, 270) }
                                viewModel.clearSelection()
                            }
                        )
                        ActionButton(
                            icon = Icons.Default.Refresh,
                            label = "90° CW",
                            onClick = {
                                selectedPages.forEach { viewModel.rotatePage(it, 90) }
                                viewModel.clearSelection()
                            }
                        )
                        ActionButton(
                            icon = Icons.Default.KeyboardArrowUp,
                            label = stringResource(R.string.move_up),
                            onClick = {
                                hapticConfirmation.begin()
                                // movePageBackward is a synchronous in-memory reorder
                                // (no-op on an invalid selection), so a tick after the
                                // call means the move committed (spec 003, H1).
                                val first = selectedPages.minOrNull()
                                if (first != null) {
                                    viewModel.movePageBackward(first)
                                    viewModel.clearSelection()
                                    hapticConfirmation.emitOnSuccess(true)
                                }
                            }
                        )
                        ActionButton(
                            icon = Icons.Default.KeyboardArrowDown,
                            label = stringResource(R.string.move_down),
                            onClick = {
                                hapticConfirmation.begin()
                                // movePageForward is a synchronous in-memory reorder
                                // (no-op on an invalid selection), so a tick after the
                                // call means the move committed (spec 003, H1).
                                val first = selectedPages.maxOrNull()
                                if (first != null) {
                                    viewModel.movePageForward(first)
                                    viewModel.clearSelection()
                                    hapticConfirmation.emitOnSuccess(true)
                                }
                            }
                        )
                        ActionButton(
                            icon = Icons.Default.Delete,
                            label = stringResource(R.string.delete),
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { viewModel.deleteSelectedPages() }
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = modifier
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFFF5F5F5))
        ) {
            when {
                isLoading && pages.isEmpty() -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                pages.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.no_pages_loaded),
                        modifier = Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 140.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pages, key = { it.index }) { pageItem ->
                            PageThumbnailCard(
                                pageItem = pageItem,
                                isSelected = selectedPages.contains(pageItem.index),
                                onClick = { viewModel.togglePageSelection(pageItem.index) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageThumbnailCard(
    pageItem: PageItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
    val borderWidth = if (isSelected) 3.dp else 0.dp
    val bgColor = if (isSelected)
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
    else
        Color.Transparent

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 2.dp
        )
    ) {
        Box {
            // Thumbnail
            if (pageItem.thumbnail != null) {
                Image(
                    painter = BitmapPainter(pageItem.thumbnail.asImageBitmap()),
                    contentDescription = stringResource(R.string.page_number, pageItem.index + 1),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(
                            pageItem.thumbnail.width.toFloat() / pageItem.thumbnail.height.toFloat(),
                            matchHeightConstraintsFirst = false
                        )
                        .then(
                            if (isSelected) Modifier.background(bgColor) else Modifier
                        ),
                    contentScale = ContentScale.Fit
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.7f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            // Page number label
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp),
                shape = RoundedCornerShape(4.dp),
                color = Color(0x99000000)
            ) {
                Text(
                    text = "${pageItem.index + 1}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Rotation indicator
            if (pageItem.rotation != 0) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0x99000000)
                ) {
                    Text(
                        text = "${pageItem.rotation}°",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            // Selection checkmark
            if (isSelected) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp).padding(2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.height(40.dp),
        shape = RoundedCornerShape(8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium
        )
    }
}
