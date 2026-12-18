package com.pdfallrounder.app.presentation.ui.merge

import com.pdfallrounder.app.R

import androidx.compose.ui.platform.LocalHapticFeedback
import com.pdfallrounder.app.presentation.haptics.HapticConfirmation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.ui.text.input.KeyboardType
import com.pdfallrounder.app.presentation.viewmodel.SplitMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pdfallrounder.app.data.document.SafePath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.presentation.viewmodel.MergeSplitTab
import com.pdfallrounder.app.presentation.viewmodel.MergeSplitViewModel
import com.pdfallrounder.app.presentation.viewmodel.PageRange
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeSplitScreen(
    onBack: () -> Unit,
    onPdfCreated: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    initialTab: MergeSplitTab = MergeSplitTab.MERGE,
    isPremium: Boolean = true,
    onUpgrade: () -> Unit = {},
    viewModel: MergeSplitViewModel = viewModel(
        factory = MergeSplitViewModel.Factory
    )
) {
    val state by viewModel.uiState.collectAsState()
    val allDocs by viewModel.allDocuments.collectAsState()
    // Filter to PDF files only for merge operations
    val documents = allDocs.filter { it.path.endsWith(".pdf", ignoreCase = true) }

    // Preselect the tab the tool was opened from (Merge PDF vs Split PDF).
    // Re-runs on each entry because the ViewModel is activity-scoped and
    // retains the last tab between visits.
    LaunchedEffect(initialTab) { viewModel.setTab(initialTab) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.merge_split_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Tab bar
            TabRow(
                selectedTabIndex = if (state.activeTab == MergeSplitTab.MERGE) 0 else 1
            ) {
                Tab(
                    selected = state.activeTab == MergeSplitTab.MERGE,
                    onClick = { viewModel.setTab(MergeSplitTab.MERGE) },
                    text = { Text(stringResource(R.string.merge), fontWeight = FontWeight.Medium) }
                )
                Tab(
                    selected = state.activeTab == MergeSplitTab.SPLIT,
                    onClick = { viewModel.setTab(MergeSplitTab.SPLIT) },
                    text = { Text(stringResource(R.string.split), fontWeight = FontWeight.Medium) }
                )
            }

            // Content
            when (state.activeTab) {
                MergeSplitTab.MERGE -> MergeTab(state, documents, viewModel, isPremium, onUpgrade, onPdfCreated)
                MergeSplitTab.SPLIT -> SplitTab(state, viewModel, isPremium, onUpgrade, onPdfCreated)
            }
        }
    }
}

// ══════════════════════════════════════════════
//  MERGE TAB
// ══════════════════════════════════════════════

