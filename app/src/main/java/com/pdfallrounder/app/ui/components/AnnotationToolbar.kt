package com.pdfallrounder.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.ui.theme.Motion

/**
 * Annotation tool modes for the PDF editor.
 */
enum class AnnotationTool(val icon: ImageVector, val label: String) {
    DRAW(Icons.Default.Brush, "Draw"),
    HIGHLIGHT(Icons.Default.Highlight, "Highlight"),
    UNDERLINE(Icons.Default.FormatUnderlined, "Underline"),
    STRIKETHROUGH(Icons.Default.StrikethroughS, "Strike"),
    TEXT(Icons.Default.TextFields, "Text")
}

/**
 * Phase 4.3: Floating pill-shaped annotation toolbar.
 *
 * A sleek, horizontally scrollable toolbar anchored to the bottom of the editor.
 * Contains tool icons and a color swatch popup that appears above the selected tool.
 */
@Composable
fun AnnotationToolbar(
    selectedTool: AnnotationTool?,
    selectedColor: Color,
    onToolSelected: (AnnotationTool?) -> Unit,
    onColorSelected: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    var showColorPicker by remember { mutableStateOf(false) }

    // Available annotation colors
    val annotationColors = listOf(
        Color(0xFFDD202A),  // Red
        Color(0xFFFF9800),  // Orange
        Color(0xFFFFEB3B),  // Yellow
        Color(0xFF4CAF50),  // Green
        Color(0xFF2196F3),  // Blue
        Color(0xFF9C27B0),  // Purple
        Color(0xFF000000),  // Black
        Color(0xFF795548),  // Brown
    )

    Box(modifier = modifier) {
        // Color picker popup — appears above the toolbar
        AnimatedVisibility(
            visible = showColorPicker,
            enter = slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = Motion.fastSpringInt
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it / 2 },
                animationSpec = Motion.fastSpringInt
            ) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    annotationColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (color == selectedColor) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    } else Modifier
                                )
                                .clickable {
                                    onColorSelected(color)
                                    showColorPicker = false
                                }
                        )
                    }
                }
            }
        }

        // Main pill-shaped toolbar
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp,
            tonalElevation = 4.dp,
            modifier = modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tool buttons
                AnnotationTool.entries.forEach { tool ->
                    val isSelected = selectedTool == tool
                    IconButton(
                        onClick = {
                            if (isSelected) {
                                onToolSelected(null)
                                showColorPicker = false
                            } else {
                                onToolSelected(tool)
                                showColorPicker = true
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .background(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            RoundedCornerShape(20.dp)
                                        )
                                } else Modifier
                            )
                    ) {
                        Icon(
                            tool.icon,
                            contentDescription = tool.label,
                            tint = if (isSelected)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )

                // Color indicator circle
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(selectedColor)
                        .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { showColorPicker = !showColorPicker }
                )
            }
        }
    }
}

/**
 * Color swatch selector for the annotation toolbar.
 * Used as a standalone component or inside the toolbar.
 */
@Composable
fun ColorSwatchSelector(
    colors: List<Color> = listOf(
        Color(0xFFDD202A),
        Color(0xFFFF9800),
        Color(0xFFFFEB3B),
        Color(0xFF4CAF50),
        Color(0xFF2196F3),
        Color(0xFF9C27B0),
        Color(0xFF000000),
        Color(0xFF795548),
    ),
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        colors.forEach { color ->
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(
                        if (color == selectedColor) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else Modifier
                    )
                    .clickable { onColorSelected(color) }
            )
        }
    }
}
