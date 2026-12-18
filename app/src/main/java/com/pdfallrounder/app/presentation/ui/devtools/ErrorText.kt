package com.pdfallrounder.app.presentation.ui.devtools

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.ErrorKind

const val MAX_TEXT_CHARS = 2_000_000

/** Longest result shown in full; Copy and Share still use the whole text. */
const val MAX_DISPLAY_CHARS = 100_000

fun checkSize(text: String) {
    if (text.length > MAX_TEXT_CHARS) throw DevToolException(ErrorKind.TOO_LARGE)
}

@StringRes
fun errorRes(kind: ErrorKind): Int = when (kind) {
    ErrorKind.INVALID_JSON -> R.string.devtools_error_json
    ErrorKind.INVALID_BASE64 -> R.string.devtools_error_base64
    ErrorKind.INVALID_URL_ENCODING -> R.string.devtools_error_url
    ErrorKind.INVALID_REGEX -> R.string.devtools_error_regex
    ErrorKind.INVALID_JWT -> R.string.devtools_error_jwt
    ErrorKind.INVALID_DATE -> R.string.devtools_error_date
    ErrorKind.TOO_LARGE -> R.string.devtools_too_large
}

/** User-visible text built only from string resources; the exception's detail is never shown. */
@Composable
fun errorMessage(e: DevToolException): String {
    val base = stringResource(errorRes(e.kind))
    val line = e.line
    val column = e.column
    return when {
        line != null && column != null -> stringResource(R.string.devtools_error_position, base, line, column)
        line != null -> stringResource(R.string.devtools_error_line, base, line)
        else -> base
    }
}
