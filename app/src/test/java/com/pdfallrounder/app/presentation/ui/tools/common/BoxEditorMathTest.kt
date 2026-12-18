package com.pdfallrounder.app.presentation.ui.tools.common

import com.pdfallrounder.app.data.tools.ViewBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoxEditorMathTest {

    private fun assertBox(e: ViewBox, a: ViewBox) {
        assertEquals("left", e.left, a.left, 1e-4f)
        assertEquals("top", e.top, a.top, 1e-4f)
        assertEquals("right", e.right, a.right, 1e-4f)
        assertEquals("bottom", e.bottom, a.bottom, 1e-4f)
    }

    @Test fun createNormalizesAnyDragDirection() {
        assertBox(ViewBox(0.2f, 0.3f, 0.6f, 0.7f), BoxEditorMath.create(0.2f, 0.3f, 0.6f, 0.7f))
        assertBox(ViewBox(0.2f, 0.3f, 0.6f, 0.7f), BoxEditorMath.create(0.6f, 0.7f, 0.2f, 0.3f))
    }

    @Test fun createEnforcesMinimumSize() {
        assertBox(ViewBox(0.5f, 0.5f, 0.52f, 0.52f), BoxEditorMath.create(0.5f, 0.5f, 0.505f, 0.5f))
        // Dragging up-left grows the minimum box towards the drag.
        assertBox(ViewBox(0.48f, 0.48f, 0.5f, 0.5f), BoxEditorMath.create(0.5f, 0.5f, 0.499f, 0.499f))
    }

    @Test fun createMinimumSizeStaysOnPageAtTheEdge() {
        assertBox(ViewBox(0.98f, 0.98f, 1f, 1f), BoxEditorMath.create(1f, 1f, 1.2f, 1.3f))
        assertBox(ViewBox(0f, 0f, 0.02f, 0.02f), BoxEditorMath.create(0f, 0f, -0.5f, -0.5f))
    }

    @Test fun createClampsToPage() {
        assertBox(ViewBox(0f, 0.1f, 1f, 1f), BoxEditorMath.create(-0.3f, 0.1f, 1.4f, 1.2f))
    }

    @Test fun moveTranslatesAndKeepsSize() {
        assertBox(ViewBox(0.3f, 0.2f, 0.5f, 0.5f), BoxEditorMath.move(ViewBox(0.1f, 0.1f, 0.3f, 0.4f), 0.2f, 0.1f))
    }

    @Test fun moveClampsAtPageEdges() {
        assertBox(ViewBox(0.8f, 0f, 1f, 0.3f), BoxEditorMath.move(ViewBox(0.1f, 0.1f, 0.3f, 0.4f), 0.9f, -0.5f))
    }

    @Test fun resizeMovesOnlyTheDraggedCorner() {
        val box = ViewBox(0.2f, 0.2f, 0.6f, 0.6f)
        assertBox(ViewBox(0.1f, 0.15f, 0.6f, 0.6f), BoxEditorMath.resize(box, BoxHandle.TopLeft, 0.1f, 0.15f))
        assertBox(ViewBox(0.2f, 0.1f, 0.9f, 0.6f), BoxEditorMath.resize(box, BoxHandle.TopRight, 0.9f, 0.1f))
        assertBox(ViewBox(0.05f, 0.2f, 0.6f, 0.8f), BoxEditorMath.resize(box, BoxHandle.BottomLeft, 0.05f, 0.8f))
        assertBox(ViewBox(0.2f, 0.2f, 0.7f, 0.9f), BoxEditorMath.resize(box, BoxHandle.BottomRight, 0.7f, 0.9f))
    }

    @Test fun resizeKeepsMinimumSizeAndCannotFlip() {
        val box = ViewBox(0.2f, 0.2f, 0.6f, 0.6f)
        assertBox(ViewBox(0.2f, 0.2f, 0.22f, 0.22f), BoxEditorMath.resize(box, BoxHandle.BottomRight, 0.1f, 0.1f))
        assertBox(ViewBox(0.58f, 0.58f, 0.6f, 0.6f), BoxEditorMath.resize(box, BoxHandle.TopLeft, 0.9f, 0.9f))
    }

    @Test fun resizeClampsToPage() {
        val box = ViewBox(0.2f, 0.2f, 0.6f, 0.6f)
        assertBox(ViewBox(0f, 0f, 0.6f, 0.6f), BoxEditorMath.resize(box, BoxHandle.TopLeft, -1f, -1f))
        assertBox(ViewBox(0.2f, 0.2f, 1f, 1f), BoxEditorMath.resize(box, BoxHandle.BottomRight, 2f, 2f))
    }

    @Test fun hitTestFindsHandlesThenInsideThenNothing() {
        val boxes = listOf(ViewBox(0.2f, 0.2f, 0.6f, 0.6f))
        assertEquals(BoxHit.Handle(0, BoxHandle.TopLeft), BoxEditorMath.hitTest(boxes, 0, 0.21f, 0.19f, 0.03f, 0.03f))
        assertEquals(BoxHit.Handle(0, BoxHandle.BottomRight), BoxEditorMath.hitTest(boxes, 0, 0.62f, 0.61f, 0.03f, 0.03f))
        assertEquals(BoxHit.Inside(0), BoxEditorMath.hitTest(boxes, 0, 0.4f, 0.4f, 0.03f, 0.03f))
        assertNull(BoxEditorMath.hitTest(boxes, 0, 0.9f, 0.9f, 0.03f, 0.03f))
    }

    @Test fun hitTestPrefersTopmostBox() {
        val boxes = listOf(ViewBox(0.1f, 0.1f, 0.5f, 0.5f), ViewBox(0.3f, 0.3f, 0.7f, 0.7f))
        assertEquals(BoxHit.Inside(1), BoxEditorMath.hitTest(boxes, null, 0.4f, 0.4f, 0.03f, 0.03f))
        assertEquals(BoxHit.Inside(0), BoxEditorMath.hitTest(boxes, null, 0.2f, 0.2f, 0.03f, 0.03f))
    }

    @Test fun hitTestPrefersSelectedBoxHandles() {
        // Box 0's corner sits inside topmost box 1; when box 0 is selected its handle wins.
        val boxes = listOf(ViewBox(0.1f, 0.1f, 0.5f, 0.5f), ViewBox(0.3f, 0.3f, 0.7f, 0.7f))
        assertEquals(BoxHit.Handle(0, BoxHandle.BottomRight), BoxEditorMath.hitTest(boxes, 0, 0.5f, 0.5f, 0.03f, 0.03f))
    }

    @Test fun addBoxReplacesWhenAtMaxOne() {
        val old = listOf(ViewBox(0.1f, 0.1f, 0.2f, 0.2f))
        val new = ViewBox(0.5f, 0.5f, 0.9f, 0.9f)
        assertEquals(listOf(new), BoxEditorMath.addBox(old, new, maxBoxes = 1))
        assertEquals(old + new, BoxEditorMath.addBox(old, new, maxBoxes = Int.MAX_VALUE))
    }
}
