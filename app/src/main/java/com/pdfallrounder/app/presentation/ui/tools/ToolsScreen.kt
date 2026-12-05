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

/** Wave 1 tools show a "New" badge until this epoch-millis: 2027-01-04T00:00:00Z (release 2026-12-05 + 30 days). */
const val WAVE1_NEW_UNTIL: Long = 1799020800000L

/** Developer tools show a "New" badge until this epoch-millis. Task 7 sets the real date. */
// 2027-01-31T00:00:00Z — about 30 days after release; owner may adjust
const val DEVTOOLS_NEW_UNTIL: Long = 1801353600000L

data class ToolItem(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit,
    val showAdBadge: Boolean = false,
    val showNewBadge: Boolean = false,
    val isNew: Boolean = false,
    val newUntil: Long = WAVE1_NEW_UNTIL
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    onBack: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenMerge: () -> Unit,
    onOpenSplit: () -> Unit,
    onOpenAI: () -> Unit,
    onOpenImageToPdf: () -> Unit,
    onOpenTextToPdf: () -> Unit,
    onOpenSignature: () -> Unit,
    onOpenLock: () -> Unit,
    onOpenUnlock: () -> Unit,
    onOpenTrash: () -> Unit,
    onUpgrade: () -> Unit,
    onOpenPdfToImage: () -> Unit = {},
    onOpenCompressPdf: () -> Unit = {},
    onOpenPdfToText: () -> Unit = {},
    onOpenBatchMerge: () -> Unit = {},
    onOpenBatchCompress: () -> Unit = {},
    onOpenListenPdf: () -> Unit = {},
    onOpenPrintPdf: () -> Unit = {},
    onOpenFileToPdf: () -> Unit = {},
    onOpenEditMetadata: () -> Unit = {},
    onOpenAddPageNumbers: () -> Unit = {},
    onOpenWatermarkStamp: () -> Unit = {},
    onOpenRedact: () -> Unit = {},
    onOpenFlatten: () -> Unit = {},
    onOpenCrop: () -> Unit = {},
    onOpenRemoveBlank: () -> Unit = {},
    onOpenEditBookmarks: () -> Unit = {},
    onOpenFillForm: () -> Unit = {},
    onOpenAddImage: () -> Unit = {},
    onOpenDevTools: () -> Unit = {},
    nowMillis: Long = System.currentTimeMillis()
) {
    // Only SHIPPED tools are shown. Unbuilt tiles (Word/PPT conversion, PDF to
    // image, ID card, image to text, edit text, annotate, compress, watermark,
    // import files, create PDF) were removed for the v1.0.0 launch so the store
    // listing never claims features that don't work yet — ship them wired as a
    // post-launch update instead of dead cards.
    val convertTools = listOf(
        ToolItem(stringResource(R.string.image_to_pdf), Icons.Default.Image, Color(0xFFF44336), onOpenImageToPdf),
        ToolItem(stringResource(R.string.scan_to_pdf), Icons.Default.DocumentScanner, Color(0xFF4CAF50), onOpenScanner),
        ToolItem(stringResource(R.string.pdf_to_image), Icons.Default.Photo, Color(0xFF2196F3), onOpenPdfToImage),
        ToolItem(stringResource(R.string.compress_pdf), Icons.Default.Compress, Color(0xFF9C27B0), onOpenCompressPdf),
        ToolItem(stringResource(R.string.pdf_to_word), Icons.Default.Description, Color(0xFF1565C0), onOpenPdfToText),
        ToolItem(stringResource(R.string.convert_to_pdf), Icons.AutoMirrored.Filled.TextSnippet, Color(0xFF009688), onOpenFileToPdf)
    )

    val editTools = listOf(
        ToolItem(stringResource(R.string.sign), Icons.Default.HistoryEdu, Color(0xFF4CAF50), onOpenSignature),
        ToolItem(stringResource(R.string.merge_pdf), Icons.AutoMirrored.Filled.MergeType, Color(0xFFFF9800), onOpenMerge),
        ToolItem(stringResource(R.string.split_pdf), Icons.AutoMirrored.Filled.CallSplit, Color(0xFFF44336), onOpenSplit),
        ToolItem(stringResource(R.string.add_text), Icons.Default.PostAdd, Color(0xFF3F51B5), onOpenTextToPdf),
        ToolItem(stringResource(R.string.listen_pdf), Icons.Default.Headphones, Color(0xFF673AB7), onOpenListenPdf),
        ToolItem(stringResource(R.string.print_pdf), Icons.Default.Print, Color(0xFF795548), onOpenPrintPdf),
        ToolItem(stringResource(R.string.batch_merge), Icons.AutoMirrored.Filled.MergeType, Color(0xFFFF5722), onOpenBatchMerge),
        ToolItem(stringResource(R.string.batch_compress), Icons.Default.Compress, Color(0xFF9C27B0), onOpenBatchCompress),
        ToolItem(stringResource(R.string.add_page_numbers), Icons.Default.FormatListNumbered, Color(0xFF00897B), onOpenAddPageNumbers),
        ToolItem(stringResource(R.string.watermark_stamp), Icons.Default.Approval, Color(0xFFD81B60), onOpenWatermarkStamp),
        ToolItem(stringResource(R.string.edit_metadata), Icons.Default.EditNote, Color(0xFF5E35B1), onOpenEditMetadata),
        // Wave 1 tools (Crop / Remove blank pages sit beside Merge / Split-style page tools).
        ToolItem(stringResource(R.string.tool_crop), Icons.Default.Crop, Color(0xFF3949AB), onOpenCrop, isNew = true),
        ToolItem(stringResource(R.string.tool_remove_blank), Icons.Default.DeleteSweep, Color(0xFF6D4C41), onOpenRemoveBlank, isNew = true),
        ToolItem(stringResource(R.string.tool_flatten), Icons.Default.Layers, Color(0xFF00838F), onOpenFlatten, isNew = true),
        ToolItem(stringResource(R.string.tool_edit_bookmarks), Icons.Default.Bookmarks, Color(0xFFEF6C00), onOpenEditBookmarks, isNew = true),
        ToolItem(stringResource(R.string.tool_fill_form), Icons.Default.EditNote, Color(0xFF2E7D32), onOpenFillForm, isNew = true),
        ToolItem(stringResource(R.string.tool_add_image), Icons.Default.AddPhotoAlternate, Color(0xFFAD1457), onOpenAddImage, isNew = true)
    )

    val manageTools = listOf(
        ToolItem(stringResource(R.string.lock_pdf), Icons.Default.Lock, Color(0xFF00BCD4), onOpenLock),
        ToolItem(stringResource(R.string.unlock_pdf), Icons.Default.LockOpen, Color(0xFF8BC34A), onOpenUnlock),
        ToolItem(stringResource(R.string.recycle_bin), Icons.Default.Delete, Color(0xFF4CAF50), onOpenTrash),
        ToolItem(stringResource(R.string.tool_redact), Icons.Default.HideSource, Color(0xFF212121), onOpenRedact, isNew = true)
    )

    val developerTools = listOf(
        ToolItem(
            stringResource(R.string.devtools_title), Icons.Default.Code, Color(0xFF455A64), onOpenDevTools,
            isNew = true, newUntil = DEVTOOLS_NEW_UNTIL
        )
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.all_pdf), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.all_rounder), color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = onUpgrade) {
                        Icon(Icons.Default.WorkspacePremium, stringResource(R.string.premium), tint = Color(0xFFFFB300))
                    }
                    IconButton(onClick = onOpenScanner) {
                        Icon(Icons.Default.DocumentScanner, stringResource(R.string.scan_to_pdf))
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
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ── Convert Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.convert)) }
            items(convertTools) { tool -> ToolGridItem(tool, nowMillis) }

            // ── Edit Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.edit)) }
            items(editTools) { tool -> ToolGridItem(tool, nowMillis) }

            // ── Manage Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.manage)) }
            items(manageTools) { tool -> ToolGridItem(tool, nowMillis) }

            // ── Developer Section ──
            item(span = { GridItemSpan(4) }) { SectionHeader(stringResource(R.string.devtools_section)) }
            items(developerTools) { tool -> ToolGridItem(tool, nowMillis) }

            // ── Feedback Banner ──
            item(span = { GridItemSpan(4) }) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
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
private fun ToolGridItem(tool: ToolItem, nowMillis: Long) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = tool.onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                color = tool.color.copy(alpha = 0.15f)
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
            if (tool.isNew && nowMillis < tool.newUntil) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp),
                    color = Color(0xFFE53935),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(stringResource(R.string.tool_new_badge), fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp))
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
