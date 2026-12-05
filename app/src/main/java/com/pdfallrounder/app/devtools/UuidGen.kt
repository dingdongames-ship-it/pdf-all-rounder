package com.pdfallrounder.app.devtools

import java.util.UUID

object UuidGen {
    fun generate(count: Int, uppercase: Boolean): List<String> =
        List(count.coerceIn(1, 100)) {
            val id = UUID.randomUUID().toString()
            if (uppercase) id.uppercase() else id
        }
}
