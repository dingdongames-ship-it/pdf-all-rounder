package com.pdfallrounder.app.presentation.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Custom [View] that renders a PDF page [Bitmap] with pinch-to-zoom
 * and pan gestures.
 *
 * The owner (Compose / ViewModel) supplies the current page bitmap and
 * re-renders it when zoom changes significantly.
 */
class PDFView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // ── State ──

    /** The bitmap to draw. Set by the ViewModel after rendering. */
    var pageBitmap: Bitmap? = null
        set(value) {
            if (field === value) return
            field = value
            resetView()
            invalidate()
        }

    /** Callback when zoom level changes (so ViewModel can re-render at new res). */
    var onZoomChanged: ((Float) -> Unit)? = null

    /** Called on a confirmed single tap (not a double-tap zoom) — used to show/hide the toolbars. */
    var onSingleTap: (() -> Unit)? = null

    /**
     * Highlight rectangles in PDF coordinate space (before transform).
     * Each [RectF] is in {left, top, right, bottom} format matching
     * the PDF page coordinate system.
     */
    var highlightRects: List<android.graphics.RectF> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** Index of the currently active (highlighted) search result, or -1 for none. */
    var currentHighlightIndex: Int = -1
        set(value) {
            field = value
            invalidate()
        }

    /** Current zoom scale. */
    private var currentZoom = 1.0f

    /** Default zoom that keeps the complete page visible inside the view. */
    private var fitPageZoom = 1.0f

    // ── Transform ──

    private val transform = Matrix()
    private val displayRect = RectF()

    // ── Gesture detectors ──

    private val scaleDetector: ScaleGestureDetector
    private val gestureDetector: GestureDetector

    // ── Paint ──

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Semi-transparent yellow highlight fill for search results. */
    private val highlightFill = Paint().apply {
        color = 0x40FFFF00
        style = Paint.Style.FILL
    }

    /** Border stroke for non-active search results. */
    private val highlightStroke = Paint().apply {
        color = 0xFFFFD700.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }

    /** More opaque fill for the active (current) search result. */
    private val highlightActiveFill = Paint().apply {
        color = 0x80FF8800.toInt()
        style = Paint.Style.FILL
    }

    /** Thicker border for the active search result. */
    private val highlightActiveStroke = Paint().apply {
        color = 0xFFFF6600.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    /** Night mode: inverts RGB channels so white pages become dark. */
    var nightMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** Paint that inverts RGB while preserving alpha — used for night mode. */
    private val inversionPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(
            android.graphics.ColorMatrix(
                floatArrayOf(
                    -1f,  0f,  0f, 0f, 255f,
                     0f, -1f,  0f, 0f, 255f,
                     0f,  0f, -1f, 0f, 255f,
                     0f,  0f,  0f, 1f,   0f
                )
            )
        )
    }

    init {
        scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val focusX = detector.focusX
                val focusY = detector.focusY
                val factor = detector.scaleFactor

                val newZoom = (currentZoom * factor).coerceIn(fitPageZoom, fitPageZoom * 5f)
                val appliedFactor = newZoom / currentZoom
                currentZoom = newZoom
                transform.postScale(appliedFactor, appliedFactor, focusX, focusY)
                clampTransform()
                invalidate()
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                onZoomChanged?.invoke(currentZoom)
            }
        })

        gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float
            ): Boolean {
                transform.postTranslate(-dx, -dy)
                clampTransform()
                invalidate()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onSingleTap?.invoke()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val targetZoom = if (currentZoom <= fitPageZoom * 1.1f) fitPageZoom * 2f else fitPageZoom
                val factor = targetZoom / currentZoom
                currentZoom = targetZoom
                transform.postScale(factor, factor, e.x, e.y)
                clampTransform()
                onZoomChanged?.invoke(currentZoom)
                invalidate()
                return true
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                transform.postTranslate(-velocityX * 0.1f, -velocityY * 0.1f)
                clampTransform()
                invalidate()
                return true
            }
        })
    }

    // ── Touch handling ──

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    // ── Drawing ──

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = pageBitmap ?: return

        canvas.save()
        canvas.concat(transform)

        // Draw the page bitmap
        val paint = if (nightMode) inversionPaint else bitmapPaint
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        // Draw search highlight rectangles (in PDF coordinate space)
        if (highlightRects.isNotEmpty()) {
            for (i in highlightRects.indices) {
                val rect = highlightRects[i]
                val isCurrent = i == currentHighlightIndex

                val fillPaint = if (isCurrent) highlightActiveFill else highlightFill
                val strokePaint = if (isCurrent) highlightActiveStroke else highlightStroke

                canvas.drawRect(rect, fillPaint)
                canvas.drawRect(rect, strokePaint)
            }
        }

        canvas.restore()
    }

    // ── Layout ──

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetView()
    }

    private fun resetView() {
        val bitmap = pageBitmap ?: return
        if (width == 0 || height == 0) return

        fitPageZoom = min(
            width.toFloat() / bitmap.width.coerceAtLeast(1),
            height.toFloat() / bitmap.height.coerceAtLeast(1)
        )
        currentZoom = fitPageZoom

        transform.reset()
        transform.postScale(currentZoom, currentZoom)

        val scaledH = bitmap.height * currentZoom
        val offsetY = max(0f, (height - scaledH) / 2f)
        transform.postTranslate(0f, offsetY)
        clampTransform()
    }

    /** Clamp panning so the page doesn't scroll off-screen completely. */
    private fun clampTransform() {
        val bitmap = pageBitmap ?: return
        val rect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        transform.mapRect(displayRect, rect)

        var dx = 0f
        var dy = 0f
        if (displayRect.width() < width) {
            dx = (width - displayRect.width()) / 2f - displayRect.left
        } else {
            if (displayRect.left > 0f) dx = -displayRect.left
            if (displayRect.right < width) dx = width - displayRect.right
        }
        if (displayRect.height() < height) {
            dy = (height - displayRect.height()) / 2f - displayRect.top
        } else {
            if (displayRect.top > 0f) dy = -displayRect.top
            if (displayRect.bottom < height) dy = height - displayRect.bottom
        }
        transform.postTranslate(dx, dy)
    }
}
