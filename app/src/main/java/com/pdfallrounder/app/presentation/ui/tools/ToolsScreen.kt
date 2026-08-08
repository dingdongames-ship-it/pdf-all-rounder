package com.pdfallrounder.app.presentation.ui.tools

import com.pdfallrounder.app.R

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ToolItem(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit,
    val showAdBadge: Boolean = false,
    val showNewBadge: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    onBack: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenMerge: () -> Unit,
    onOpenAI: () -> Unit,
    onOpenImageToPdf: () -> Unit,
    onOpenTextToPdf: () -> Unit,
    onOpenSignature: () -> Unit,
    onOpenLock: () -> Unit,
    onOpenUnlock: () -> Unit,
    onOpenTrash: () -> Unit
) {
    val convertTools = listOf(
        ToolItem(stringResource(R.string.image_to_pdf), Icons.Default.Image, Color(0xFFF44336), onOpenImageToPdf),
        ToolItem(stringResource(R.string.scan_to_pdf), Icons.Default.DocumentScanner, Color(0xFF4CAF50), onOpenScanner),
        ToolItem(stringResource(R.string.id_card), Icons.Default.Badge, Color(0xFFFF9800), {}),
        ToolItem(stringResource(R.string.word_to_pdf), Icons.AutoMirrored.Filled.Article, Color(0xFF2196F3), {}),
        ToolItem(stringResource(R.string.pdf_to_word), Icons.AutoMirrored.Filled.TextSnippet, Color(0xFF9C27B0), {}),
        ToolItem(stringResource(R.string.ppt_to_pdf), Icons.Default.Slideshow, Color(0xFFFF5722), {}),
        ToolItem(stringResource(R.string.pdf_to_image), Icons.Default.Collections, Color(0xFFE91E63), {}),
        ToolItem(stringResource(R.string.pdf_to_long_image), Icons.Default.PhotoLibrary, Color(0xFFFFC107), {}),
        ToolItem(stringResource(R.string.image_to_text), Icons.Default.QrCodeScanner, Color(0xFF00BCD4), {}, showAdBadge = true)
    )

    val editTools = listOf(
        ToolItem(stringResource(R.string.edit_text), Icons.Default.TextFields, Color(0xFF2196F3), {}),
        ToolItem(stringResource(R.string.annotate), Icons.Default.Edit, Color(0xFF9C27B0), {}),
        ToolItem(stringResource(R.string.sign), Icons.Default.HistoryEdu, Color(0xFF4CAF50), onOpenSignature),
        ToolItem(stringResource(R.string.merge_pdf), Icons.AutoMirrored.Filled.MergeType, Color(0xFFFF9800), onOpenMerge),
        ToolItem(stringResource(R.string.split_pdf), Icons.AutoMirrored.Filled.CallSplit, Color(0xFFF44336), onOpenMerge),
        ToolItem(stringResource(R.string.compress_pdf), Icons.Default.Compress, Color(0xFF009688), {}),
        ToolItem(stringResource(R.string.add_text), Icons.Default.PostAdd, Color(0xFF3F51B5), onOpenTextToPdf),
        ToolItem(stringResource(R.string.add_watermark), Icons.AutoMirrored.Filled.BrandingWatermark, Color(0xFF673AB7), {})
    )

    val manageTools = listOf(
        ToolItem(stringResource(R.string.import_files), Icons.Default.FolderOpen, Color(0xFF2196F3), {}),
        ToolItem(stringResource(R.string.create_pdf), Icons.Default.PictureAsPdf, Color(0xFFF44336), {}),
        // Print lives in the reader (needs an open document) — no dead card here.
        ToolItem(stringResource(R.string.lock_pdf), Icons.Default.Lock, Color(0xFF00BCD4), onOpenLock),
        ToolItem(stringResource(R.string.unlock_pdf), Icons.Default.LockOpen, Color(0xFF8BC34A), onOpenUnlock),
        ToolItem(stringResource(R.string.recycle_bin), Icons.Default.Delete, Color(0xFF4CAF50), onOpenTrash)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.all_pdf), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.reader), color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                actions = {
                    IconButton(onClick = { /* Premium */ }) {
                        Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFFFFB300))
                    }
                    IconButton(onClick = { /* Scan */ }) {
                        Icon(Icons.Default.DocumentScanner, null)
                    }
                }
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ── Convert Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.convert)) }
            items(convertTools) { tool -> ToolGridItem(tool) }

            // ── Edit Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.edit)) }
            items(editTools) { tool -> ToolGridItem(tool) }

            // ── Manage Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.manage)) }
            items(manageTools) { tool -> ToolGridItem(tool) }

            // ── Feedback Banner ──
            item(span = { GridItemSpan(4) }) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF5F5F5)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.SpeakerNotes, null, tint = Color.Red, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.feature_request_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenAI) {
                            Text(stringResource(R.string.tell_us), color = Color.Red, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Black,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@Composable
private fun ToolGridItem(tool: ToolItem) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = tool.onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                color = tool.color.copy(alpha = 0.08f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(tool.icon, null, tint = tool.color, modifier = Modifier.size(26.dp))
                }
            }
            if (tool.showAdBadge) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp),
                    color = Color.LightGray.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(stringResource(R.string.ad_badge), fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = tool.title,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp,
            maxLines = 2,
            modifier = Modifier.height(24.dp)
        )
    }
}
