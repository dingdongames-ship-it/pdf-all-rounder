package com.pdfallrounder.app.presentation.security

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Central authentication manager that tracks the app's lock state.
 *
 * Lifecycle:
 *  1. App starts → if app-lock is enabled, [isLocked] = true
 *  2. User authenticates (biometric or PIN) → [isLocked] = false, timestamp recorded
 *  3. App goes to background → after a configurable timeout, [isLocked] = true again
 *  4. On app resume, if background time exceeded timeout → [isLocked] = true
 *
 * Session timeout is evaluated lazily on every [checkSession] call, not via a timer,
 * to avoid unnecessary wake-locks.
 */
object AuthManager {

    /** How long (in ms) the app can stay in the background before re-locking. */
    const val TIMEOUT_IMMEDIATE = 0L        // Lock as soon as it leaves foreground
    const val TIMEOUT_1_MINUTE = 60_000L
    const val TIMEOUT_5_MINUTES = 300_000L
    const val TIMEOUT_15_MINUTES = 900_000L
    const val TIMEOUT_NEVER = Long.MAX_VALUE // Never auto-lock (manual lock only)

    private val _isLocked = MutableStateFlow(true)
    /** Whether the app is currently locked. Observers should gate UI on this. */
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    /** Timestamp of last successful authentication (SystemClock.elapsedRealtime). */
    @Volatile
    private var lastAuthTime: Long = 0L

    /** Timestamp when the app last went to background (onStop). */
    @Volatile
    private var backgroundEnterTime: Long = 0L

    /** Whether the app is currently in the foreground. */
    @Volatile
    private var isInForeground: Boolean = true

    /** The configured timeout duration (in ms). Set from preferences. */
    @Volatile
    var timeoutDuration: Long = TIMEOUT_IMMEDIATE
        set(value) {
            field = value.coerceIn(TIMEOUT_IMMEDIATE, TIMEOUT_NEVER)
        }

    /** Whether app-lock is enabled at all. If false, [isLocked] never becomes true. */
    @Volatile
    var appLockEnabled: Boolean = false

    /**
     * Mark the user as authenticated. Unlocks the app and records the auth timestamp.
     */
    fun unlock() {
        lastAuthTime = SystemClock.elapsedRealtime()
        _isLocked.value = false
    }

    /**
     * Lock the app immediately. Called on demand (manual lock) or when
     * the session timeout expires.
     */
    fun lock() {
        _isLocked.value = true
    }

    /**
     * Called when the app transitions to the background (Activity.onPause / onStop).
     * Records the time so [checkSession] can evaluate the timeout.
     */
    fun onAppBackgrounded() {
        backgroundEnterTime = SystemClock.elapsedRealtime()
        isInForeground = false
    }

    /**
     * Called when the app returns to the foreground (Activity.onResume).
     * Checks whether the session has expired and re-locks if so.
     */
    fun onAppForegrounded() {
        isInForeground = true
        if (!appLockEnabled) return
        checkSession()
    }

    /**
     * Check whether the session has expired based on the timeout.
     * Called on foreground resume and before sensitive navigation.
     */
    fun checkSession() {
        if (!appLockEnabled) {
            _isLocked.value = false
            return
        }
        if (timeoutDuration == TIMEOUT_NEVER) return // Never auto-lock

        val elapsed = SystemClock.elapsedRealtime() - backgroundEnterTime
        if (elapsed > timeoutDuration) {
            _isLocked.value = true
        }
    }

    /**
     * Whether the app should show the lock screen on startup.
     * True if app-lock is enabled — always start locked.
     */
    fun shouldStartLocked(): Boolean = appLockEnabled
}
