package com.pdfallrounder.app.presentation.ui.editor

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.domain.model.PDFAnnotation
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Compose Canvas annotation overlay.
 *
 * Receives the full [RenderTransform] from [ComposePdfPage] so that
 * coordinate conversion and drawing use the exact same math.
 * This guarantees annotations land exactly where the user taps/drags,
 * regardless of zoom level or pan offset.
 */
@Composable
fun ComposeAnnotationOverlay(
    annotations: List<PDFAnnotation>,
    toolMode: AnnotationOverlay.ToolMode,
    pdfPageSize: Pair<Int, Int>,
    /** Full render transform from ComposePdfPage — must match exactly. */
    renderTransform: RenderTransform,
    modifier: Modifier = Modifier,
    onStrokeCompleted: (List<Pair<Float, Float>>) -> Unit = {},
    onHighlightCompleted: (RectF) -> Unit = {},
    onUnderlineCompleted: (RectF) -> Unit = {},
    onStrikethroughCompleted: (RectF) -> Unit = {},
    onTextPlaced: (Pair<Float, Float>) -> Unit = {}
) {
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var highlightStart by remember { mutableStateOf(Offset.Zero) }
    var currentHighlightRect by remember { mutableStateOf(Offset.Zero to Offset.Zero) }

    val needsInteraction = toolMode != AnnotationOverlay.ToolMode.NONE

    // The gesture handlers below are started once per tool mode, so they must read the
    // *latest* transform (zoom, pan, and screen size can all change while drawing, e.g. when
    // the ad banner hides). Reading a stale transform made finished strokes jump to the
    // wrong place on the page.
    val latestTransform by rememberUpdatedState(renderTransform)

    Canvas(
        modifier = if (needsInteraction) {
            modifier
                .fillMaxSize()
                .pointerInput(toolMode) {
                    // Same correction the drawing code applies: use this overlay's real size.
                    fun liveTransform(): RenderTransform {
                        val rt = latestTransform
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        return if (w > 0f && h > 0f && (w != rt.canvasW || h != rt.canvasH)) {
                            rt.copy(canvasW = w, canvasH = h)
                        } else rt
                    }
                    when (toolMode) {
                    AnnotationOverlay.ToolMode.DRAW -> {
                        detectDragGestures(
                            onDragStart = { pos ->
                                currentPoints.clear()
                                currentPoints.add(pos)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                currentPoints.add(change.position)
                            },
                            onDragEnd = {
                                if (currentPoints.size > 1) {
                                    val rt = liveTransform()
                                    val pdfPoints = currentPoints.map { pt ->
                                        rt.screenToPdf(pt)
                                    }
                                    onStrokeCompleted(pdfPoints)
                                }
                                currentPoints.clear()
                            },
                            onDragCancel = { currentPoints.clear() }
                        )
                    }
                    AnnotationOverlay.ToolMode.HIGHLIGHT,
                    AnnotationOverlay.ToolMode.UNDERLINE,
                    AnnotationOverlay.ToolMode.STRIKETHROUGH -> {
                        detectDragGestures(
                            onDragStart = { pos ->
                                highlightStart = pos
                                currentHighlightRect = pos to pos
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val s = highlightStart
                                val e = change.position
                                currentHighlightRect = Offset(
                                    min(s.x, e.x), min(s.y, e.y)
                                ) to Offset(
                                    max(s.x, e.x), max(s.y, e.y)
                                )
                            },
                            onDragEnd = {
                                val (tl, br) = currentHighlightRect
                                val w = br.x - tl.x
                                val h = br.y - tl.y
                                if (w > 10f && h > 10f) {
                                    val rt = liveTransform()
                                    val (l, t) = rt.screenToPdf(tl)
                                    val (r, b) = rt.screenToPdf(br)
                                    val rect = RectF(
                                        min(l, r), min(t, b),
                                        max(l, r), max(t, b)
                                    )
                                    when (toolMode) {
                                        AnnotationOverlay.ToolMode.HIGHLIGHT -> onHighlightCompleted(rect)
                                        AnnotationOverlay.ToolMode.UNDERLINE -> onUnderlineCompleted(rect)
                                        AnnotationOverlay.ToolMode.STRIKETHROUGH -> onStrikethroughCompleted(rect)
                                        else -> Unit
                                    }
                                }
                                currentHighlightRect = Offset.Zero to Offset.Zero
                            },
                            onDragCancel = {
                                currentHighlightRect = Offset.Zero to Offset.Zero
                            }
                        )
                    }
                    AnnotationOverlay.ToolMode.TEXT -> {
                        detectTapGestures { pos ->
                            val rt = liveTransform()
                            val (px, py) = rt.screenToPdf(pos)
                            onTextPlaced(px to py)
                        }
                    }
                    else -> Unit
                }
                }
            } else {
                modifier.fillMaxSize()
            }
    ) {
        val rt = renderTransform
        val canvasW = size.width
        val canvasH = size.height

        // Verify our Canvas size matches what PdfPage reported.
        // If not (e.g. first frame), build a corrected transform.
        val effectiveRt = if (canvasW != rt.canvasW || canvasH != rt.canvasH) {
            rt.copy(canvasW = canvasW, canvasH = canvasH)
        } else {
            rt
        }

        // ── Draw completed annotations ──
        for (ann in annotations) {
            when (ann) {
                is PDFAnnotation.PathStroke -> drawPathStroke(ann, effectiveRt)
                is PDFAnnotation.TextBox -> drawTextAnnotation(ann, effectiveRt)
                is PDFAnnotation.Highlight -> drawHighlight(ann, effectiveRt)
                is PDFAnnotation.Underline -> drawUnderline(ann, effectiveRt)
                is PDFAnnotation.Strikethrough -> drawStrikethrough(ann, effectiveRt)
                is PDFAnnotation.Watermark -> drawWatermark(ann, effectiveRt)
                is PDFAnnotation.Image -> drawImageAnnotation(ann, effectiveRt)
            }
        }

        // ── Draw in-progress stroke ──
        if (currentPoints.size > 1 && toolMode == AnnotationOverlay.ToolMode.DRAW) {
            val path = Path().apply {
                moveTo(currentPoints[0].x, currentPoints[0].y)
                for (i in 1 until currentPoints.size) lineTo(currentPoints[i].x, currentPoints[i].y)
            }
            drawPath(
                path = path, color = Color(0xFF0000FF),
                style = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }

        // ── Draw in-progress highlight / underline / strikethrough ──
        val (hlTL, hlBR) = currentHighlightRect
        if (hlTL != Offset.Zero || hlBR != Offset.Zero) {
            val w = hlBR.x - hlTL.x
            val h = hlBR.y - hlTL.y
            if (w > 5f && h > 5f) {
                when (toolMode) {
                    AnnotationOverlay.ToolMode.HIGHLIGHT -> {
                        drawRect(color = Color(0x40FFFF00), topLeft = hlTL, size = Size(w, h))
                        drawRect(
                            color = Color(0xFFFFD700), topLeft = hlTL, size = Size(w, h),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    AnnotationOverlay.ToolMode.UNDERLINE -> {
                        val y = hlBR.y - 1.dp.toPx()
                        drawLine(Color(0xFFFF0000), Offset(hlTL.x, y), Offset(hlBR.x, y), 2.dp.toPx())
                    }
                    AnnotationOverlay.ToolMode.STRIKETHROUGH -> {
                        val y = (hlTL.y + hlBR.y) / 2f
                        drawLine(Color(0xFFFF0000), Offset(hlTL.x, y), Offset(hlBR.x, y), 2.dp.toPx())
                    }
                    else -> Unit
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════════
//  Draw helpers — all use the shared RenderTransform so coordinates match
//  the PDF bitmap exactly.
// ════════════════════════════════════════════════════════════════════════════════

/** Apply the PDF-page transform so we can draw in PDF-point coordinates. */
private inline fun DrawScope.withPdfTransform(rt: RenderTransform, block: DrawScope.() -> Unit) {
    withTransform({
        translate(rt.renderOffsetX, rt.renderOffsetY)
        scale(rt.scale, rt.scale, pivot = Offset.Zero)
    }, block)
}

private fun DrawScope.drawPathStroke(ann: PDFAnnotation.PathStroke, rt: RenderTransform) {
    withPdfTransform(rt) {
        drawContext.canvas.nativeCanvas.drawPath(
            ann.path,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = ann.color
                strokeWidth = ann.strokeWidthPx
            }
        )
    }
}

private fun DrawScope.drawTextAnnotation(ann: PDFAnnotation.TextBox, rt: RenderTransform) {
    withPdfTransform(rt) {
        drawContext.canvas.nativeCanvas.drawText(
            ann.text, ann.x, ann.y,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = ann.color
                textSize = ann.fontSizePx
            }
        )
    }
}

private fun DrawScope.drawHighlight(ann: PDFAnnotation.Highlight, rt: RenderTransform) {
    withPdfTransform(rt) {
        drawRect(
            Color(ann.color),
            Offset(ann.rect.left, ann.rect.top),
            Size(ann.rect.width(), ann.rect.height())
        )
        drawRect(
            Color(ann.borderColor),
            Offset(ann.rect.left, ann.rect.top),
            Size(ann.rect.width(), ann.rect.height()),
            style = Stroke(width = 2f)
        )
    }
}

private fun DrawScope.drawUnderline(ann: PDFAnnotation.Underline, rt: RenderTransform) {
    withPdfTransform(rt) {
        val y = ann.rect.bottom - 1f
        drawLine(
            Color(ann.color),
            Offset(ann.rect.left, y),
            Offset(ann.rect.right, y),
            ann.strokeWidthPx
        )
    }
}

private fun DrawScope.drawStrikethrough(ann: PDFAnnotation.Strikethrough, rt: RenderTransform) {
    withPdfTransform(rt) {
        val y = (ann.rect.top + ann.rect.bottom) / 2f
        drawLine(
            Color(ann.color),
            Offset(ann.rect.left, y),
            Offset(ann.rect.right, y),
            ann.strokeWidthPx
        )
    }
}

private fun DrawScope.drawWatermark(ann: PDFAnnotation.Watermark, rt: RenderTransform) {
    val cx = if (ann.centerX != 0f) ann.centerX else (rt.bitmapW / 2f)
    val cy = if (ann.centerY != 0f) ann.centerY else (rt.bitmapH / 2f)
    withPdfTransform(rt) {
        drawContext.canvas.nativeCanvas.apply {
            save()
            rotate(ann.rotationDegrees, cx, cy)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = ann.color
                textSize = ann.fontSizePx
                alpha = min(0xFF, ((ann.color shr 24) and 0xFF).coerceAtLeast(0x40))
            }
            val tw = paint.measureText(ann.text)
            drawText(ann.text, cx - tw / 2f, cy, paint)
            restore()
        }
    }
}

private fun DrawScope.drawImageAnnotation(ann: PDFAnnotation.Image, rt: RenderTransform) {
    withPdfTransform(rt) {
        drawContext.canvas.nativeCanvas.drawBitmap(
            ann.bitmap, null,
            android.graphics.RectF(ann.rect.left, ann.rect.top, ann.rect.right, ann.rect.bottom),
            android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (ann.alpha.coerceIn(0f, 1f) * 255f).toInt()
            }
        )
    }
}
