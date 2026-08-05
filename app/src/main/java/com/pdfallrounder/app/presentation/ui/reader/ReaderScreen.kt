package com.pdfallrounder.app.presentation.ui.reader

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
                            "All PDF ",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        )
                        Text(
                            "Reader",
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
                        Icon(Icons.Default.WorkspacePremium, "Premium", tint = Color(0xFFFFB300))
                    }
                    IconButton(onClick = { /* TODO: Search */ }) {
                        Icon(Icons.Default.Search, "Search")
                    }
                    IconButton(onClick = { /* TODO: Sort */ }) {
                        Icon(Icons.AutoMirrored.Filled.List, "Sort")
                    }
                    IconButton(onClick = { /* TODO: Multi-select */ }) {
                        Icon(Icons.Default.Checklist, "Select")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, "Settings")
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
                Icon(Icons.Default.Add, "Actions")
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
                        SectionHeader("Favorites", Icons.Default.Star, Color(0xFFFFB300))
                    }
                    items(favoriteDocs, key = { "fav_${it.id}" }) { doc ->
                        DocumentItem(
                            doc = doc,
                            onOpen = { onOpenDocument(doc) },
                            onToggleFavorite = { onToggleFavorite(doc) },
                            onDelete = { onDeleteDocument(doc) }
                        )
                    }
                }

                item {
                    SectionHeader(
                        title = if (searchQuery.isNotEmpty()) "Search Results" else "All Documents",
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
                            onDelete = { onDeleteDocument(doc) }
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
            placeholder = { Text("Search PDF, Word, Excel...", color = Color.Gray) },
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
            title = "AI Summary",
            icon = Icons.Default.AutoAwesome,
            color = Color(0xFF673AB7),
            modifier = Modifier.weight(1.2f),
            onClick = onOpenAI
        )
        ToolCard(
            title = "Merge",
            icon = Icons.AutoMirrored.Filled.MergeType,
            color = Color(0xFF2196F3),
            modifier = Modifier.weight(1f),
            onClick = onOpenMerge
        )
        ToolCard(
            title = "Trash",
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
        val categories = listOf("All", "PDF", "Word", "Excel", "PPT")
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
    onDelete: () -> Unit
) {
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
                    null,
                    tint = if (doc.isFavorite) Color(0xFFFFB300) else Color.Gray
                )
            }

            IconButton(onClick = { /* TODO: File Menu */ }) {
                Icon(Icons.Default.MoreVert, null, tint = Color.Gray)
            }
        }
    }
}

@Composable
private fun EmptyState(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 100.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Inbox, null, Modifier.size(80.dp), tint = Color.LightGray)
        Spacer(Modifier.height(16.dp))
        Text("No Documents Found", fontWeight = FontWeight.Bold, color = Color.Gray)
        TextButton(onClick = onRefresh) { Text("Try Scanning Again") }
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
        Text("Manage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetActionCard(Icons.Default.UploadFile, "Import files", Color(0xFFE3F2FD), Color(0xFF1E88E5), Modifier.weight(1f))
            SheetActionCard(Icons.Default.PictureAsPdf, "Create PDF", Color(0xFFFBE9E7), Color(0xFFD32F2F), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        SheetActionCard(Icons.Default.CreateNewFolder, "Create folder", Color(0xFFFFF8E1), Color(0xFFFBC02D), Modifier.fillMaxWidth())

        Spacer(Modifier.height(32.dp))

        Text("Create files", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(16.dp))
        
        val gridItems = listOf(
            Triple(Icons.Default.Image, "Image to PDF", onOpenImageToPdf),
            Triple(Icons.Default.DocumentScanner, "Scan to PDF", onOpenScanner),
            Triple(Icons.AutoMirrored.Filled.Article, "Word to PDF", {}),
            Triple(Icons.AutoMirrored.Filled.TextSnippet, "PDF to Word", {}),
            Triple(Icons.Default.PhotoLibrary, "PDF to Long Image", {}),
            Triple(Icons.Default.Photo, "PDF to Image", {})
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
