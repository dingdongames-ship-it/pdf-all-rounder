package com.pdfallrounder.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.ui.theme.Motion

/**
 * Phase 4.3: Immersive reader overlay.
 *
 * Provides:
 * - Tap-to-toggle top/bottom toolbars
 * - Full-screen immersive mode
 * - Page scrubbing slider
 * - Bottom toolbar with navigation and action buttons
 */
@Composable
fun ImmersiveReaderOverlay(
    currentPage: Int,
    pageCount: Int,
    isBookmarked: Boolean,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSearch: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onThumbnails: () -> Unit,
    onReadAloud: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    var toolbarsVisible by remember { mutableStateOf(true) }

    // Tap gesture to toggle toolbars
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { _ ->
                    toolbarsVisible = !toolbarsVisible
                }
            }
    ) {
        // Top toolbar — animated fade/slide
        AnimatedVisibility(
            visible = toolbarsVisible,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = Motion.fastSpringInt
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = Motion.fastSpringInt
            ) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ReaderTopBar(
                currentPage = currentPage,
                pageCount = pageCount,
                isBookmarked = isBookmarked,
                onBack = onBack,
                onToggleBookmark = onToggleBookmark,
                onSearch = onSearch,
                onMore = onMore
            )
        }

        // Bottom toolbar — animated fade/slide
        AnimatedVisibility(
            visible = toolbarsVisible,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = Motion.fastSpringInt
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = Motion.fastSpringInt
            ) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReaderBottomBar(
                currentPage = currentPage,
                pageCount = pageCount,
                onPageChanged = onPageChanged,
                onThumbnails = onThumbnails,
                onReadAloud = onReadAloud
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    currentPage: Int,
    pageCount: Int,
    isBookmarked: Boolean,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSearch: () -> Unit,
    onMore: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = if (pageCount > 0) "Page ${currentPage + 1} / $pageCount" else "Reader",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        },
        actions = {
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, stringResource(R.string.search_in_page))
            }
            IconButton(onClick = onMore) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.more))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Black.copy(alpha = 0.7f),
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
            actionIconContentColor = Color.White
        )
    )
}

@Composable
private fun ReaderBottomBar(
    currentPage: Int,
    pageCount: Int,
    onPageChanged: (Int) -> Unit,
    onThumbnails: () -> Unit,
    onReadAloud: () -> Unit
) {
    Surface(
        color = Color.Black.copy(alpha = 0.8f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            // Page scrubbing slider
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${currentPage + 1}",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.width(30.dp)
                )

                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { onPageChanged(it.toInt()) },
                    valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(),
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    )
                )

                Text(
                    text = "$pageCount",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.width(30.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }

            Spacer(Modifier.height(8.dp))

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ReaderActionButton(
                    icon = Icons.Default.GridView,
                    label = "Thumbnails",
                    onClick = onThumbnails
                )
                ReaderActionButton(
                    icon = Icons.Default.VolumeUp,
                    label = "Read Aloud",
                    onClick = onReadAloud
                )
                ReaderActionButton(
                    icon = Icons.Default.Edit,
                    label = "Edit",
                    onClick = { /* Navigate to editor */ }
                )
            }
        }
    }
}

@Composable
private fun ReaderActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 10.sp
        )
    }
}
