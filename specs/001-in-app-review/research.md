# Research: In-App Review Gate Design

Phase 0 output for `001-in-app-review`. Each decision lists the choice, rationale, and alternatives considered. All spec `NEEDS CLARIFICATION`-class unknowns are resolved here.

## Decision 1 — Session quota (FR-003)

- **Decision**: A process-lifetime in-memory flag `sessionPrompted` on the `InAppReviewManager` singleton, reset on process start; a persisted 30-minute cooldown as a fallback so a process restart cannot reset the session cap mid-use.
- **Rationale**: For a mobile app, "session" ≈ process lifetime. An in-memory boolean is the simplest correct approximation and is trivially testable. The persisted cooldown covers the edge case where the process is killed and restarted within minutes.
- **Alternatives considered**: Persisted session-id/timestamp scheme — rejected (over-engineered; no cross-process requirement).

## Decision 2 — Lifetime quota and interval (FR-005)

- **Decision**: Persisted `promptCount`, capped at **3 per install lifetime**; minimum interval **90 days** between prompts (both configurable constants). Replaces the current hard-coded 30-day interval.
- **Rationale**: Aligns with the spec's defaults (Assumptions section) and with Google Play guidance to request reviews sparingly. Google additionally throttles server-side, so 3/90-day is conservative and safe.
- **Alternatives considered**: Keep 30 days with no lifetime cap — rejected (spec default + Play guidance favor fewer, and SC-003 needs the cap).

## Decision 3 — "Already rated" observability (FR-004)

- **Decision**: Treat a **completed review flow** (the `launchReviewFlow` task succeeds) as terminal for this install — persist `lastEngagedAtEpochMs` and stop prompting. Do not attempt to detect the actual rating value.
- **Rationale**: The Play In-App Review API does **not** expose whether the user submitted a rating — success only means the flow completed. Persisting "engaged" is the honest, policy-safe proxy; further suppression is handled by Play itself.
- **Alternatives considered**: Custom "rate us" web/dialog fallback to detect rating — rejected (Play policy risk, duplicate UX).

## Decision 4 — Storage migration (FR-005, FR-008)

- **Decision**: Migrate the gate state from SharedPreferences (`in_app_review`) to a DataStore Preferences store `review_gate`, accessed via a new `ReviewGatePreferences` class in `data/local/preferences/`, mirroring `ThemePreferences`.
- **Rationale**: DataStore is the established storage pattern in this codebase; it provides flow-based reads (better for tests and future analytics) and coroutine-friendly writes. The current SharedPreferences key is only read by `InAppReviewManager`.
- **Alternatives considered**: Keep SharedPreferences — rejected (inconsistent with codebase convention; harder to test with coroutines).
- **Migration note**: On first read, DataStore returns defaults, so the old SharedPreferences value is simply abandoned (acceptable: it only held a 30-day timestamp; the new 90-day interval makes any earlier value stale anyway).

## Decision 5 — Outcome recording (FR-008)

- **Decision**: Record each gate decision as a `ReviewGateEvent` (type: `shown`, `engaged`, `skipped`; reason: `quota_lifetime`, `interval`, `session`, `engaged`, `first_run`, `suppressed_ad`, `api_unavailable`, `no_activity`) with a timestamp, persisted in the same DataStore store, and exposed as a `Flow<ReviewGateEvent>` for future analytics.
- **Rationale**: SC-002 (≥60% respond), SC-003 (<5% multi-prompt sessions) and SC-005 (rating improvement) are unmeasurable without this data. A local append-only record is the minimal viable instrumentation (no backend exists).
- **Alternatives considered**: Logcat-only logging — rejected (not analyzable post-hoc); Firebase Analytics events — rejected (no analytics SDK currently integrated; would broaden scope).

## Decision 6 — Ad-click suppression (FR-009) — Phase 2

- **Decision**: Phase 2, optional: add `com.android.installreferrer:installreferrer`, read the Play install referrer once at first launch, and if it contains ad/campaign markers, set `suppressForever = true` in the gate state.
- **Rationale**: Google Play policy prohibits requesting reviews from users who installed via an ad click. The install-referrer API is the standard mechanism. Deferred to phase 2 to keep phase 1 small and reviewable.
- **Alternatives considered**: Skip entirely — rejected (policy risk at release review); UTM/deferred-deep-link parsing — rejected (requires advertiser infrastructure; install referrer covers the primary case).

## Decision 7 — First-run suppression window (FR-006)

- **Decision**: Suppress prompts for the first **5 launches** of the app (persisted launch counter), in addition to the existing no-prompt-during-gesture property of trigger placement.
- **Rationale**: The app has no onboarding flow, but asking for a review on the very first use is bad UX and inflates SC-003. A short launch window is cheap insurance.
- **Alternatives considered**: No window — rejected (first-launch prompt risk); tie to a specific feature (e.g., first open of a PDF) — rejected (unnecessary coupling).

## Decision 8 — Test strategy

- **Decision**: Robolectric-based unit tests for `InAppReviewManager` (deterministic clock injection via a `nowMs: () -> Long` function), MockK for `ReviewManagerFactory`/`ReviewManager`, `kotlinx-coroutines-test` for DataStore flows. Follows existing conventions (`MergeSplitViewModelTest`, `PDFEditorViewModelTest`).
- **Rationale**: Gate logic is pure decision logic — highly unit-testable without device. Robolectric handles `SharedPreferences`-adjacent Android APIs (replaced by DataStore test rules); MockK isolates the Play SDK.
- **Alternatives considered**: Instrumented tests only — rejected (slow, can't verify the Play dialog in CI anyway).

## Open items for implementation

- None blocking. Phase-2 decision 6 is intentionally deferred and does not affect FR-001–FR-008 acceptance.
