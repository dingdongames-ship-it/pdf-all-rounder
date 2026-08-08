package com.pdfallrounder.app.presentation.ui.reader

import com.pdfallrounder.app.R

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.domain.model.DocumentType
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.presentation.ui.ad.AdBanner
import com.pdfallrounder.app.presentation.ui.components.GlassmorphicCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    documents: List<PDFDocument>,
    isScanning: Boolean,
    onOpenDocument: (PDFDocument) -> Unit,
    onRefresh: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onOpenScanner: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenMergeSplit: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenAI: () -> Unit = {},
    onDeleteDocument: (PDFDocument) -> Unit = {},
    onOpenPageManager: (PDFDocument) -> Unit = {},
    onToggleFavorite: (PDFDocument) -> Unit = {},
    onRenameDocument: (PDFDocument, String) -> Unit = { _, _ -> },
    onShareDocument: (PDFDocument) -> Unit = { _ -> },
    favoriteCount: Int = 0,
    isPremium: Boolean = true,
    onUpgrade: () -> Unit = {},
    onOpenImageToPdf: () -> Unit = {},
    onOpenTextToPdf: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var categoryFilter by remember { mutableStateOf<DocumentType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showFabSheet by remember { mutableStateOf(false) }

    val filtered = documents.filter { doc ->
        val matchesCategory = categoryFilter == null || DocumentType.fromFileName(doc.fileName) == categoryFilter
        val matchesSearch = doc.fileName.contains(searchQuery, ignoreCase = true)
        matchesCategory && matchesSearch
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!isPremium) {
                Surface(tonalElevation = 8.dp) {
                    AdBanner(Modifier.fillMaxWidth())
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.all_pdf),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        )
                        Text(
                            stringResource(R.string.reader),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 22.sp
                            )
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onUpgrade) {
                        Icon(Icons.Default.WorkspacePremium, stringResource(R.string.premium), tint = Color(0xFFFFB300))
                    }
                    // Search lives in the dedicated SearchBar below; the Sort /
                    // Multi-select actions are not implemented, so the toolbar
                    // ships no dead buttons.
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, stringResource(R.string.settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { 
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showFabSheet = true 
                },
                containerColor = Color(0xFFD32F2F),
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, stringResource(R.string.actions))
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            if (showFabSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showFabSheet = false },
                    sheetState = rememberModalBottomSheetState(),
                    containerColor = Color.White,
                    dragHandle = null
                ) {
                    ActionSheetContent(
                        onOpenScanner = {
                            showFabSheet = false
                            onOpenScanner()
                        },
                        onOpenImageToPdf = {
                            showFabSheet = false
                            onOpenImageToPdf()
                        },
                        onOpenTextToPdf = {
                            showFabSheet = false
                            onOpenTextToPdf()
                        }
                    )
                }
            }
            // Subtle dynamic background (colors hoisted out of the DrawScope so the
            // @ReadOnlyComposable MaterialTheme reads happen in composable context)
            val bgPrimary = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
            val bgSecondary = MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f)
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(bgPrimary, bgSecondary)
                    )
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                // ── Search & Quick Tools ──
                item {
                    Column(Modifier.padding(16.dp)) {
                        SearchBar(
                            query = searchQuery,
                            onQueryChange = {
                                searchQuery = it
                                onSearchQuery(it)
                            }
                        )
                        
                        Spacer(Modifier.height(24.dp))
                        
                        QuickToolsRow(
                            onOpenMerge = onOpenMergeSplit,
                            onOpenAI = onOpenAI,
                            onOpenTrash = onOpenTrash
                        )
                    }
                }

                // ── Category Filters ──
                item {
                    CategoryFilterRow(
                        selectedCategory = categoryFilter,
                        onCategorySelected = { categoryFilter = it }
                    )
                }

                // ── Scan Status ──
                if (isScanning) {
                    item {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // ── Document Sections ──
                val favoriteDocs = filtered.filter { it.isFavorite }
                if (favoriteDocs.isNotEmpty() && searchQuery.isEmpty()) {
                    item {
                        SectionHeader(stringResource(R.string.favorites), Icons.Default.Star, Color(0xFFFFB300))
                    }
                    items(favoriteDocs, key = { "fav_${it.id}" }) { doc ->
                        DocumentItem(
                            doc = doc,
                            onOpen = { onOpenDocument(doc) },
                            onToggleFavorite = { onToggleFavorite(doc) },
                            onDelete = { onDeleteDocument(doc) },
                            onRename = { newName -> onRenameDocument(doc, newName) },
                            onShare = { onShareDocument(doc) }
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = if (searchQuery.isNotEmpty()) stringResource(R.string.search_results) else stringResource(R.string.all_documents),
                        icon = Icons.Default.Inventory,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (filtered.isEmpty() && !isScanning) {
                    item {
                        EmptyState(onRefresh = onRefresh)
                    }
                } else {
                    items(filtered, key = { it.id }) { doc ->
                        DocumentItem(
                            doc = doc,
                            onOpen = { onOpenDocument(doc) },
                            onToggleFavorite = { onToggleFavorite(doc) },
                            onDelete = { onDeleteDocument(doc) },
                            onRename = { newName -> onRenameDocument(doc, newName) },
                            onShare = { onShareDocument(doc) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit) {
    GlassmorphicCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        blurRadius = 15.dp
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.search_hint), color = Color.Gray) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, null) } }
            } else null,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            singleLine = true
        )
    }
}

