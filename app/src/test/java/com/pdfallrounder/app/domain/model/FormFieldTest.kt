package com.pdfallrounder.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class FormFieldTest {

    @Test
    fun `fromPdfium maps Tx to TEXT`() {
        assertEquals(FormFieldType.TEXT, FormFieldType.fromPdfium("Tx"))
    }

    @Test
    fun `fromPdfium maps Btn to BUTTON`() {
        assertEquals(FormFieldType.BUTTON, FormFieldType.fromPdfium("Btn"))
    }

    @Test
    fun `fromPdfium maps Ch to CHOICE`() {
        assertEquals(FormFieldType.CHOICE, FormFieldType.fromPdfium("Ch"))
    }

    @Test
    fun `fromPdfium maps unknown to UNKNOWN`() {
        assertEquals(FormFieldType.UNKNOWN, FormFieldType.fromPdfium("Sig"))
        assertEquals(FormFieldType.UNKNOWN, FormFieldType.fromPdfium(""))
    }

    @Test
    fun `FormField stores name type value and rect`() {
        val field = FormField(
            name = "firstName",
            type = FormFieldType.TEXT,
            value = "John",
            rect = android.graphics.RectF(10f, 20f, 100f, 50f)
        )
        assertEquals("firstName", field.name)
        assertEquals(FormFieldType.TEXT, field.type)
        assertEquals("John", field.value)
        assertEquals(10f, field.rect.left)
        assertEquals(20f, field.rect.top)
    }

    @Test
    fun `FormField value is mutable`() {
        val field = FormField("f", FormFieldType.TEXT, "", android.graphics.RectF())
        field.value = "updated"
        assertEquals("updated", field.value)
    }
}
