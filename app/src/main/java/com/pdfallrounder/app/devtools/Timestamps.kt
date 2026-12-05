package com.pdfallrounder.app.devtools

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class EpochUnit { SECONDS, MILLIS }

object Timestamps {
    private const val MILLIS_THRESHOLD = 100_000_000_000L

    fun detectUnit(value: Long): EpochUnit =
        if (value == Long.MIN_VALUE || abs(value) >= MILLIS_THRESHOLD) EpochUnit.MILLIS else EpochUnit.SECONDS

    fun format(epochMillis: Long, tz: TimeZone): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss zzz", Locale.US).apply { timeZone = tz }
            .format(java.util.Date(epochMillis))

    fun parse(text: String, tz: TimeZone): Long {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = tz
            isLenient = false
        }
        val trimmed = text.trim()
        val pos = ParsePosition(0)
        val date = fmt.parse(trimmed, pos)
        if (date == null || pos.index != trimmed.length) {
            throw DevToolException(ErrorKind.INVALID_DATE, detail = "Expected yyyy-MM-dd HH:mm:ss")
        }
        return date.time
    }
}
