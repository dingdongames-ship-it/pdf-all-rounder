package com.pdfallrounder.app.presentation

import android.app.Activity
import android.content.Context
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewManager
import com.google.android.play.core.review.ReviewManagerFactory
import com.pdfallrounder.app.data.local.preferences.DataStoreReviewGateStore
import com.pdfallrounder.app.data.local.preferences.ReviewGateState
import com.pdfallrounder.app.data.local.preferences.ReviewGateStore
import com.pdfallrounder.app.data.local.preferences.SkipReason
import com.pdfallrounder.app.data.local.referrer.InstallReferrerAdSourceDetector
import java.lang.ref.WeakReference
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

/**
 * Rate-limits and launches the Google Play in-app review flow.
 *
 * The system dialog only appears when the user is eligible and the Play Store
 * is available; the flow may silently no-op — that is expected. The gate
 * enforces (see `specs/001-in-app-review/plan.md`):
 *  - at most one prompt per app session (FR-003)
 *  - at most [lifetimeCap] prompts per install, at least [minIntervalMs] apart (FR-005)
 *  - never again once a flow has completed (FR-004 — the Play API does not
 *    expose whether a rating was actually submitted, so "engaged" is terminal)
 *  - no prompts before the first [firstRunLaunches] launches (FR-006)
 *  - every decision is recorded as a [ReviewGateEvent] for FR-008 analytics
 *
 * Call [maybeLaunchReview] after high-satisfaction actions (successful
 * conversions, merges, exports). [currentActivity] is maintained by
 * MainActivity's lifecycle callbacks. Call [recordLaunch] once per cold start.
 */
object InAppReviewManager {

    internal const val DEFAULT_LIFETIME_CAP = 3
    internal const val DEFAULT_MIN_INTERVAL_MS = 90L * 24 * 60 * 60 * 1000
    internal const val DEFAULT_FIRST_RUN_LAUNCHES = 5

    /** Persisted session-cooldown window (research Decision 1, FR-003). */
    internal const val DEFAULT_SESSION_COOLDOWN_MS = 30L * 60 * 1000

    /** Upper bound on how long we wait on a Play task before giving up. */
    internal const val REVIEW_TASK_TIMEOUT_MS = 30_000L

    /** Max review prompts per install lifetime (FR-005). */
    internal var lifetimeCap: Int = DEFAULT_LIFETIME_CAP

    /** Minimum time between prompts (FR-005). */
    internal var minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS

    /** Suppress prompts until this many launches (FR-006 first-run window). */
    internal var firstRunLaunches: Int = DEFAULT_FIRST_RUN_LAUNCHES

    /** Injectable session-cooldown window for deterministic tests. */
    internal var sessionCooldownMs: Long = DEFAULT_SESSION_COOLDOWN_MS

    /** Injectable clock for deterministic tests. */
    internal var nowMs: () -> Long = System::currentTimeMillis

    /** Injectable gate-store factory (DataStore-backed in production). */
    internal var gateStoreFactory: (Context) -> ReviewGateStore = { DataStoreReviewGateStore(it) }

    /** Injectable Play review-flow factory. */
    internal var reviewManagerFactory: (Activity) -> ReviewManager = { ReviewManagerFactory.create(it) }

    @Volatile
    private var activityRef: WeakReference<Activity>? = null

    @Volatile
    private var sessionPrompted = false

    @Volatile
    private var store: ReviewGateStore? = null

    // Dispatches via Main.immediate, which resolves the current main dispatcher
    // at dispatch time — this keeps the gate on the main thread (as required by
    // the Play API) while remaining deterministic under Dispatchers.setMain in tests.
    // The scope lives for the process lifetime; task waits are bounded by
    // [REVIEW_TASK_TIMEOUT_MS] so no coroutine can stay suspended indefinitely.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * The currently resumed activity, maintained by MainActivity. Held via a
     * [WeakReference] so the singleton never keeps an Activity (and its whole
     * view hierarchy) alive.
     */
    var currentActivity: Activity?
        get() = activityRef?.get()
        set(value) {
            activityRef = if (value != null) WeakReference(value) else null
        }

    /** Test hook: whether the session cap is currently engaged. */
    internal val promptedThisSession: Boolean
        get() = sessionPrompted

    /** Call once per cold app start (MainActivity.onCreate) — drives the first-run window. */
    fun recordLaunch(context: Context) {
        scope.launch { storeFor(context).recordLaunch() }
    }


    /**
     * FR-009: check the Play install referrer once (first-launch window) and,
     * if the install came from an ad/campaign click, permanently suppress
     * review prompts (Play policy). Best-effort — any failure silently no-ops.
     */
    fun checkAdClickSource(context: Context) {
        scope.launch(Dispatchers.IO) {
            val gateStore = storeFor(context)
            val state = gateStore.state()
            // <= 1 tolerates the launch-count write racing this read on the
            // very first launch; the referrer API only yields data on a fresh
            // Play install anyway, so a skipped early check is harmless.
            if (state.launchCount <= 1) {
                InstallReferrerAdSourceDetector(context.applicationContext, gateStore, nowMs)
                    .checkAndSuppressIfAdSourced()
            }
        }
    }

