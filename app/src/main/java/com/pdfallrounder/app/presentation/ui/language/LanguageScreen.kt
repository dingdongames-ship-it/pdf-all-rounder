package com.pdfallrounder.app.presentation.ui.language

import com.pdfallrounder.app.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Language(val name: String, val code: String)

@Composable
fun languages(): List<Language> = listOf(
    Language(stringResource(R.string.language_system_default), "default"),
    Language("English", "en"),
    Language("Português (Brasil)", "pt"),
    Language("Español", "es"),
    Language("Deutsch", "de"),
    Language("Français", "fr"),
    Language("Indonesia", "in"),
    Language("العربية", "ar"),
    Language("Italiano", "it"),
    Language("Türkçe", "tr"),
    Language("Українська", "uk"),
    Language("Nederlands", "nl"),
    Language("Русский", "ru"),
    Language("日本語", "ja")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageScreen(onFinished: () -> Unit) {
    val languagesList = languages()
    var selectedLanguage by remember { mutableStateOf(languagesList[0]) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.language_options), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onFinished) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.confirm))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(languagesList) { lang ->
                LanguageItem(
                    language = lang,
                    isSelected = selectedLanguage == lang,
                    onClick = { selectedLanguage = lang }
                )
            }
        }
    }
}

@Composable
fun LanguageItem(
    language: Language,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface,
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = language.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
            RadioButton(
                selected = isSelected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
            )
        }
    }
}
