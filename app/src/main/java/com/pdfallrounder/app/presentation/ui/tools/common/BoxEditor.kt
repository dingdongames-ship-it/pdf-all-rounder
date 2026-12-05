package com.pdfallrounder.app.presentation.ui.tools.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.data.tools.ViewBox
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class BoxHandle { TopLeft, TopRight, BottomLeft, BottomRight }

/** What a pointer landed on: a corner handle of box [index], or the inside of box [index]. */
sealed interface BoxHit {
    data class Handle(val index: Int, val handle: BoxHandle) : BoxHit
    data class Inside(val index: Int) : BoxHit
}

/** Pointer-to-[ViewBox] math for [BoxEditor]. All values are fractions 0..1 of the page as shown. */
internal object BoxEditorMath {
    /** Smallest box side, as a fraction of the page side. */
    const val MIN_SIZE = 0.02f

    /** Box spanned by a drag from (startU, startV) to (endU, endV), clamped, at least [MIN_SIZE] each side. */
    fun create(startU: Float, startV: Float, endU: Float, endV: Float): ViewBox {
        val (l, r) = span(startU, endU)
        val (t, b) = span(startV, endV)
        return ViewBox(l, t, r, b)
    }

    private fun span(start: Float, end: Float): Pair<Float, Float> {
        val s = start.coerceIn(0f, 1f)
        val e = end.coerceIn(0f, 1f)
        var lo = min(s, e)
        var hi = max(s, e)
        if (hi - lo < MIN_SIZE) {
            // Grow from the start point towards the drag direction, then keep it on the page.
            if (end >= start) hi = lo + MIN_SIZE else lo = hi - MIN_SIZE
            if (hi > 1f) { hi = 1f; lo = 1f - MIN_SIZE }
            if (lo < 0f) { lo = 0f; hi = MIN_SIZE }
        }
        return lo to hi
    }

    /** [box] shifted by (du, dv), stopped at the page edges, size unchanged. */
    fun move(box: ViewBox, du: Float, dv: Float): ViewBox {
        val dx = du.coerceIn(-box.left, 1f - box.right)
        val dy = dv.coerceIn(-box.top, 1f - box.bottom)
        return ViewBox(box.left + dx, box.top + dy, box.right + dx, box.bottom + dy)
    }

    /** [box] with corner [handle] dragged to (u, v); the opposite corner stays put. */
    fun resize(box: ViewBox, handle: BoxHandle, u: Float, v: Float): ViewBox {
        var l = box.left
        var t = box.top
        var r = box.right
        var b = box.bottom
        when (handle) {
            BoxHandle.TopLeft, BoxHandle.BottomLeft -> l = u.coerceIn(0f, r - MIN_SIZE)
            BoxHandle.TopRight, BoxHandle.BottomRight -> r = u.coerceIn(l + MIN_SIZE, 1f)
        }
        when (handle) {
            BoxHandle.TopLeft, BoxHandle.TopRight -> t = v.coerceIn(0f, b - MIN_SIZE)
            BoxHandle.BottomLeft, BoxHandle.BottomRight -> b = v.coerceIn(t + MIN_SIZE, 1f)
        }
        return ViewBox(l, t, r, b)
    }

    /**
     * What (u, v) hits. Handles of the [selected] box win, then handles of any box, then the
     * inside of the topmost (last) box. [slopU]/[slopV] are the handle touch radius in fractions.
     */
    fun hitTest(boxes: List<ViewBox>, selected: Int?, u: Float, v: Float, slopU: Float, slopV: Float): BoxHit? {
        fun handleAt(i: Int): BoxHit? {
            val bx = boxes[i]
            val corners = listOf(
                BoxHandle.TopLeft to (bx.left to bx.top),
                BoxHandle.TopRight to (bx.right to bx.top),
                BoxHandle.BottomLeft to (bx.left to bx.bottom),
                BoxHandle.BottomRight to (bx.right to bx.bottom),
            )
            for ((h, c) in corners) {
                if (abs(u - c.first) <= slopU && abs(v - c.second) <= slopV) return BoxHit.Handle(i, h)
            }
            return null
        }
        if (selected != null && selected in boxes.indices) handleAt(selected)?.let { return it }
        for (i in boxes.indices.reversed()) handleAt(i)?.let { return it }
        for (i in boxes.indices.reversed()) {
            val bx = boxes[i]
            if (u >= bx.left && u <= bx.right && v >= bx.top && v <= bx.bottom) return BoxHit.Inside(i)
        }
        return null
    }

    /** [boxes] plus [box]; when already at [maxBoxes] the oldest boxes make room (so 1 means replace). */
    fun addBox(boxes: List<ViewBox>, box: ViewBox, maxBoxes: Int): List<ViewBox> {
        val keep = (maxBoxes - 1).coerceAtLeast(0)
        return boxes.takeLast(min(boxes.size, keep)) + box
    }

