package com.pdfallrounder.app.presentation.ui.scanner

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.document.ScanFilter
import com.pdfallrounder.app.data.document.ScanFilterUtil
import com.pdfallrounder.app.data.ml.DocumentProcessor
import kotlin.math.*

/**
 * Interactive perspective crop screen:
 * Allows user to review a captured photo, adjust 4 document corners with
 * a magnifying loupe for precision, rotate, select enhancement filters,
 * and flatten the document into a crisp, rectified page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveCropScreen(
    rawBitmap: Bitmap,
    initialCorners: List<PointF>?,
    documentProcessor: DocumentProcessor?,
    onCropCompleted: (Bitmap, ScanFilter) -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentBitmap by remember { mutableStateOf(rawBitmap) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.ENHANCE) }

    // Corners in image coordinates: TL, TR, BR, BL
    var corners by remember(currentBitmap) {
        val w = currentBitmap.width.toFloat()
        val h = currentBitmap.height.toFloat()
        val detected = initialCorners?.takeIf { it.size == 4 }
            ?: documentProcessor?.findDocumentCorners(currentBitmap)
        val initial = if (detected != null && detected.size == 4) {
            sortCorners(detected)
        } else {
            val inset = 0.05f
            listOf(
                PointF(w * inset, h * inset),
                PointF(w * (1f - inset), h * inset),
                PointF(w * (1f - inset), h * (1f - inset)),
                PointF(w * inset, h * (1f - inset))
            )
        }
        mutableStateOf(initial)
    }

    var activeDragIndex by remember { mutableStateOf<Int?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.adjust_crop)) },
                navigationIcon = {
                    IconButton(onClick = onRetake) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.retake))
                    }
                },
                actions = {
                    // Rotate 90°
                    IconButton(onClick = {
                        val matrix = Matrix().apply { postRotate(90f) }
                        val rotated = Bitmap.createBitmap(
                            currentBitmap, 0, 0,
                            currentBitmap.width, currentBitmap.height,
                            matrix, true
                        )
                        currentBitmap = rotated
                    }) {
                        Icon(Icons.Default.RotateRight, contentDescription = stringResource(R.string.rotate))
                    }
                    // Auto-Detect
                    IconButton(onClick = {
                        val detected = documentProcessor?.findDocumentCorners(currentBitmap)
                        if (detected != null && detected.size == 4) {
                            corners = sortCorners(detected)
                        }
                    }) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = stringResource(R.string.auto_detect))
                    }
                    // Full Page (reset to full image bounds)
                    IconButton(onClick = {
                        val w = currentBitmap.width.toFloat()
                        val h = currentBitmap.height.toFloat()
                        corners = listOf(
                            PointF(0f, 0f),
                            PointF(w, 0f),
                            PointF(w, h),
                            PointF(0f, h)
                        )
                    }) {
                        Icon(Icons.Default.Fullscreen, contentDescription = stringResource(R.string.full_page))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // Filter Chips Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FilterChip(
                            selected = selectedFilter == ScanFilter.NONE,
                            onClick = { selectedFilter = ScanFilter.NONE },
                            label = { Text(stringResource(R.string.filter_original), fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = selectedFilter == ScanFilter.ENHANCE,
                            onClick = { selectedFilter = ScanFilter.ENHANCE },
                            label = { Text(stringResource(R.string.filter_magic), fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = selectedFilter == ScanFilter.BNW,
                            onClick = { selectedFilter = ScanFilter.BNW },
                            label = { Text(stringResource(R.string.filter_bw), fontSize = 12.sp) }
                        )
                        FilterChip(
                            selected = selectedFilter == ScanFilter.GRAYSCALE,
                            onClick = { selectedFilter = ScanFilter.GRAYSCALE },
                            label = { Text(stringResource(R.string.filter_gray), fontSize = 12.sp) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Done Button
                    Button(
                        onClick = {
                            val cropped = if (documentProcessor != null) {
                                documentProcessor.cropDocument(currentBitmap, corners)
                            } else {
                                currentBitmap
                            }

                            val enhanced = when {
                                documentProcessor != null -> {
                                    val mode = when (selectedFilter) {
                                        ScanFilter.ENHANCE -> DocumentProcessor.EnhancementMode.BRIGHTEN
                                        ScanFilter.BNW -> DocumentProcessor.EnhancementMode.BINARIZATION
                                        ScanFilter.GRAYSCALE -> DocumentProcessor.EnhancementMode.GRAYSCALE
                                        else -> DocumentProcessor.EnhancementMode.ORIGINAL
                                    }
                                    documentProcessor.enhanceImage(cropped, mode)
                                }
                                else -> ScanFilterUtil.apply(cropped, selectedFilter)
                            }

                            onCropCompleted(enhanced, selectedFilter)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.add_page), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        modifier = modifier
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
        ) {
            val containerWidth = maxWidth.value
            val containerHeight = maxHeight.value

            val imgW = currentBitmap.width.toFloat()
            val imgH = currentBitmap.height.toFloat()

            // Calculate scale and translation to fit image inside container
            val scale = min(containerWidth / imgW, containerHeight / imgH)
            val displayW = imgW * scale
            val displayH = imgH * scale
            val offsetX = (containerWidth - displayW) / 2f
            val offsetY = (containerHeight - displayH) / 2f

            fun imgToScreen(pt: PointF): Offset {
                return Offset(offsetX + pt.x * scale, offsetY + pt.y * scale)
            }

            fun screenToImg(offset: Offset): PointF {
                val clampedX = ((offset.x - offsetX) / scale).coerceIn(0f, imgW)
                val clampedY = ((offset.y - offsetY) / scale).coerceIn(0f, imgH)
                return PointF(clampedX, clampedY)
            }

            val handleRadiusPx = with(LocalDensity.current) { 20.dp.toPx() }
            val touchSlopPx = with(LocalDensity.current) { 36.dp.toPx() }

            // Canvas drawing image, quad polygon, and corner pins
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentBitmap, corners) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                // Find closest corner
                                var closestIdx: Int? = null
                                var closestDist = Float.MAX_VALUE
                                for (i in corners.indices) {
                                    val screenPt = imgToScreen(corners[i])
                                    val dist = hypot(screenPt.x - startOffset.x, screenPt.y - startOffset.y)
                                    if (dist < touchSlopPx && dist < closestDist) {
                                        closestDist = dist
                                        closestIdx = i
                                    }
                                }
                                activeDragIndex = closestIdx
                            },
                            onDrag = { change, _ ->
                                activeDragIndex?.let { idx ->
                                    val newImgPt = screenToImg(change.position)
                                    val updated = corners.toMutableList()
                                    updated[idx] = newImgPt
                                    corners = updated
                                    change.consume()
                                }
                            },
                            onDragEnd = {
                                activeDragIndex = null
                            },
                            onDragCancel = {
                                activeDragIndex = null
                            }
                        )
                    }
            ) {
                // 1. Draw base bitmap
                drawImage(
                    image = currentBitmap.asImageBitmap(),
                    dstOffset = IntOffset(offsetX.toInt(), offsetY.toInt()),
                    dstSize = IntSize(displayW.toInt(), displayH.toInt())
                )

                // 2. Draw Quad connecting corners
                val screenPts = corners.map { imgToScreen(it) }
                val quadPath = Path().apply {
                    moveTo(screenPts[0].x, screenPts[0].y)
                    lineTo(screenPts[1].x, screenPts[1].y)
                    lineTo(screenPts[2].x, screenPts[2].y)
                    lineTo(screenPts[3].x, screenPts[3].y)
                    close()
                }

                // Quad boundary outline
                drawPath(
                    path = quadPath,
                    color = primaryColor,
                    style = Stroke(width = 4.dp.toPx())
                )

                // Translucent fill inside quad
                drawPath(
                    path = quadPath,
                    color = primaryColor.copy(alpha = 0.15f)
                )

                // 3. Draw Corner Pins
                for (i in screenPts.indices) {
                    val pt = screenPts[i]
                    val isDragging = activeDragIndex == i

                    // Outer halo
                    drawCircle(
                        color = Color.White,
                        radius = if (isDragging) handleRadiusPx * 1.3f else handleRadiusPx,
                        center = pt
                    )
                    // Inner pin
                    drawCircle(
                        color = primaryColor,
                        radius = if (isDragging) handleRadiusPx * 0.85f else handleRadiusPx * 0.65f,
                        center = pt
                    )
                }
            }

            // Magnifying Loupe when a handle is dragged
            activeDragIndex?.let { dragIdx ->
                val corner = corners[dragIdx]
                val screenPt = imgToScreen(corner)

                val loupeSizeDp = 110.dp
                val loupeOffsetDp = if (screenPt.y < 150) 80.dp else (-85).dp

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (screenPt.x - (loupeSizeDp / 2).roundToPx()).roundToInt(),
                                (screenPt.y + loupeOffsetDp.roundToPx()).roundToInt()
                            )
                        }
                        .size(loupeSizeDp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(3.dp, primaryColor, CircleShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val loupeCenter = Offset(size.width / 2f, size.height / 2f)
                        val zoomFactor = 2.5f

                        // Draw zoomed-in portion of bitmap
                        val srcX = (corner.x - size.width / (2f * zoomFactor * scale)).coerceAtLeast(0f)
                        val srcY = (corner.y - size.height / (2f * zoomFactor * scale)).coerceAtLeast(0f)
                        val srcW = size.width / (zoomFactor * scale)
                        val srcH = size.height / (zoomFactor * scale)

                        drawImage(
                            image = currentBitmap.asImageBitmap(),
                            srcOffset = IntOffset(srcX.toInt(), srcY.toInt()),
                            srcSize = IntSize(srcW.toInt(), srcH.toInt()),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.toInt(), size.height.toInt())
                        )

                        // Center crosshairs
                        val crossHairLength = 16.dp.toPx()
                        val crossHairGap = 4.dp.toPx()
                        val strokeW = 2.dp.toPx()

                        // Horizontal
                        drawLine(
                            color = primaryColor,
                            start = Offset(loupeCenter.x - crossHairLength, loupeCenter.y),
                            end = Offset(loupeCenter.x - crossHairGap, loupeCenter.y),
                            strokeWidth = strokeW
                        )
                        drawLine(
                            color = primaryColor,
                            start = Offset(loupeCenter.x + crossHairGap, loupeCenter.y),
                            end = Offset(loupeCenter.x + crossHairLength, loupeCenter.y),
                            strokeWidth = strokeW
                        )
                        // Vertical
                        drawLine(
                            color = primaryColor,
                            start = Offset(loupeCenter.x, loupeCenter.y - crossHairLength),
                            end = Offset(loupeCenter.x, loupeCenter.y - crossHairGap),
                            strokeWidth = strokeW
                        )
                        drawLine(
                            color = primaryColor,
                            start = Offset(loupeCenter.x, loupeCenter.y + crossHairGap),
                            end = Offset(loupeCenter.x, loupeCenter.y + crossHairLength),
                            strokeWidth = strokeW
                        )
                    }
                }
            }
        }
    }
}

private fun sortCorners(corners: List<PointF>): List<PointF> {
    val sorted = corners.sortedBy { it.y }
    val top = sorted.take(2).sortedBy { it.x }
    val bottom = sorted.takeLast(2).sortedByDescending { it.x }
    return listOf(top[0], top[1], bottom[0], bottom[1])
}
