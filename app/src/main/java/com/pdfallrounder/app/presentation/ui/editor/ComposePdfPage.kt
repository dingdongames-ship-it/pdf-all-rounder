package com.pdfallrounder.app.presentation.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/**
 * Describes exactly where the PDF bitmap is rendered on screen.
 * Both the page Canvas and the annotation overlay must use this
 * identical transform so that coordinates line up pixel-perfectly.
 */
data class RenderTransform(
    /** Total zoom (fitWidth × pinch scale). */
    val scale: Float = 1f,
    /** Pan offset from pinch gestures. */
    val panOffset: Offset = Offset.Zero,
    /** Canvas width in pixels (from onSizeChanged). */
    val canvasW: Float = 1f,
    /** Canvas height in pixels. */
    val canvasH: Float = 1f,
    /** Bitmap (PDF page) width in pixels. */
    val bitmapW: Float = 1f,
    /** Bitmap height in pixels. */
    val bitmapH: Float = 1f
) {
    /** The top-left corner of the rendered bitmap on screen. */
    val renderOffsetX: Float
        get() = (canvasW - bitmapW * scale) / 2f + panOffset.x
    val renderOffsetY: Float
        get() = (canvasH - bitmapH * scale) / 2f + panOffset.y

    /** Convert a screen-space tap/drag position to PDF-point coordinates. */
    fun screenToPdf(screenPos: Offset): Pair<Float, Float> {
        if (bitmapW <= 0f || bitmapH <= 0f || scale <= 0f) return screenPos.x to screenPos.y
        val pdfX = (screenPos.x - renderOffsetX) / scale
        val pdfY = (screenPos.y - renderOffsetY) / scale
        return pdfX to pdfY
    }

    /** Convert PDF-point coordinates back to screen space. */
    fun pdfToScreen(pdfX: Float, pdfY: Float): Offset {
        return Offset(pdfX * scale + renderOffsetX, pdfY * scale + renderOffsetY)
    }
}

/**
 * Pure Compose Canvas PDF page renderer with pinch-to-zoom, pan, double-tap zoom,
 * and page-swiping without gesture conflict.
 *
 * Resolves gesture contention: when not zoomed in, horizontal swipes trigger page transitions
 * instead of being intercepted by panning. Panning is enabled when zoomed in.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ComposePdfPage(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    onTransformChanged: (RenderTransform) -> Unit = {},
    onSwipeNext: () -> Unit = {},
    onSwipePrevious: () -> Unit = {}
) {
    if (bitmap == null) return

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var initialized by remember(bitmap) { mutableStateOf(false) }
    // Canvas size is set on first draw; we store it for the RenderTransform.
    var canvasW by remember(bitmap) { mutableFloatStateOf(0f) }
    var canvasH by remember(bitmap) { mutableFloatStateOf(0f) }

    fun emitTransform(w: Float, h: Float) {
        onTransformChanged(
            RenderTransform(
                scale = scale,
                panOffset = offset,
                canvasW = w,
                canvasH = h,
                bitmapW = bitmap.width.toFloat(),
                bitmapH = bitmap.height.toFloat()
            )
        )
    }

    val fitWidth = if (canvasW > 0 && bitmap.width > 0) canvasW / bitmap.width else 1f
    val isZoomed = scale > fitWidth * 1.05f

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(0.15f, 8f)
        val scaledW = bitmap.width * scale
        val scaledH = bitmap.height * scale
        offset = Offset(
            x = (offset.x + panChange.x).coerceIn(
                if (scaledW > 0) -(scaledW - 100f) else 0f,
                if (scaledW > 0) (scaledW - 100f) else 0f
            ),
            y = (offset.y + panChange.y).coerceIn(
                if (scaledH > 200f) -(scaledH - 200f) else -50f,
                if (scaledH > 200f) 50f else 50f
            )
        )
        emitTransform(canvasW, canvasH)
    }

    var totalDragX by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .transformable(
                state = transformState,
                canPan = { isZoomed }
            )
            .pointerInput(bitmap, isZoomed) {
                if (!isZoomed) {
                    detectHorizontalDragGestures(
                        onDragStart = { totalDragX = 0f },
                        onDragEnd = {
                            if (totalDragX < -80f) {
                                onSwipeNext()
                            } else if (totalDragX > 80f) {
                                onSwipePrevious()
                            }
                            totalDragX = 0f
                        },
                        onDragCancel = { totalDragX = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            totalDragX += dragAmount
                        }
                    )
                }
            }
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        val fw = size.width.toFloat() / bitmap.width
                        scale = if (scale <= fw * 1.1f) fw * 2f else fw
                        offset = Offset.Zero
                        emitTransform(size.width.toFloat(), size.height.toFloat())
                    }
                )
            }
    ) {
        // Store canvas dimensions for the transform.
        canvasW = size.width
        canvasH = size.height

        // Initialize to fit-width on first measurement.
        if (!initialized && canvasW > 0f && bitmap.width > 0) {
            val fw = canvasW / bitmap.width
            scale = fw
            offset = Offset.Zero
            initialized = true
            emitTransform(canvasW, canvasH)
        }

        val scaledW = bitmap.width * scale
        val scaledH = bitmap.height * scale
        val offX = (canvasW - scaledW) / 2f + offset.x
        val offY = (canvasH - scaledH) / 2f + offset.y

        translate(offX, offY) {
            drawImage(
                image = imageBitmap,
                dstSize = IntSize(scaledW.toInt(), scaledH.toInt())
            )
        }
    }
}