@Composable
private fun MergeTab(
    state: com.pdfallrounder.app.presentation.viewmodel.MergeSplitUiState,
    documents: List<PDFDocument>,
    viewModel: MergeSplitViewModel,
    isPremium: Boolean,
    onUpgrade: () -> Unit,
    onPdfCreated: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = LocalHapticFeedback.current
    val mergeConfirmation = remember { HapticConfirmation(haptic) }
    var prevMerging by remember { mutableStateOf(false) }

    // Completion-time confirmation: tick only when the merge run finishes
    // successfully (isMerging true→false with a "Merged …" result) — spec 003.
    LaunchedEffect(state.isMerging) {
        if (prevMerging && !state.isMerging) {
            mergeConfirmation.emitOnSuccess(state.mergeSucceeded)
            if (state.mergeSucceeded) onPdfCreated(state.mergeOutputPath)
        }
        prevMerging = state.isMerging
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.select_pdfs_to_merge, state.selectedDocPaths.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(8.dp))

        // Document list with checkboxes
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(documents, key = { it.path }) { doc ->
                val isSelected = state.selectedDocPaths.contains(doc.path)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.toggleDocSelection(doc.path) },
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = if (isSelected) 2.dp else 0.dp
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else
                            MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = doc.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${File(doc.path).parent}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = stringResource(R.string.selected),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Output path
        val fileName = remember(state.selectedDocPaths) {
            if (state.selectedDocPaths.size >= 2) {
                val first = File(state.selectedDocPaths.first()).nameWithoutExtension
                // SECURITY (CWE-22): Sanitize filename from user-controlled path.
                val safeFirst = SafePath.sanitizeFileName(first).ifBlank { "merged" }
                "${safeFirst}_merged.pdf"
            } else "merged.pdf"
        }
        val defaultOutput = remember(state.selectedDocPaths) {
            if (state.selectedDocPaths.isNotEmpty()) {
                val parentDir = File(state.selectedDocPaths.first()).parent ?: ""
                SafePath.sanitizeOutputPath(fileName, File(parentDir))
            } else ""
        }

        if (state.mergeOutputPath.isBlank() && defaultOutput.isNotBlank()) {
            LaunchedEffect(defaultOutput) { viewModel.setMergeOutputPath(defaultOutput) }
        }

        OutlinedTextField(
            value = state.mergeOutputPath,
            onValueChange = {
                // SECURITY: Sanitize user-edited output path to prevent traversal.
                val sanitized = SafePath.sanitizeOutputPath(it, context.cacheDir)
                viewModel.setMergeOutputPath(sanitized)
            },
            label = { Text(stringResource(R.string.output_path)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(8.dp))

        // Merge button — premium feature
        Button(
            onClick = {
                if (isPremium) {
                    mergeConfirmation.begin()
                    viewModel.mergeDocuments()
                } else {
                    onUpgrade()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.selectedDocPaths.size >= 2 && state.mergeOutputPath.isNotBlank() && !state.isMerging,
            shape = RoundedCornerShape(8.dp)
        ) {
            if (state.isMerging) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.merging))
            } else {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.merge_files, state.selectedDocPaths.size))
            }
        }

        // Result message
        if (state.mergeResult.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                color = if (state.mergeSucceeded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.mergeResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.mergeSucceeded) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

// ══════════════════════════════════════════════
//  SPLIT TAB
// ══════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitTab(
    state: com.pdfallrounder.app.presentation.viewmodel.MergeSplitUiState,
    viewModel: MergeSplitViewModel,
    isPremium: Boolean,
    onUpgrade: () -> Unit,
    onPdfCreated: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val splitConfirmation = remember { HapticConfirmation(haptic) }
    var prevSplitting by remember { mutableStateOf(false) }
    var outputDir by remember { mutableStateOf("") }
    var pagesPerPartText by remember { mutableStateOf(state.pagesPerPart.toString()) }
    var maxSizeText by remember { mutableStateOf(state.maxSizeMb.toString()) }

    // Completion-time confirmation: tick only when the split run finishes
    // successfully (isSplitting true→false with a "Split into …" result).
    LaunchedEffect(state.isSplitting) {
        if (prevSplitting && !state.isSplitting) {
            splitConfirmation.emitOnSuccess(state.splitSucceeded)
            if (state.splitSucceeded) onPdfCreated("") // output path not single for split
        }
        prevSplitting = state.isSplitting
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Source document path
        OutlinedTextField(
            value = state.splitSourcePath,
            onValueChange = { viewModel.selectSplitSource(it) },
            label = { Text(stringResource(R.string.source_pdf_path)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        if (state.splitSourcePath.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${state.splitSourcePageCount} pages",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))

        // Output directory
        OutlinedTextField(
            value = outputDir,
            onValueChange = { outputDir = it },
            label = { Text(stringResource(R.string.output_directory)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text(File(state.splitSourcePath).parent ?: "") }
        )

        Spacer(Modifier.height(12.dp))

        // Split mode
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                SplitMode.RANGES to R.string.split_mode_ranges,
                SplitMode.EVERY_N_PAGES to R.string.split_mode_every_n,
                SplitMode.MAX_SIZE to R.string.split_mode_size
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = state.splitMode == mode,
                    onClick = { viewModel.setSplitMode(mode) },
                    label = { Text(stringResource(label)) }
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (state.splitMode == SplitMode.EVERY_N_PAGES) {
            OutlinedTextField(
                value = pagesPerPartText,
                onValueChange = {
                    pagesPerPartText = it.filter(Char::isDigit).take(4)
                    pagesPerPartText.toIntOrNull()?.let(viewModel::setPagesPerPart)
                },
                label = { Text(stringResource(R.string.split_pages_per_part)) },
                isError = (pagesPerPartText.toIntOrNull() ?: 0) < 1,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        } else if (state.splitMode == SplitMode.MAX_SIZE) {
            OutlinedTextField(
                value = maxSizeText,
                onValueChange = {
                    maxSizeText = it.filter(Char::isDigit).take(4)
                    maxSizeText.toIntOrNull()?.let(viewModel::setMaxSizeMb)
                },
                label = { Text(stringResource(R.string.split_max_mb)) },
                isError = (maxSizeText.toIntOrNull() ?: 0) < 1,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        if (state.splitMode == SplitMode.RANGES) {
        // Page ranges
        Text(
            text = stringResource(R.string.page_ranges),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(8.dp))

        if (state.splitOutputs.isEmpty()) {
            Text(
                text = stringResource(R.string.select_source_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.splitOutputs.forEachIndexed { index, output ->
                SplitRangeRow(
                    index = index,
                    range = output.range,
                    maxPage = state.splitSourcePageCount,
                    onUpdateRange = { start, end -> viewModel.updateSplitRange(index, start, end) },
                    onRemove = { viewModel.removeSplitOutput(index) }
                )
                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { viewModel.addSplitOutput() },
                icon = Icons.Default.Add,
                label = stringResource(R.string.add_range)
            )
        }
        }

        Spacer(Modifier.height(12.dp))

        // Generate filenames (page-range mode only)
        if (state.splitMode == SplitMode.RANGES && state.splitSourcePath.isNotBlank() && outputDir.isNotBlank()) {
            val baseName = File(state.splitSourcePath).nameWithoutExtension
            LaunchedEffect(outputDir, state.splitSourcePath) {
                viewModel.generateSplitOutputs(outputDir, baseName)
            }
        }

        // Split button — premium feature
        Button(
            onClick = {
                if (isPremium) {
                    splitConfirmation.begin()
                    if (state.splitMode == SplitMode.RANGES) viewModel.splitDocument()
                    else viewModel.splitByMode(outputDir.ifBlank { File(state.splitSourcePath).parent ?: "" })
                } else {
                    onUpgrade()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = state.splitSourcePath.isNotBlank() && !state.isSplitting && when (state.splitMode) {
                SplitMode.RANGES -> state.splitOutputs.isNotEmpty() && state.splitOutputs.all { it.outputPath.isNotBlank() }
                SplitMode.EVERY_N_PAGES -> (pagesPerPartText.toIntOrNull() ?: 0) >= 1 && state.splitSourcePageCount > 0
                SplitMode.MAX_SIZE -> (maxSizeText.toIntOrNull() ?: 0) >= 1 && state.splitSourcePageCount > 0
            },
            shape = RoundedCornerShape(8.dp)
        ) {
            if (state.isSplitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.splitting))
            } else {
                Icon(Icons.Default.Clear, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.splitMode == SplitMode.RANGES) stringResource(R.string.split_into, state.splitOutputs.size)
                    else stringResource(R.string.split)
                )
            }
        }

        if (state.splitOversizedPages.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.split_oversized_pages,
                    state.splitOversizedPages.joinToString(", ") { (it + 1).toString() }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        // Result message
        val resultText = state.splitMessage
            ?.let { stringResource(it.resId, *it.args.toTypedArray()) }
            ?: state.splitResult
        if (resultText.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                color = if (state.splitSucceeded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = resultText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.splitSucceeded) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun SplitRangeRow(
    index: Int,
    range: PageRange,
    maxPage: Int,
    onUpdateRange: (Int, Int) -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${index + 1}.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.width(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = (range.startPage + 1).toString(),
                onValueChange = { text ->
                    val start = text.toIntOrNull()?.let { (it - 1).coerceIn(0, maxPage - 1) } ?: 0
                    onUpdateRange(start, range.endPage.coerceAtLeast(start))
                },
                modifier = Modifier.width(64.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.from), style = MaterialTheme.typography.labelSmall) }
            )

            Spacer(Modifier.width(4.dp))
            Text("—", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.width(4.dp))

            OutlinedTextField(
                value = (range.endPage + 1).toString(),
                onValueChange = { text ->
                    val end = text.toIntOrNull()?.let { (it - 1).coerceIn(range.startPage, maxPage - 1) } ?: range.startPage
                    onUpdateRange(range.startPage, end)
                },
                modifier = Modifier.width(64.dp),
                singleLine = true,
                label = { Text(stringResource(R.string.to), style = MaterialTheme.typography.labelSmall) }
            )

            Spacer(Modifier.weight(1f))

            IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, stringResource(R.string.remove_range), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TextButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    androidx.compose.material3.TextButton(onClick = onClick) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label)
    }
}
