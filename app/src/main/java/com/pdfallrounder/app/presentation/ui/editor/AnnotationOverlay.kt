package com.pdfallrounder.app.presentation.ui.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.withSave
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
    defStyleAttr: Int = 0,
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

    // ── PDF Dimensions ──

    private var pdfWidth: Float = 0f
    private var pdfHeight: Float = 0f

    /**
     * Set the PDF page size in points. Used to calculate scaling between
     * screen pixels and PDF coordinate space.
     */
    fun setPdfPageSize(width: Float, height: Float) {
        pdfWidth = width
        pdfHeight = height
        updateMatrices()
        invalidate()
    }

    private val pixelsToPointsMatrix = android.graphics.Matrix()
    private val pointsToPixelsMatrix = android.graphics.Matrix()

    private fun updateMatrices() {
        if ((pdfWidth <= 0f) || (pdfHeight <= 0f) || (width <= 0) || (height <= 0)) return

        // Calculate scale to fit width (matching PDFView's resetView)
        val scale = width.toFloat() / pdfWidth
        val scaledHeight = pdfHeight * scale
        val offsetY = maxOf(0f, (height - scaledHeight) / 2f)

        // pointsToPixels: scale then translate
        pointsToPixelsMatrix.reset()
        pointsToPixelsMatrix.postScale(scale, scale)
        pointsToPixelsMatrix.postTranslate(0f, offsetY)

        // pixelsToPoints: translate then scale (inverse)
        pointsToPixelsMatrix.invert(pixelsToPointsMatrix)
    }

    private fun pixelToPoint(x: Float, y: Float): Pair<Float, Float> {
        val pts = floatArrayOf(x, y)
        pixelsToPointsMatrix.mapPoints(pts)
        return Pair(pts[0], pts[1])
    }

    private var highlightStart = Pair(0f, 0f)
    private var currentHighlightRect = RectF()

    // ── In-progress gesture ──
    private val currentPoints = mutableListOf<Pair<Float, Float>>()
    // Reused across draw calls (rewound before each stroke) to avoid
    // per-frame object allocations during onDraw.
    private val strokePath = android.graphics.Path()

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
        color = 0x40FFFF00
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
        val (ptX, ptY) = pixelToPoint(x, y)

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                when (toolMode) {
                    ToolMode.DRAW -> {
                        currentPoints.clear()
                        currentPoints.add(Pair(ptX, ptY))
                    }
                    ToolMode.HIGHLIGHT,
                    ToolMode.UNDERLINE,
                    ToolMode.STRIKETHROUGH,
                    -> {
                        highlightStart = Pair(ptX, ptY)
                        currentHighlightRect.set(ptX, ptY, ptX, ptY)
                    }
                    ToolMode.TEXT -> {
                        // Position handled on UP
                    }
                    else -> {}
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                when (toolMode) {
                    ToolMode.DRAW -> {
                        currentPoints.add(Pair(ptX, ptY))
                        invalidate()
                    }
                    ToolMode.HIGHLIGHT,
                    ToolMode.UNDERLINE,
                    ToolMode.STRIKETHROUGH,
                    -> {
                        currentHighlightRect.set(
                            minOf(highlightStart.first, ptX),
                            minOf(highlightStart.second, ptY),
                            maxOf(highlightStart.first, ptX),
                            maxOf(highlightStart.second, ptY),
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
                        // Threshold in points (~10pt)
                        if ((currentHighlightRect.width() > 5f) && (currentHighlightRect.height() > 5f)) {
                            onHighlightCompleted?.invoke(RectF(currentHighlightRect))
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.UNDERLINE -> {
                        if ((currentHighlightRect.width() > 5f) && (currentHighlightRect.height() > 5f)) {
                            onUnderlineCompleted?.invoke(RectF(currentHighlightRect))
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.STRIKETHROUGH -> {
                        if ((currentHighlightRect.width() > 5f) && (currentHighlightRect.height() > 5f)) {
                            onStrikethroughCompleted?.invoke(RectF(currentHighlightRect))
                        }
                        currentHighlightRect.setEmpty()
                        invalidate()
                    }
                    ToolMode.TEXT -> {
                        onTextPlaced?.invoke(Pair(ptX, ptY))
                    }
                    else -> {}
                }
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ── Drawing ──

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        canvas.withSave {
            concat(pointsToPixelsMatrix)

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
                    val y = ann.rect.bottom - 1f  // line just below the text (in PDF points)
                    canvas.drawLine(ann.rect.left, y, ann.rect.right, y, strokePaint)
                }
                is PDFAnnotation.Strikethrough -> {
                    strokePaint.color = ann.color
                    strokePaint.strokeWidth = ann.strokeWidthPx
                    val y = (ann.rect.top + ann.rect.bottom) / 2f
                    canvas.drawLine(ann.rect.left, y, ann.rect.right, y, strokePaint)
                }
                is PDFAnnotation.Watermark -> {
                    // Draw watermark as semi-transparent rotated text
                    textPaint.color = ann.color
                    textPaint.textSize = ann.fontSizePx
                    val alpha = (ann.color shr 24) and 0xFF
                    textPaint.alpha = if (alpha > 0x80) alpha else 0x40 
                    canvas.withSave {
                        val cx = pdfWidth / 2f
                        val cy = pdfHeight / 2f
                        rotate(ann.rotationDegrees, cx, cy)
                        val textWidth = textPaint.measureText(ann.text)
                        drawText(ann.text, (cx - (textWidth / 2f)), cy, textPaint)
                    }
                    textPaint.alpha = 255
                }
                is PDFAnnotation.Image -> {
                    canvas.drawBitmap(ann.bitmap, null, ann.rect, null)
                }
            }
        }

        // Draw in-progress stroke
        if (currentPoints.size > 1 && toolMode == ToolMode.DRAW) {
            strokePath.rewind()
            currentPoints.forEachIndexed { i, (x, y) ->
                if (i == 0) strokePath.moveTo(x, y) else strokePath.lineTo(x, y)
            }
            canvas.drawPath(strokePath, strokePaint)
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
                    strokePaint.strokeWidth = 2f
                    val y = currentHighlightRect.bottom - 1f
                    canvas.drawLine(currentHighlightRect.left, y, currentHighlightRect.right, y, strokePaint)
                }
                ToolMode.STRIKETHROUGH -> {
                    strokePaint.color = 0xFFFF0000.toInt()
                    strokePaint.strokeWidth = 2f
                    val y = (currentHighlightRect.top + currentHighlightRect.bottom) / 2f
                    canvas.drawLine(currentHighlightRect.left, y, currentHighlightRect.right, y, strokePaint)
                }
                else -> {}
            }
        }

        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrices()
    }
}
