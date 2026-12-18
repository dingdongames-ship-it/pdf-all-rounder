package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UuidGenTest {
    private val v4 = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    @Test
    fun threeDistinctV4() {
        val ids = UuidGen.generate(3, false)
        assertEquals(3, ids.toSet().size)
        ids.forEach { assertTrue(it, v4.matches(it)) }
    }

    @Test
    fun countIsCoerced() {
        assertEquals(1, UuidGen.generate(0, false).size)
        assertEquals(100, UuidGen.generate(500, false).size)
    }

    @Test
    fun uppercase() {
        val id = UuidGen.generate(1, true).single()
        assertEquals(id.uppercase(), id)
    }
}