    fun replace(boxes: List<ViewBox>, index: Int, box: ViewBox): List<ViewBox> =
        boxes.mapIndexed { i, b -> if (i == index) box else b }
}

private class DragState {
    var mode: DragMode? = null
    var working: List<ViewBox> = emptyList()
}

private sealed interface DragMode {
    data class Create(val index: Int, val startU: Float, val startV: Float) : DragMode
    data class Move(val index: Int, val original: ViewBox, val startU: Float, val startV: Float) : DragMode
    data class Resize(val index: Int, val handle: BoxHandle) : DragMode
}

/**
 * Shows [pageBitmap] at its aspect ratio with [boxes] drawn over it. Drag on an empty area to
 * draw a box, drag a corner handle to resize, drag inside a box to move it, tap to select.
 * Box coordinates are [ViewBox] fractions of the displayed bitmap. With [maxBoxes] = 1 a new
 * drag replaces the existing box.
 */
@Composable
fun BoxEditor(
    pageBitmap: ImageBitmap,
    boxes: List<ViewBox>,
    selected: Int?,
    onBoxesChange: (List<ViewBox>) -> Unit,
    onSelect: (Int?) -> Unit,
    maxBoxes: Int,
    modifier: Modifier = Modifier,
) {
    val currentBoxes by rememberUpdatedState(boxes)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnChange by rememberUpdatedState(onBoxesChange)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentMax by rememberUpdatedState(maxBoxes)
    // Drag state lives outside composition; [working] is the list as last emitted, so a drag
    // never edits a list that recomposition has not caught up with yet.
    val drag = remember { DragState() }

    val color = MaterialTheme.colorScheme.primary
    val aspect = pageBitmap.width.toFloat() / pageBitmap.height.coerceAtLeast(1)

    Box(modifier = modifier.fillMaxWidth().aspectRatio(aspect)) {
        Image(
            bitmap = pageBitmap,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { p ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val slop = 24.dp.toPx()
                        val hit = BoxEditorMath.hitTest(currentBoxes, currentSelected, p.x / w, p.y / h, slop / w, slop / h)
                        currentOnSelect(
                            when (hit) {
                                is BoxHit.Handle -> hit.index
                                is BoxHit.Inside -> hit.index
                                null -> null
                            },
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val u = p.x / w
                            val v = p.y / h
                            val slop = 24.dp.toPx()
                            val list = currentBoxes
                            drag.working = list
                            when (val hit = BoxEditorMath.hitTest(list, currentSelected, u, v, slop / w, slop / h)) {
                                is BoxHit.Handle -> {
                                    drag.mode = DragMode.Resize(hit.index, hit.handle)
                                    currentOnSelect(hit.index)
                                }
                                is BoxHit.Inside -> {
                                    drag.mode = DragMode.Move(hit.index, list[hit.index], u, v)
                                    currentOnSelect(hit.index)
                                }
                                null -> {
                                    val next = BoxEditorMath.addBox(list, BoxEditorMath.create(u, v, u, v), currentMax)
                                    drag.mode = DragMode.Create(next.lastIndex, u, v)
                                    drag.working = next
                                    currentOnChange(next)
                                    currentOnSelect(next.lastIndex)
                                }
                            }
                        },
                        onDragEnd = { drag.mode = null },
                        onDragCancel = { drag.mode = null },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val u = change.position.x / w
                            val v = change.position.y / h
                            val list = drag.working
                            val updated = when (val m = drag.mode) {
                                is DragMode.Create -> m.index to BoxEditorMath.create(m.startU, m.startV, u, v)
                                is DragMode.Move -> m.index to BoxEditorMath.move(m.original, u - m.startU, v - m.startV)
                                is DragMode.Resize -> list.getOrNull(m.index)?.let { m.index to BoxEditorMath.resize(it, m.handle, u, v) }
                                null -> null
                            }
                            if (updated != null && updated.first in list.indices) {
                                val next = BoxEditorMath.replace(list, updated.first, updated.second)
                                drag.working = next
                                currentOnChange(next)
                            }
                        },
                    )
                },
        ) {
            val stroke = 2.dp.toPx()
            val handleR = 7.dp.toPx()
            boxes.forEachIndexed { i, b ->
                val tl = Offset(b.left * size.width, b.top * size.height)
                val sz = Size((b.right - b.left) * size.width, (b.bottom - b.top) * size.height)
                drawRect(color.copy(alpha = 0.15f), topLeft = tl, size = sz)
                drawRect(color, topLeft = tl, size = sz, style = Stroke(width = stroke))
                if (i == selected) {
                    listOf(
                        tl,
                        Offset(tl.x + sz.width, tl.y),
                        Offset(tl.x, tl.y + sz.height),
                        Offset(tl.x + sz.width, tl.y + sz.height),
                    ).forEach { drawCircle(color, radius = handleR, center = it) }
                }
            }
        }
    }
}