    /** Attempt to show the review dialog; safe to call from any thread, never throws. */
    fun maybeLaunchReview() {
        scope.launch {
            val activity = currentActivity
            if (activity == null) {
                store?.recordSkipped(SkipReason.NoActivity, nowMs())
            } else {
                maybeLaunchReviewInternal(activity, nowMs())
            }
        }
    }

    /**
     * Gate evaluation + launch, suspend so it is fully deterministic in tests.
     * Internal — production callers use [maybeLaunchReview].
     */
    internal suspend fun maybeLaunchReviewInternal(activity: Activity, now: Long) {
        val gateStore = storeFor(activity)
        val state = gateStore.state()
        when (val decision = evaluateGate(state, now, sessionPrompted)) {
            is GateDecision.Show -> launchFlow(activity, gateStore, now)
            is GateDecision.Skip -> gateStore.recordSkipped(decision.reason, now)
        }
    }

    /** Pure gate logic — unit-testable without Android. */
    internal fun evaluateGate(
        state: ReviewGateState,
        now: Long,
        sessionPrompted: Boolean,
    ): GateDecision {
        if (state.suppressForever) return GateDecision.Skip(SkipReason.SuppressedAd)
        if (state.lastEngagedAtEpochMs > 0L) return GateDecision.Skip(SkipReason.Engaged)
        if (state.promptCount >= lifetimeCap) return GateDecision.Skip(SkipReason.QuotaLifetime)
        val lastPromptAt = state.lastPromptAtEpochMs
        if (lastPromptAt > 0L && now - lastPromptAt < minIntervalMs) return GateDecision.Skip(SkipReason.Interval)
        if (sessionPrompted) return GateDecision.Skip(SkipReason.Session)
        // Persisted session cooldown: a process restart within [sessionCooldownMs]
        // of a prompt must not reset the session cap (research Decision 1).
        if (state.lastSessionPromptAtEpochMs > 0L &&
            now - state.lastSessionPromptAtEpochMs < sessionCooldownMs
        ) return GateDecision.Skip(SkipReason.Session)
        if (state.launchCount < firstRunLaunches) return GateDecision.Skip(SkipReason.FirstRun)
        return GateDecision.Show
    }

    private suspend fun launchFlow(activity: Activity, gateStore: ReviewGateStore, now: Long) {
        val manager = reviewManagerFactory(activity)
        val requestTask = awaitWithTimeout(manager.requestReviewFlow())
        if (requestTask != null && requestTask.isSuccessful && currentActivity === activity && !activity.isFinishing) {
            // Record "shown" the moment we invoke the flow: Play's own frequency
            // throttling can make launchReviewFlow fail even when the request
            // succeeded, and the 90-day interval must start regardless — otherwise
            // every qualifying operation would retry and burn the user's quota.
            gateStore.recordShown(now)
            sessionPrompted = true
            val flowTask = awaitWithTimeout(manager.launchReviewFlow(activity, requestTask.result))
            if (flowTask != null && flowTask.isSuccessful) {
                gateStore.recordEngaged(now)
            }
        } else if (requestTask != null && !requestTask.isSuccessful) {
            gateStore.recordSkipped(SkipReason.ApiUnavailable, now)
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): Task<T> =
        suspendCancellableCoroutine { cont ->
            task.addOnCompleteListener(OnCompleteListener<T> { completed ->
                if (cont.isActive) cont.resume(completed)
            })
        }

    /**
     * Await a Play task but give up after [REVIEW_TASK_TIMEOUT_MS] so a hung
     * task can never keep a coroutine suspended (and pin an Activity) forever.
     */
    private suspend fun <T> awaitWithTimeout(task: Task<T>): Task<T>? =
        try {
            withTimeout(REVIEW_TASK_TIMEOUT_MS) { awaitTask(task) }
        } catch (e: TimeoutCancellationException) {
            null
        }

    private fun storeFor(context: Context): ReviewGateStore {
        val existing = store
        if (existing != null) return existing
        return gateStoreFactory(context.applicationContext).also { store = it }
    }

    /** Test hook — resets all mutable state so tests are isolated. */
    internal fun resetForTests() {
        activityRef = null
        sessionPrompted = false
        store = null
        lifetimeCap = DEFAULT_LIFETIME_CAP
        minIntervalMs = DEFAULT_MIN_INTERVAL_MS
        firstRunLaunches = DEFAULT_FIRST_RUN_LAUNCHES
        sessionCooldownMs = DEFAULT_SESSION_COOLDOWN_MS
        nowMs = System::currentTimeMillis
        gateStoreFactory = { DataStoreReviewGateStore(it) }
        reviewManagerFactory = { ReviewManagerFactory.create(it) }
    }

    internal sealed interface GateDecision {
        object Show : GateDecision
        data class Skip(val reason: SkipReason) : GateDecision
    }
}
