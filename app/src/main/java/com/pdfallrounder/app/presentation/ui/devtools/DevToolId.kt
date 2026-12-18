package com.pdfallrounder.app.presentation.ui.devtools

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.pdfallrounder.app.R

enum class DevToolId(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val icon: ImageVector,
) {
    JSON(R.string.devtools_json_title, R.string.devtools_json_desc, Icons.Filled.DataObject),
    BASE64(R.string.devtools_base64_title, R.string.devtools_base64_desc, Icons.Filled.Code),
    HASH(R.string.devtools_hash_title, R.string.devtools_hash_desc, Icons.Filled.Tag),
    URL(R.string.devtools_url_title, R.string.devtools_url_desc, Icons.Filled.Link),
    UUID(R.string.devtools_uuid_title, R.string.devtools_uuid_desc, Icons.Filled.Fingerprint),
    REGEX(R.string.devtools_regex_title, R.string.devtools_regex_desc, Icons.Filled.Search),
    DIFF(R.string.devtools_diff_title, R.string.devtools_diff_desc, Icons.Filled.Compare),
    JWT(R.string.devtools_jwt_title, R.string.devtools_jwt_desc, Icons.Filled.VpnKey),
    TIMESTAMP(R.string.devtools_timestamp_title, R.string.devtools_timestamp_desc, Icons.Filled.Schedule),
    TEXT_CASE(R.string.devtools_textcase_title, R.string.devtools_textcase_desc, Icons.Filled.TextFields),
}

/** Case-insensitive match over `label(tool)`; a blank query returns everything. */
fun filterTools(all: List<DevToolId>, query: String, label: (DevToolId) -> String): List<DevToolId> {
    val q = query.trim()
    if (q.isEmpty()) return all
    return all.filter { label(it).contains(q, ignoreCase = true) }
}
