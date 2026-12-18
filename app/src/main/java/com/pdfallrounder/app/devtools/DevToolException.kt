package com.pdfallrounder.app.devtools

enum class ErrorKind {
    INVALID_JSON,
    INVALID_BASE64,
    INVALID_URL_ENCODING,
    INVALID_REGEX,
    INVALID_JWT,
    INVALID_DATE,
    TOO_LARGE,
}

/** Failure of a developer tool. [line] and [column] are 1-based when known. */
class DevToolException(
    val kind: ErrorKind,
    val line: Int? = null,
    val column: Int? = null,
    val detail: String? = null,
) : Exception(detail)
