package com.pdfallrounder.app.data.local.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeStore by preferencesDataStore(name = "theme_settings")

/** Theme mode options. */
enum class ThemeMode(val value: Int) {
    SYSTEM(0),   // Follow system setting (default)
    LIGHT(1),    // Always light
    DARK(2),     // Always dark
    AMOLED(3);   // Pure black — saves battery on OLED screens

    companion object {
        fun fromValue(value: Int): ThemeMode =
            entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

/** Background style for the PDF reader viewport. */
enum class ReaderBackground(val value: Int) {
    WHITE(0),    // Pure white background
    SEPIA(1),    // Warm paper tone (#F5E6CA)
    DARK(2),     // Dark gray (#1E1E1E)
    AMOLED(3);   // Pure black for OLED screens (#000000)

    val displayName: String get() = when (this) {
        WHITE -> "White"
        SEPIA -> "Sepia"
        DARK -> "Dark"
        AMOLED -> "AMOLED Black"
    }

    companion object {
        fun fromValue(value: Int): ReaderBackground =
            entries.firstOrNull { it.value == value } ?: WHITE
    }
}

class ThemePreferences(private val context: Context) {

    private val themeModeKey = intPreferencesKey("theme_mode")
    private val readerBrightnessKey = floatPreferencesKey("reader_brightness")
    private val readerBackgroundKey = intPreferencesKey("reader_background")

    /** Observe the current theme mode as a reactive Flow. */
    val themeModeFlow: Flow<ThemeMode> = context.themeStore.data.map { prefs ->
        ThemeMode.fromValue(prefs[themeModeKey] ?: ThemeMode.SYSTEM.value)
    }

    /** Observe the reader brightness level (0.0 = dimmest, 1.0 = brightest). */
    val readerBrightnessFlow: Flow<Float> = context.themeStore.data.map { prefs ->
        prefs[readerBrightnessKey] ?: 1.0f
    }

    /** Observe the reader background style. */
    val readerBackgroundFlow: Flow<ReaderBackground> = context.themeStore.data.map { prefs ->
        ReaderBackground.fromValue(prefs[readerBackgroundKey] ?: ReaderBackground.WHITE.value)
    }

    /** Persist a new theme mode. */
    suspend fun setThemeMode(mode: ThemeMode) {
        context.themeStore.edit { prefs ->
            prefs[themeModeKey] = mode.value
        }
    }

    /** Persist the reader brightness level. */
    suspend fun setReaderBrightness(brightness: Float) {
        context.themeStore.edit { prefs ->
            prefs[readerBrightnessKey] = brightness.coerceIn(0.1f, 1.0f)
        }
    }

    /** Persist the reader background style. */
    suspend fun setReaderBackground(background: ReaderBackground) {
        context.themeStore.edit { prefs ->
            prefs[readerBackgroundKey] = background.value
        }
    }
}