@Composable
private fun QuickToolsRow(
    onOpenMerge: () -> Unit,
    onOpenAI: () -> Unit,
    onOpenTrash: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ToolCard(
            title = stringResource(R.string.ai_summary),
            icon = Icons.Default.AutoAwesome,
            color = Color(0xFF673AB7),
            modifier = Modifier.weight(1.2f),
            onClick = onOpenAI
        )
        ToolCard(
            title = stringResource(R.string.merge),
            icon = Icons.AutoMirrored.Filled.MergeType,
            color = Color(0xFF2196F3),
            modifier = Modifier.weight(1f),
            onClick = onOpenMerge
        )
        ToolCard(
            title = stringResource(R.string.trash),
            icon = Icons.Default.DeleteSweep,
            color = Color(0xFFF44336),
            modifier = Modifier.weight(1f),
            onClick = onOpenTrash
        )
    }
}

@Composable
private fun ToolCard(
    title: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(100.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = color)
        }
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategory: DocumentType?,
    onCategorySelected: (DocumentType?) -> Unit
) {
    ScrollableTabRow(
        selectedTabIndex = when (selectedCategory) {
            null -> 0
            DocumentType.PDF -> 1
            DocumentType.WORD -> 2
            DocumentType.EXCEL -> 3
            DocumentType.POWERPOINT -> 4
            else -> 0
        },
        containerColor = Color.White,
        contentColor = Color.Red,
        edgePadding = 16.dp,
        divider = {},
        indicator = { tabPositions ->
            TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(tabPositions[when (selectedCategory) {
                    null -> 0
                    DocumentType.PDF -> 1
                    DocumentType.WORD -> 2
                    DocumentType.EXCEL -> 3
                    DocumentType.POWERPOINT -> 4
                    else -> 0
                }]),
                color = Color.Red,
                height = 3.dp
            )
        }
    ) {
        val categories = listOf(stringResource(R.string.all), stringResource(R.string.pdf), stringResource(R.string.word), stringResource(R.string.excel), stringResource(R.string.ppt))
        categories.forEachIndexed { index, title ->
            val type = when (index) {
                1 -> DocumentType.PDF
                2 -> DocumentType.WORD
                3 -> DocumentType.EXCEL
                4 -> DocumentType.POWERPOINT
                else -> null
            }
            Tab(
                selected = selectedCategory == type,
                onClick = { onCategorySelected(type) },
                text = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selectedCategory == type) FontWeight.Bold else FontWeight.Normal,
                        color = if (selectedCategory == type) Color.Red else Color.Gray
                    )
                }
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DocumentItem(
    doc: PDFDocument,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onRename: (String) -> Unit,
    onShare: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Preview / Icon Placeholder
            Surface(
                modifier = Modifier.size(50.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        documentTypeIcon(DocumentType.fromFileName(doc.fileName)),
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    doc.fileName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildSubtitle(doc),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                if (doc.pageCount > 1 && doc.lastPage > 0) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (doc.lastPage + 1).toFloat() / doc.pageCount },
                        modifier = Modifier.width(100.dp).height(3.dp).clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (doc.isFavorite) stringResource(R.string.remove_from_favorites) else stringResource(R.string.add_to_favorites),
                    tint = if (doc.isFavorite) Color(0xFFFFB300) else Color.Gray
                )
            }

            // File menu: Open, Share, Rename, Details, Move to Trash
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.file_menu), tint = Color.Gray)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.open)) },
                        leadingIcon = { Icon(Icons.Default.OpenInNew, null) },
                        onClick = {
                            menuExpanded = false
                            onOpen()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share)) },
                        leadingIcon = { Icon(Icons.Default.Share, null) },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rename)) },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = {
                            menuExpanded = false
                            showRenameDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.details)) },
                        leadingIcon = { Icon(Icons.Default.Info, null) },
                        onClick = {
                            menuExpanded = false
                            showDetailsDialog = true
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.move_to_trash)) },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        RenameDialog(
            initialName = doc.fileName,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRename(newName)
            }
        )
    }

    if (showDetailsDialog) {
        DetailsDialog(
            doc = doc,
            onDismiss = { showDetailsDialog = false }
        )
    }
}

