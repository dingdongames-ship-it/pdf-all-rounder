package com.pdfallrounder.app.data.local.preferences

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * In-memory snapshot of the in-app review gate state.
 *
 * Mirrors `specs/001-in-app-review/data-model.md`.
 */
data class ReviewGateState(
    val lastPromptAtEpochMs: Long = 0L,
    val lastSessionPromptAtEpochMs: Long = 0L,
    val promptCount: Int = 0,
    val lastEngagedAtEpochMs: Long = 0L,
    val suppressForever: Boolean = false,
    val launchCount: Int = 0,
)

/** Why a review prompt was not shown (recorded under FR-008). */
enum class SkipReason {
    SuppressedAd,
    QuotaLifetime,
    Interval,
    Session,
    Engaged,
    FirstRun,
    ApiUnavailable,
    NoActivity,
}

enum class GateEventType { Shown, Engaged, Skipped }

/** Append-only record of a gate decision (FR-008 outcome recording). */
data class ReviewGateEvent(
    val type: GateEventType,
    val reason: SkipReason?,
    val epochMs: Long,
) {
    fun encode(): String = "${type.name}|${reason?.name ?: ""}|$epochMs"

    companion object {
        fun decode(raw: String): ReviewGateEvent? {
            val parts = raw.split('|')
            if (parts.size != 3) return null
            val type = runCatching { GateEventType.valueOf(parts[0]) }.getOrNull() ?: return null
            val reason =
                if (parts[1].isEmpty()) null
                else runCatching { SkipReason.valueOf(parts[1]) }.getOrNull()
            val epoch = parts[2].toLongOrNull() ?: return null
            return ReviewGateEvent(type, reason, epoch)
        }
    }
}

/**
 * Persistence contract for the review gate. The DataStore-backed implementation
 * stores per-install state; an in-memory fake is used in unit tests.
 */
interface ReviewGateStore {
    suspend fun state(): ReviewGateState
    suspend fun events(): List<ReviewGateEvent>
    suspend fun recordLaunch()
    suspend fun recordShown(atEpochMs: Long)
    suspend fun recordEngaged(atEpochMs: Long)
    suspend fun recordSkipped(reason: SkipReason, atEpochMs: Long)
    suspend fun setSuppressForever(atEpochMs: Long)
}

private val Context.reviewGateDataStore by preferencesDataStore(name = "review_gate")

/** DataStore-backed [ReviewGateStore], following the `ThemePreferences` convention. */
class DataStoreReviewGateStore(private val context: Context) : ReviewGateStore {

    override suspend fun state(): ReviewGateState =
        context.reviewGateDataStore.data.map { prefs ->
            ReviewGateState(
                lastPromptAtEpochMs = prefs[KEY_LAST_PROMPT_AT] ?: 0L,
                lastSessionPromptAtEpochMs = prefs[KEY_LAST_SESSION_PROMPT_AT] ?: 0L,
                promptCount = prefs[KEY_PROMPT_COUNT] ?: 0,
                lastEngagedAtEpochMs = prefs[KEY_LAST_ENGAGED_AT] ?: 0L,
                suppressForever = prefs[KEY_SUPPRESS_FOREVER] ?: false,
                launchCount = prefs[KEY_LAUNCH_COUNT] ?: 0,
            )
        }.first()

    override suspend fun events(): List<ReviewGateEvent> =
        context.reviewGateDataStore.data.map { prefs ->
            (prefs[KEY_EVENTS] ?: emptySet()).mapNotNull { ReviewGateEvent.decode(it) }.sortedBy { it.epochMs }
        }.first()

    override suspend fun recordLaunch() {
        context.reviewGateDataStore.edit { prefs ->
            prefs[KEY_LAUNCH_COUNT] = (prefs[KEY_LAUNCH_COUNT] ?: 0) + 1
        }
    }

    override suspend fun recordShown(atEpochMs: Long) {
        context.reviewGateDataStore.edit { prefs ->
            prefs[KEY_LAST_PROMPT_AT] = atEpochMs
            prefs[KEY_LAST_SESSION_PROMPT_AT] = atEpochMs
            prefs[KEY_PROMPT_COUNT] = (prefs[KEY_PROMPT_COUNT] ?: 0) + 1
            appendEvent(prefs, ReviewGateEvent(GateEventType.Shown, null, atEpochMs))
        }
    }

    override suspend fun recordEngaged(atEpochMs: Long) {
        context.reviewGateDataStore.edit { prefs ->
            prefs[KEY_LAST_ENGAGED_AT] = atEpochMs
            appendEvent(prefs, ReviewGateEvent(GateEventType.Engaged, null, atEpochMs))
        }
    }

    override suspend fun recordSkipped(reason: SkipReason, atEpochMs: Long) {
        context.reviewGateDataStore.edit { prefs ->
            appendEvent(prefs, ReviewGateEvent(GateEventType.Skipped, reason, atEpochMs))
        }
    }

    override suspend fun setSuppressForever(atEpochMs: Long) {
        context.reviewGateDataStore.edit { prefs ->
            prefs[KEY_SUPPRESS_FOREVER] = true
            appendEvent(prefs, ReviewGateEvent(GateEventType.Skipped, SkipReason.SuppressedAd, atEpochMs))
        }
    }

    private fun appendEvent(prefs: MutablePreferences, event: ReviewGateEvent) {
        prefs[KEY_EVENTS] = (prefs[KEY_EVENTS] ?: emptySet()) + event.encode()
    }

    private companion object {
        val KEY_LAST_PROMPT_AT = longPreferencesKey("last_prompt_at_ms")
        val KEY_LAST_SESSION_PROMPT_AT = longPreferencesKey("last_session_prompt_at_ms")
        val KEY_PROMPT_COUNT = intPreferencesKey("prompt_count")
        val KEY_LAST_ENGAGED_AT = longPreferencesKey("last_engaged_at_ms")
        val KEY_SUPPRESS_FOREVER = booleanPreferencesKey("suppress_forever")
        val KEY_LAUNCH_COUNT = intPreferencesKey("launch_count")
        val KEY_EVENTS = stringSetPreferencesKey("events")
    }
}
