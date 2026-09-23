package com.pdfallrounder.app.presentation.ui.editor

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.OpenInFull

/**
 * Draggable + resizable placement overlay for watermark text or signature bitmap.
 */
@Composable
fun PlacementOverlay(
    pdfPageSize: Pair<Int, Int>,
    watermarkText: String? = null,
    signatureBitmap: Bitmap? = null,
    onConfirm: (RectF) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val pdfW = pdfPageSize.first.toFloat()
    val pdfH = pdfPageSize.second.toFloat()

    var posX by remember { mutableFloatStateOf(100f) }
    var posY by remember { mutableFloatStateOf(200f) }
    var sizeW by remember { mutableFloatStateOf(200f) }
    var sizeH by remember { mutableFloatStateOf(80f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Dark background
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))

        // Draggable content
        Box(
            modifier = Modifier
                .offset { IntOffset(posX.roundToInt(), posY.roundToInt()) }
                .width(with(density) { sizeW.toDp() })
                .height(with(density) { sizeH.toDp() })
                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        posX += dragAmount.x
                        posY += dragAmount.y
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (watermarkText != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawContext.canvas.nativeCanvas.drawText(
                                watermarkText,
                                size.width / 2f,
                                size.height / 2f + 8f,
                                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.GRAY
                                    textSize = 24f
                                    textAlign = android.graphics.Paint.Align.CENTER
                                    alpha = 0x80
                                }
                            )
                        }
                )
            } else if (signatureBitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = signatureBitmap.asImageBitmap(),
                    contentDescription = "Signature",
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            }
        }

        // Resize handle
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (posX + sizeW - 20).roundToInt(),
                        (posY + sizeH - 20).roundToInt()
                    )
                }
                .size(32.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { _, dragAmount ->
                        sizeW = (sizeW + dragAmount.x).coerceAtLeast(60f)
                        sizeH = (sizeH + dragAmount.y).coerceAtLeast(40f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.OpenInFull, "Resize", tint = Color.White, modifier = Modifier.size(16.dp))
        }

        // Confirm button (top-right)
        FloatingActionButton(
            onClick = {
                val rect = RectF(
                    posX * pdfW / screenW,
                    posY * pdfH / screenH,
                    (posX + sizeW) * pdfW / screenW,
                    (posY + sizeH) * pdfH / screenH
                )
                onConfirm(rect)
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).size(48.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            elevation = FloatingActionButtonDefaults.elevation(4.dp)
        ) {
            Icon(Icons.Default.Check, "Confirm", tint = Color.White)
        }

        // Cancel button (top-left)
        FloatingActionButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp).size(48.dp),
            containerColor = MaterialTheme.colorScheme.error,
            elevation = FloatingActionButtonDefaults.elevation(4.dp)
        ) {
            Icon(Icons.Default.Close, "Cancel", tint = Color.White)
        }
    }
}
