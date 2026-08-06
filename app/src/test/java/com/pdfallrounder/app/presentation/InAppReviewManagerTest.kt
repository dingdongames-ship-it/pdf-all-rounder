package com.pdfallrounder.app.presentation

import android.app.Activity
import com.google.android.play.core.review.ReviewInfo
import com.google.android.play.core.review.ReviewManager
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.pdfallrounder.app.data.local.preferences.GateEventType
import com.pdfallrounder.app.data.local.preferences.ReviewGateEvent
import com.pdfallrounder.app.data.local.preferences.ReviewGateState
import com.pdfallrounder.app.data.local.preferences.ReviewGateStore
import com.pdfallrounder.app.data.local.preferences.SkipReason
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InAppReviewManagerTest {

    private val testDispatcher = StandardTestDispatcher()

    private val now = 1_750_000_000_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        InAppReviewManager.resetForTests()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        InAppReviewManager.resetForTests()
    }

    private fun skipReason(decision: InAppReviewManager.GateDecision): SkipReason? =
        (decision as? InAppReviewManager.GateDecision.Skip)?.reason

    // ── Pure gate evaluation ────────────────────────────────────────────────

    @Test
    fun `shows when all gates pass`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(launchCount = InAppReviewManager.firstRunLaunches),
            now,
            sessionPrompted = false,
        )
        assertEquals(InAppReviewManager.GateDecision.Show, decision)
    }

    @Test
    fun `skips when ad-sourced install is suppressed`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(suppressForever = true, launchCount = 5),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.SuppressedAd, skipReason(decision))
    }

    @Test
    fun `skips when user already engaged with a review flow`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(lastEngagedAtEpochMs = 42L, launchCount = 5),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.Engaged, skipReason(decision))
    }

    @Test
    fun `skips when lifetime cap reached`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(promptCount = InAppReviewManager.lifetimeCap, launchCount = 5),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.QuotaLifetime, skipReason(decision))
    }

    @Test
    fun `skips when inside the minimum interval`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(lastPromptAtEpochMs = now - InAppReviewManager.minIntervalMs + 1L, launchCount = 5),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.Interval, skipReason(decision))
    }

    @Test
    fun `shows when interval has exactly elapsed`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(lastPromptAtEpochMs = now - InAppReviewManager.minIntervalMs, launchCount = 5),
            now,
            sessionPrompted = false,
        )
        assertEquals(InAppReviewManager.GateDecision.Show, decision)
    }

    @Test
    fun `skips when already prompted this session`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(launchCount = 5),
            now,
            sessionPrompted = true,
        )
        assertEquals(SkipReason.Session, skipReason(decision))
    }


    @Test
    fun `skips when persisted session cooldown is active`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(
                lastSessionPromptAtEpochMs = now - InAppReviewManager.sessionCooldownMs + 1L,
                launchCount = 5,
            ),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.Session, skipReason(decision))
    }

    @Test
    fun `shows when persisted session cooldown has elapsed`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(
                lastSessionPromptAtEpochMs = now - InAppReviewManager.sessionCooldownMs,
                launchCount = 5,
            ),
            now,
            sessionPrompted = false,
        )
        assertEquals(InAppReviewManager.GateDecision.Show, decision)
    }
    @Test
    fun `skips during the first-run window`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(launchCount = InAppReviewManager.firstRunLaunches - 1),
            now,
            sessionPrompted = false,
        )
        assertEquals(SkipReason.FirstRun, skipReason(decision))
    }

    @Test
    fun `shows on the fifth launch`() {
        val decision = InAppReviewManager.evaluateGate(
            ReviewGateState(launchCount = InAppReviewManager.firstRunLaunches),
            now,
            sessionPrompted = false,
        )
        assertEquals(InAppReviewManager.GateDecision.Show, decision)
    }

    // ── Orchestration ───────────────────────────────────────────────────────

    @Test
    fun `records shown and engaged when the review flow succeeds`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(launchCount = 5))
        val activity = mockk<Activity>(relaxed = true)
        every { activity.isFinishing } returns false

        val reviewInfo = mockk<ReviewInfo>()
        val requestTask = mockk<Task<ReviewInfo>>()
        val flowTask = mockk<Task<Void>>()
        every { requestTask.isSuccessful } returns true
        every { requestTask.result } returns reviewInfo
        every { requestTask.addOnCompleteListener(any<OnCompleteListener<ReviewInfo>>()) } answers {
            (it.invocation.args[0] as OnCompleteListener<ReviewInfo>).onComplete(requestTask)
            requestTask
        }
        every { flowTask.isSuccessful } returns true
        every { flowTask.addOnCompleteListener(any<OnCompleteListener<Void>>()) } answers {
            (it.invocation.args[0] as OnCompleteListener<Void>).onComplete(flowTask)
            flowTask
        }
        val reviewManager = mockk<ReviewManager>()
        every { reviewManager.requestReviewFlow() } returns requestTask
        every { reviewManager.launchReviewFlow(activity, reviewInfo) } returns flowTask

        InAppReviewManager.reviewManagerFactory = { reviewManager }
        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = activity

        InAppReviewManager.maybeLaunchReviewInternal(activity, now)

        assertEquals(1, store.stateFlow.value.promptCount)
        assertEquals(now, store.stateFlow.value.lastPromptAtEpochMs)
        assertEquals(now, store.stateFlow.value.lastEngagedAtEpochMs)
        assertTrue(store.events.any { it.type == GateEventType.Shown })
        assertTrue(store.events.any { it.type == GateEventType.Engaged })
        assertTrue(InAppReviewManager.promptedThisSession)
        verify { reviewManager.launchReviewFlow(activity, reviewInfo) }
    }

    @Test
    fun `records api_unavailable skip when request fails`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(launchCount = 5))
        val activity = mockk<Activity>(relaxed = true)
        every { activity.isFinishing } returns false

        val requestTask = mockk<Task<ReviewInfo>>()
        every { requestTask.isSuccessful } returns false
        every { requestTask.addOnCompleteListener(any<OnCompleteListener<ReviewInfo>>()) } answers {
            (it.invocation.args[0] as OnCompleteListener<ReviewInfo>).onComplete(requestTask)
            requestTask
        }
        val reviewManager = mockk<ReviewManager>()
        every { reviewManager.requestReviewFlow() } returns requestTask

        InAppReviewManager.reviewManagerFactory = { reviewManager }
        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = activity

        InAppReviewManager.maybeLaunchReviewInternal(activity, now)

        assertEquals(SkipReason.ApiUnavailable, store.events.single().reason)
        assertEquals(0, store.stateFlow.value.promptCount)
        verify(exactly = 0) { reviewManager.launchReviewFlow(any(), any()) }
    }

    @Test
    fun `records skip when gate blocks and never launches`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(suppressForever = true, launchCount = 5))
        val activity = mockk<Activity>(relaxed = true)

        InAppReviewManager.reviewManagerFactory = { error("launch must not be attempted") }
        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = activity

        InAppReviewManager.maybeLaunchReviewInternal(activity, now)

        assertEquals(SkipReason.SuppressedAd, store.events.single().reason)
        assertEquals(0, store.stateFlow.value.promptCount)
    }

    @Test
    fun `does not launch when activity is no longer current`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(launchCount = 5))
        val staleActivity = mockk<Activity>(relaxed = true)
        val currentActivity = mockk<Activity>(relaxed = true)
        every { staleActivity.isFinishing } returns false

        val reviewInfo = mockk<ReviewInfo>()
        val requestTask = mockk<Task<ReviewInfo>>()
        every { requestTask.isSuccessful } returns true
        every { requestTask.result } returns reviewInfo
        every { requestTask.addOnCompleteListener(any<OnCompleteListener<ReviewInfo>>()) } answers {
            (it.invocation.args[0] as OnCompleteListener<ReviewInfo>).onComplete(requestTask)
            requestTask
        }
        val reviewManager = mockk<ReviewManager>()
        every { reviewManager.requestReviewFlow() } returns requestTask

        InAppReviewManager.reviewManagerFactory = { reviewManager }
        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = currentActivity

        // The captured activity (stale) differs from the current one — must not launch.
        InAppReviewManager.maybeLaunchReviewInternal(staleActivity, now)

        verify(exactly = 0) { reviewManager.launchReviewFlow(any(), any()) }
        assertEquals(0, store.stateFlow.value.promptCount)
        assertTrue(store.events.isEmpty())
        assertFalse(InAppReviewManager.promptedThisSession)
    }

    @Test
    fun `public api defers to the gate via the main dispatcher`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(suppressForever = true, launchCount = 5))
        val activity = mockk<Activity>(relaxed = true)

        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = activity

        InAppReviewManager.maybeLaunchReview()
        testScheduler.advanceUntilIdle()

        assertEquals(SkipReason.SuppressedAd, store.events.single().reason)
        assertNull(store.stateFlow.value.lastPromptAtEpochMs.takeIf { it != 0L })
    }

    @Test
    fun `gives up when play task never completes`() = runTest {
        val store = FakeReviewGateStore(ReviewGateState(launchCount = 5))
        val activity = mockk<Activity>(relaxed = true)
        val requestTask = mockk<Task<ReviewInfo>>()
        every { requestTask.addOnCompleteListener(any<OnCompleteListener<ReviewInfo>>()) } answers { requestTask }
        val reviewManager = mockk<ReviewManager>()
        every { reviewManager.requestReviewFlow() } returns requestTask

        InAppReviewManager.reviewManagerFactory = { reviewManager }
        InAppReviewManager.gateStoreFactory = { store }
        InAppReviewManager.currentActivity = activity

        val job = launch { InAppReviewManager.maybeLaunchReviewInternal(activity, now) }
        advanceTimeBy(InAppReviewManager.REVIEW_TASK_TIMEOUT_MS + 1L)
        runCurrent()
        job.join()

        assertTrue(store.events.isEmpty())
        assertEquals(0, store.stateFlow.value.promptCount)
        assertFalse(InAppReviewManager.promptedThisSession)
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private class FakeReviewGateStore(initial: ReviewGateState) : ReviewGateStore {
        val stateFlow = MutableStateFlow(initial)
        val events = mutableListOf<ReviewGateEvent>()

        override suspend fun state(): ReviewGateState = stateFlow.value

        override suspend fun events(): List<ReviewGateEvent> = events.toList()

        override suspend fun recordLaunch() {
            stateFlow.value = stateFlow.value.copy(launchCount = stateFlow.value.launchCount + 1)
        }

        override suspend fun recordShown(atEpochMs: Long) {
            stateFlow.value = stateFlow.value.copy(
                lastPromptAtEpochMs = atEpochMs,
                promptCount = stateFlow.value.promptCount + 1,
            )
            events += ReviewGateEvent(GateEventType.Shown, null, atEpochMs)
        }

        override suspend fun recordEngaged(atEpochMs: Long) {
            stateFlow.value = stateFlow.value.copy(lastEngagedAtEpochMs = atEpochMs)
            events += ReviewGateEvent(GateEventType.Engaged, null, atEpochMs)
        }

        override suspend fun recordSkipped(reason: SkipReason, atEpochMs: Long) {
            events += ReviewGateEvent(GateEventType.Skipped, reason, atEpochMs)
        }

        override suspend fun setSuppressForever(atEpochMs: Long) {
            stateFlow.value = stateFlow.value.copy(suppressForever = true)
        }
    }
}
