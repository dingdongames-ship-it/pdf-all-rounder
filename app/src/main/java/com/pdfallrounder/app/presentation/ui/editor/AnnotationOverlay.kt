package com.pdfallrounder.app.presentation.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.pdfallrounder.app.domain.model.PDFAnnotation

/**
 * Transparent overlay [View] that renders all annotations for the current
 * page on an Android [Canvas]. Also captures touch input when in drawing mode.
 *
 * This View does NOT persist anything to the PDF — Save must be triggered
 * explicitly by the user, at which point the ViewModel serialises the
 * annotations to the native PDFium byte stream.
 */
class AnnotationOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // ── Drawing state ──

    /** All annotations for the currently visible page. */
    var annotations: List<PDFAnnotation> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** Callback when a new path stroke is completed (finger lifted). */
    var onStrokeCompleted: ((List<Pair<Float, Float>>) -> Unit)? = null

    /** Callback when a highlight rectangle is completed. */
    var onHighlightCompleted: ((RectF) -> Unit)? = null

    /** Callback when an underline rectangle is completed. */
    var onUnderlineCompleted: ((RectF) -> Unit)? = null

    /** Callback when a strikethrough rectangle is completed. */
    var onStrikethroughCompleted: ((RectF) -> Unit)? = null

    /** Callback when a text tap location is chosen (to place a text box). */
    var onTextPlaced: ((Pair<Float, Float>) -> Unit)? = null

    /** Current tool mode — determines how touch is interpreted. */
    var toolMode: ToolMode = ToolMode.NONE

    // ── In-progress gesture ──

    private val currentPoints = mutableListOf<Pair<Float, Float>>()
    private var highlightStart = Pair(0f, 0f)
    private var currentHighlightRect = RectF()

    // ── Paints ──

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFF0000FF.toInt()
        strokeWidth = 4f
    }

    private val highlightFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x40FFFF00.toInt()
    }

    private val highlightStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0xFFFFD700.toInt()
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        textSize = 24f
    }

    enum class ToolMode {
        /** No tool — touch passes through to PDFView for scrolling/zooming. */
        NONE,

        /** Freehand drawing. */
        DRAW,

        /** Highlight rectangle. */
        HIGHLIGHT,

        /** Underline — drag across text to draw a line below it. */
        UNDERLINE,

        /** Strikethrough — drag across text to draw a line through it. */
        STRIKETHROUGH,

        /** Place text (single tap to position). */
        TEXT
    }

    // ── Touch handling ──

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (toolMode == ToolMode.NONE) return false

        val x = event.x
        val y = event.y

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                when (toolMode) {
                    ToolMode.DRAW -> {
                        currentPoints.clear()
                        currentPoints.add(Pair(x, y))
                    }
                    ToolMode.HIGHLIGHT,
                    ToolMode.UNDERLINE,
                    ToolMode.STRIKETHROUGH -> {
                        highlightStart = Pair(x, y)
                        currentHighlightRect.set(x, y, x, y)
                    }
                    ToolMode.TEXT -> {
                        // Single tap places a text box — callback handled on UP
                    }
                    else -> {}
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                when (toolMode) {
                    ToolMode.DRAW -> {
                        currentPoints.add(Pair(x, y))
                        invalidate()
                    }
                    ToolMode.HIGHLIGHT,
                    ToolMode.UNDERLINE,
                    ToolMode.STRIKETHROUGH -> {
                        currentHighlightRect.set(
                            minOf(highlightStart.first, x),
                            minOf(highlightStart.second, y),
                            maxOf(highlightStart.first, x),
                            maxOf(highlightStart.second, y)
                        )
                        invalidate()
                    }
                    else -> {}
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                when (toolMode) {
                    ToolMode.DRAW -> {
                        if (currentPoints.size > 1) {
                            onStrokeCompleted?.invoke(currentPoints.toList())
                        }
                        currentPoints.clear()
                        invalidate()
                    }
                    ToolMode.HIGHLIGHT -> {
                        if (currentHighlightRect.width() > 10f && currentHighlightRect.height() > 10f) {
                            onHighlightCompleted?.invoke(currentHighlightRect)
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.UNDERLINE -> {
                        if (currentHighlightRect.width() > 10f && currentHighlightRect.height() > 10f) {
                            onUnderlineCompleted?.invoke(currentHighlightRect)
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.STRIKETHROUGH -> {
                        if (currentHighlightRect.width() > 10f && currentHighlightRect.height() > 10f) {
                            onStrikethroughCompleted?.invoke(currentHighlightRect)
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.TEXT -> {
                        onTextPlaced?.invoke(Pair(x, y))
                    }
                    else -> {}
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    // ── Drawing ──

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw completed annotations
        for (ann in annotations) {
            when (ann) {
                is PDFAnnotation.PathStroke -> {
                    strokePaint.color = ann.color
                    strokePaint.strokeWidth = ann.strokeWidthPx
                    canvas.drawPath(ann.path, strokePaint)
                }
                is PDFAnnotation.TextBox -> {
                    textPaint.color = ann.color
                    textPaint.textSize = ann.fontSizePx
                    canvas.drawText(ann.text, ann.x, ann.y, textPaint)
                }
                is PDFAnnotation.Highlight -> {
                    highlightFillPaint.color = ann.color
                    highlightStrokePaint.color = ann.borderColor
                    canvas.drawRect(ann.rect, highlightFillPaint)
                    canvas.drawRect(ann.rect, highlightStrokePaint)
                }
                is PDFAnnotation.Underline -> {
                    strokePaint.color = ann.color
                    strokePaint.strokeWidth = ann.strokeWidthPx
                    val y = ann.rect.bottom - 2f  // line just below the text
                    canvas.drawLine(ann.rect.left, y, ann.rect.right, y, strokePaint)
                }
                is PDFAnnotation.Strikethrough -> {
                    strokePaint.color = ann.color
                    strokePaint.strokeWidth = ann.strokeWidthPx
                    val y = (ann.rect.top + ann.rect.bottom) / 2f  // through the middle
                    canvas.drawLine(ann.rect.left, y, ann.rect.right, y, strokePaint)
                }
                is PDFAnnotation.Watermark -> {
                    // Draw watermark as semi-transparent rotated text
                    textPaint.color = ann.color
                    textPaint.textSize = ann.fontSizePx
                    val alpha = (ann.color shr 24) and 0xFF
                    textPaint.alpha = if (alpha > 0x80) alpha else 0x40 // cap visibility
                    canvas.save()
                    val cx = width / 2f
                    val cy = height / 2f
                    canvas.rotate(ann.rotationDegrees, cx, cy)
                    // Measure text for centering
                    val textWidth = textPaint.measureText(ann.text)
                    canvas.drawText(ann.text, cx - textWidth / 2f, cy, textPaint)
                    canvas.restore()
                    textPaint.alpha = 255  // restore
                }
            }  // close when
        }  // close for

        // Draw in-progress stroke
        if (currentPoints.size > 1 && toolMode == ToolMode.DRAW) {
            val path = android.graphics.Path().apply {
                currentPoints.forEachIndexed { i, (x, y) ->
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            canvas.drawPath(path, strokePaint)
        }

        // Draw in-progress highlight / underline / strikethrough
        if (!currentHighlightRect.isEmpty) {
            when (toolMode) {
                ToolMode.HIGHLIGHT -> {
                    canvas.drawRect(currentHighlightRect, highlightFillPaint)
                    canvas.drawRect(currentHighlightRect, highlightStrokePaint)
                }
                ToolMode.UNDERLINE -> {
                    strokePaint.color = 0xFFFF0000.toInt()
                    strokePaint.strokeWidth = 3f
                    val y = currentHighlightRect.bottom - 2f
                    canvas.drawLine(currentHighlightRect.left, y, currentHighlightRect.right, y, strokePaint)
                }
                ToolMode.STRIKETHROUGH -> {
                    strokePaint.color = 0xFFFF0000.toInt()
                    strokePaint.strokeWidth = 3f
                    val y = (currentHighlightRect.top + currentHighlightRect.bottom) / 2f
                    canvas.drawLine(currentHighlightRect.left, y, currentHighlightRect.right, y, strokePaint)
                }
                else -> {}
            }
        }
    }
}
