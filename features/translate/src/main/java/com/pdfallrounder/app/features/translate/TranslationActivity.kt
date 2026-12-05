package com.pdfallrounder.app.features.translate

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.pdfallrounder.app.data.ml.TranslationManager
import kotlinx.coroutines.launch

/**
 * Host activity for the on-demand translation feature.
 *
 * Launched from the base app by class name (see
 * `TranslationFeatureLauncher` in :app) once the "translate" module is
 * installed. The document/page text arrives via [EXTRA_TEXT].
 */
class TranslationActivity : ComponentActivity() {

    companion object {
        /** Intent extra holding the text to translate (plain string). */
        const val EXTRA_TEXT = "translate_text"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialText = intent?.getStringExtra(EXTRA_TEXT).orEmpty()

        setContent {
            val context = LocalContext.current
            val manager = remember { TranslationManager(context) }
            var state by remember {
                mutableStateOf(TranslationUiState(sourceText = initialText))
            }

            TranslationScreen(
                state = state,
                onSourceTextChange = { state = state.copy(sourceText = it) },
                onTargetLanguageChange = { state = state.copy(targetLanguage = it) },
                onTranslate = {
                    if (state.isTranslating || state.sourceText.isBlank()) return@TranslationScreen
                    state = state.copy(isTranslating = true, error = null)
                    lifecycleScope.launch {
                        try {
                            val result = manager.translate(state.sourceText, state.targetLanguage)
                            state = state.copy(isTranslating = false, result = result)
                        } catch (e: Exception) {
                            android.util.Log.e("TranslateFeature", "translate() failed", e)
                            state = state.copy(
                                isTranslating = false,
                                error = getString(R.string.translate_error)
                            )
                        }
                    }
                },
                onBack = { finish() }
            )
        }
    }
}
