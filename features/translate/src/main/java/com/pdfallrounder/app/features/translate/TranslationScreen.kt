package com.pdfallrounder.app.features.translate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pdfallrounder.app.features.translate.R
import com.pdfallrounder.app.data.ml.TranslateLanguages

/**
 * Translate UI state — driven by [TranslationActivity]'s ViewModel-free holder.
 */
data class TranslationUiState(
    val sourceText: String = "",
    val targetLanguage: String = TranslateLanguages.options.first().first,
    val isTranslating: Boolean = false,
    val result: String? = null,
    val error: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationScreen(
    state: TranslationUiState,
    onSourceTextChange: (String) -> Unit,
    onTargetLanguageChange: (String) -> Unit,
    onTranslate: () -> Unit,
    onBack: () -> Unit
) {
    var languageMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.translate_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.sourceText.isBlank()) {
                Text(
                    stringResource(R.string.translate_no_text),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(stringResource(R.string.translate_source_label), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = state.sourceText,
                    onValueChange = onSourceTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8
                )

                // Target language picker
                Text(stringResource(R.string.translate_target_label), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { languageMenuExpanded = true }) {
                        Text(TranslateLanguages.options.first { it.first == state.targetLanguage }.second)
                    }
                    DropdownMenu(expanded = languageMenuExpanded, onDismissRequest = { languageMenuExpanded = false }) {
                        TranslateLanguages.options.forEach { (tag, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    languageMenuExpanded = false
                                    onTargetLanguageChange(tag)
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = onTranslate,
                    enabled = !state.isTranslating,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isTranslating) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                    }
                    Text(
                        if (state.isTranslating) stringResource(R.string.translate_loading)
                        else stringResource(R.string.translate_button)
                    )
                }

                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }

                state.result?.let { result ->
                    Text(stringResource(R.string.translate_result_label), style = MaterialTheme.typography.labelLarge)
                    SelectionContainer {
                        OutlinedTextField(
                            value = result,
                            onValueChange = {},
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 4,
                            maxLines = 12,
                            readOnly = true
                        )
                    }
                }
            }
        }
    }
}
