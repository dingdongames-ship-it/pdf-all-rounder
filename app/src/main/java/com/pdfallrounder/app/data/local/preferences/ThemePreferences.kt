package com.pdfallrounder.app.data.local.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    private val firstRunKey = booleanPreferencesKey("first_run")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")
    private val notificationsEnabledKey = booleanPreferencesKey("notifications_enabled")
    private val securityQuestionEnabledKey = booleanPreferencesKey("security_question_enabled")
    private val biometricLockEnabledKey = booleanPreferencesKey("biometric_lock_enabled")
    private val aiDisclosureAcknowledgedKey = booleanPreferencesKey("ai_disclosure_acknowledged")
    private val appLockEnabledKey = booleanPreferencesKey("app_lock_enabled")
    private val lockTimeoutKey = longPreferencesKey("lock_timeout")

    /** Whether this is the first time the app is being launched. */
    val isFirstRunFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[firstRunKey] ?: true
    }

    /** Whether to keep the device screen on during PDF reading. */
    val keepScreenOnFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[keepScreenOnKey] ?: false
    }

    /** Whether push notifications are enabled. */
    val notificationsEnabledFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[notificationsEnabledKey] ?: true
    }

    /** Whether the security question is enabled for password recovery. */
    val securityQuestionEnabledFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[securityQuestionEnabledKey] ?: false
    }

    /** Whether biometric authentication is required for sensitive actions. */
    val biometricLockEnabledFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[biometricLockEnabledKey] ?: false
    }

    /** Whether the user has acknowledged the AI-generated content disclosure (2026 policy). */
    val aiDisclosureAcknowledgedFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[aiDisclosureAcknowledgedKey] ?: false
    }

    /** Whether app-level biometric/PIN lock is enabled. */
    val appLockEnabledFlow: Flow<Boolean> = context.themeStore.data.map { prefs ->
        prefs[appLockEnabledKey] ?: false
    }

    /** Lock timeout duration in milliseconds (0 = immediate, Long.MAX = never). */
    val lockTimeoutFlow: Flow<Long> = context.themeStore.data.map { prefs ->
        prefs[lockTimeoutKey] ?: 0L
    }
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

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.themeStore.edit { it[keepScreenOnKey] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.themeStore.edit { it[notificationsEnabledKey] = enabled }
    }

    suspend fun setSecurityQuestionEnabled(enabled: Boolean) {
        context.themeStore.edit { it[securityQuestionEnabledKey] = enabled }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.themeStore.edit { it[biometricLockEnabledKey] = enabled }
    }

    /** Mark that the app has been launched at least once. */
    suspend fun setFirstRunCompleted() {
        context.themeStore.edit { prefs ->
            prefs[firstRunKey] = false
        }
    }

    /** Mark that the user has acknowledged the AI-generated content disclosure. */
    suspend fun setAiDisclosureAcknowledged() {
        context.themeStore.edit { prefs ->
            prefs[aiDisclosureAcknowledgedKey] = true
        }
    }

    /** Enable or disable app-level lock. */
    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.themeStore.edit { it[appLockEnabledKey] = enabled }
    }

    /** Set the lock timeout duration (in milliseconds). */
    suspend fun setLockTimeout(timeoutMs: Long) {
        context.themeStore.edit { it[lockTimeoutKey] = timeoutMs }
    }
}
