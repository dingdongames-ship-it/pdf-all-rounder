package com.pdfallrounder.app.domain.model

import android.graphics.RectF

/** Type of an interactive PDF form field. */
enum class FormFieldType {
    TEXT,      // "Tx" — text input
    BUTTON,    // "Btn" — checkbox / radio / push button
    CHOICE,    // "Ch" — dropdown / list
    UNKNOWN;   // unhandled type

    companion object {
        fun fromPdfium(typeStr: String): FormFieldType = when (typeStr) {
            "Tx" -> TEXT
            "Btn" -> BUTTON
            "Ch" -> CHOICE
            else -> UNKNOWN
        }
    }
}

/**
 * A single interactive form field (widget annotation) on a PDF page.
 *
 * The [rect] is in PDF coordinates (Y-up, origin bottom-left).
 * For conversion to Android Canvas coordinates (Y-down), the Y values
 * need to be flipped relative to the page height.
 */
data class FormField(
    val name: String,
    val type: FormFieldType,
    var value: String,
    val rect: RectF
)
