package com.pdfallrounder.app.presentation.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormFieldScanTest {
    @Test
    fun fieldsOnlyOnLaterPageAreFound() {
        assertTrue(anyPageHasItems(5) { if (it == 3) 2 else 0 })
    }

    @Test
    fun noFieldsAnywhereIsFalse() {
        assertFalse(anyPageHasItems(4) { 0 })
    }

    @Test
    fun emptyDocumentIsFalse() {
        assertFalse(anyPageHasItems(0) { 1 })
    }

    @Test
    fun stopsAtFirstPageWithFields() {
        val visited = mutableListOf<Int>()
        assertTrue(anyPageHasItems(10) { visited += it; if (it == 1) 1 else 0 })
        assertEquals(listOf(0, 1), visited)
    }
}
