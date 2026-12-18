package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.BuildConfig
import com.pdfallrounder.app.data.local.preferences.ReaderBackground
import com.pdfallrounder.app.data.local.preferences.ThemeMode
import com.pdfallrounder.app.data.local.preferences.ThemePreferences
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SettingsUiState(
    val storagePermissionGranted: Boolean = false,
    val appVersion: String = "1.0.0",
    val pdfiumVersion: String = "",
    val cacheSizeBytes: Long = 0L,
    val isClearingCache: Boolean = false,
    val totalStorageFreeBytes: Long = 0L,
    val readerBrightness: Float = 1.0f
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val themePreferences = ThemePreferences(getApplication())

    /** Current theme mode — shared with MainActivity via DataStore. */
    val themeMode: StateFlow<ThemeMode> = themePreferences.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val readerBackground: StateFlow<ReaderBackground> = themePreferences.readerBackgroundFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReaderBackground.WHITE)

    val keepScreenOn: StateFlow<Boolean> = themePreferences.keepScreenOnFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val notificationsEnabled: StateFlow<Boolean> = themePreferences.notificationsEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val securityQuestionEnabled: StateFlow<Boolean> = themePreferences.securityQuestionEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val biometricLockEnabled: StateFlow<Boolean> = themePreferences.biometricLockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val appLockEnabled: StateFlow<Boolean> = themePreferences.appLockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val lockTimeout: StateFlow<Long> = themePreferences.lockTimeoutFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                storagePermissionGranted = isStoragePermissionGranted(),
                appVersion = BuildConfig.VERSION_NAME,
                pdfiumVersion = withContext(Dispatchers.IO) { NativePdfBridge.nativeGetVersion() },
                cacheSizeBytes = computeCacheSize(),
                totalStorageFreeBytes = getFreeStorageBytes()
            )
            // Observe brightness changes
            themePreferences.readerBrightnessFlow.collect { brightness ->
                _uiState.value = _uiState.value.copy(readerBrightness = brightness)
            }
        }
    }

    /** Update the theme mode (persisted via DataStore). */
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun refreshPermissionStatus() {
        _uiState.value = _uiState.value.copy(
            storagePermissionGranted = isStoragePermissionGranted()
        )
    }

    fun setReaderBrightness(brightness: Float) {
        viewModelScope.launch {
            themePreferences.setReaderBrightness(brightness)
        }
    }

    fun setReaderBackground(background: ReaderBackground) {
        viewModelScope.launch {
            themePreferences.setReaderBackground(background)
        }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setKeepScreenOn(enabled) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setNotificationsEnabled(enabled) }
    }

    fun setSecurityQuestionEnabled(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setSecurityQuestionEnabled(enabled) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch { themePreferences.setBiometricLockEnabled(enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setAppLockEnabled(enabled)
            com.pdfallrounder.app.presentation.security.AuthManager.appLockEnabled = enabled
            if (enabled) {
                com.pdfallrounder.app.presentation.security.AuthManager.lock()
            } else {
                com.pdfallrounder.app.presentation.security.AuthManager.unlock()
            }
        }
    }

    fun setLockTimeout(timeoutMs: Long) {
        viewModelScope.launch {
            themePreferences.setLockTimeout(timeoutMs)
            com.pdfallrounder.app.presentation.security.AuthManager.timeoutDuration = timeoutMs
        }
    }

    fun isPinSet(): Boolean =
        com.pdfallrounder.app.presentation.security.EncryptedPinManager.isPinSet(
            getApplication()
        )

    fun clearCache() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isClearingCache = true)
            withContext(Dispatchers.IO) {
                val cacheDir = getApplication<Application>().cacheDir
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isDirectory) file.deleteRecursively() else file.delete()
                }
                // Also clear any temp render caches
                val tempDir = getApplication<Application>().externalCacheDir
                tempDir?.listFiles()?.forEach { file ->
                    if (file.isDirectory) file.deleteRecursively() else file.delete()
                }
            }
            _uiState.value = _uiState.value.copy(
                isClearingCache = false,
                cacheSizeBytes = computeCacheSize()
            )
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            else -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatFreeSpace(bytes: Long): String = formatBytes(bytes)

    // ── Private ──

    private fun isStoragePermissionGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true  // < Android 11 — already granted at install time
        }
    }

    private fun computeCacheSize(): Long {
        val app = getApplication<Application>()
        var total = 0L
        app.cacheDir.walkTopDown().forEach { total += it.length() }
        app.externalCacheDir?.walkTopDown()?.forEach { total += it.length() }
        return total
    }

    private fun getFreeStorageBytes(): Long {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
            stat.availableBytes
        } catch (e: Exception) {
            -1L
        }
    }
}
