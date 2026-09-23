package com.pdfallrounder.app.presentation.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.R

/**
 * In-app AI-generated content disclosure dialog.
 *
 * Required by 2026 Google Play Developer Policy § AI-Generated Content:
 * "Apps that use generative AI must clearly disclose to users that they are
 * interacting with AI-generated content, and must not misrepresent such content
 * as human-created."
 *
 * Show this dialog the FIRST time a user accesses any AI-powered feature
 * (Gemini chat, AI summarization, AI auto-fill). Store the acknowledged
 * state in DataStore preferences so it only appears once.
 */
@Composable
fun AiDisclosureDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.ai_disclosure_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.ai_disclosure_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.ai_disclosure_data_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ai_disclosure_acknowledge))
            }
        },
        modifier = modifier
    )
}