@Composable
private fun RenameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_file)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.rename_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.file_name)) }
                )
            }
        },
        confirmButton = {
            // Reject names that would be interpreted as path separators.
            val invalidChar = name.any { it == '/' || it == '\\' || it == '\u0000' }
            TextButton(
                enabled = name.isNotBlank() && name.trim() != initialName && !invalidChar,
                onClick = { onConfirm(name.trim()) }
            ) { Text(stringResource(R.string.rename)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun DetailsDialog(doc: PDFDocument, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details)) },
        text = {
            Column {
                DetailRow(stringResource(R.string.name), doc.fileName)
                DetailRow(stringResource(R.string.type), DocumentType.fromFileName(doc.fileName).name)
                DetailRow(stringResource(R.string.size), formatFileSize(doc.fileSizeBytes))
                DetailRow(stringResource(R.string.pages), if (doc.pageCount > 0) doc.pageCount.toString() else stringResource(R.string.unknown))
                DetailRow(stringResource(R.string.path), doc.path)
                DetailRow(
                    stringResource(R.string.last_opened),
                    SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(doc.lastOpenedAt))
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatFileSize(bytes: Long): String {
    val sizeKb = bytes / 1024
    return if (sizeKb > 1024) "%.1f MB".format(sizeKb / 1024.0) else "$sizeKb KB"
}

@Composable
private fun EmptyState(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 100.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Inbox, null, Modifier.size(80.dp), tint = Color.LightGray)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.no_documents_found), fontWeight = FontWeight.Bold, color = Color.Gray)
        TextButton(onClick = onRefresh) { Text(stringResource(R.string.try_scanning_again)) }
    }
}

@Composable
private fun ActionSheetContent(
    onOpenScanner: () -> Unit,
    onOpenImageToPdf: () -> Unit,
    onOpenTextToPdf: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Text(stringResource(R.string.manage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetActionCard(Icons.Default.UploadFile, stringResource(R.string.import_files), Color(0xFFE3F2FD), Color(0xFF1E88E5), Modifier.weight(1f))
            SheetActionCard(Icons.Default.PictureAsPdf, stringResource(R.string.create_pdf), Color(0xFFFBE9E7), Color(0xFFD32F2F), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        SheetActionCard(Icons.Default.CreateNewFolder, stringResource(R.string.create_folder), Color(0xFFFFF8E1), Color(0xFFFBC02D), Modifier.fillMaxWidth())

        Spacer(Modifier.height(32.dp))

        Text(stringResource(R.string.create_files), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        
        val gridItems = listOf(
            Triple(Icons.Default.Image, stringResource(R.string.image_to_pdf), onOpenImageToPdf),
            Triple(Icons.Default.DocumentScanner, stringResource(R.string.scan_to_pdf), onOpenScanner),
            Triple(Icons.AutoMirrored.Filled.Article, stringResource(R.string.word_to_pdf), {}),
            Triple(Icons.AutoMirrored.Filled.TextSnippet, stringResource(R.string.pdf_to_word), {}),
            Triple(Icons.Default.PhotoLibrary, stringResource(R.string.pdf_to_long_image), {}),
            Triple(Icons.Default.Photo, stringResource(R.string.pdf_to_image), {})
        )

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            for (i in gridItems.indices step 4) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    for (j in 0 until 4) {
                        val index = i + j
                        if (index < gridItems.size) {
                            val item = gridItems[index]
                            Box(modifier = Modifier.weight(1f)) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { item.third() }
                                ) {
                                    Surface(
                                        modifier = Modifier.size(56.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF5F5F5)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(item.first, null, tint = Color(0xFFDD202A), modifier = Modifier.size(28.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        item.second,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 12.sp
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SheetActionCard(
    icon: ImageVector,
    title: String,
    bgColor: Color,
    iconColor: Color,
    modifier: Modifier
) {
    Surface(
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, iconColor.copy(alpha = 0.1f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = iconColor, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.Black)
        }
    }
}

private fun documentTypeIcon(type: DocumentType): ImageVector {
    return when (type) {
        DocumentType.PDF -> Icons.Filled.PictureAsPdf
        DocumentType.WORD -> Icons.AutoMirrored.Filled.Article
        DocumentType.EXCEL -> Icons.Filled.TableChart
        DocumentType.POWERPOINT -> Icons.Filled.BarChart
        DocumentType.TEXT -> Icons.AutoMirrored.Filled.Notes
        DocumentType.OTHER -> Icons.AutoMirrored.Filled.List
    }
}

private fun buildSubtitle(doc: PDFDocument): String {
    val sizeKb = doc.fileSizeBytes / 1024
    val sizeStr = if (sizeKb > 1024) "%.1f MB".format(sizeKb / 1024.0) else "$sizeKb KB"
    val dateStr = SimpleDateFormat("MMM dd", Locale.getDefault()).format(Date(doc.lastOpenedAt))
    return "$sizeStr • $dateStr"
}
