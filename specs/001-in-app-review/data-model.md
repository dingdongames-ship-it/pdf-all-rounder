# Data Model: ReviewGateState

Phase 1 output for `001-in-app-review`. Defines the persisted + in-memory state that governs when the in-app review prompt may appear.

## Entity: ReviewGateState

Per-install record of review-gate eligibility. Stored locally; no server component.

| Field | Type | Default | Description |
|---|---|---|---|
| `lastPromptAtEpochMs` | Long | `0` | When the prompt was last shown (drives the 90-day interval) |
| `lastSessionPromptAtEpochMs` | Long | `0` | When the prompt was last shown in this session window (drives the 30-min persisted session cooldown, research Decision 1) |
| `promptCount` | Int | `0` | Lifetime number of prompts shown (drives the cap of 3) |
| `lastEngagedAtEpochMs` | Long | `0` | When a review flow last completed — terminal marker (FR-004 proxy) |
| `suppressForever` | Boolean | `false` | Set by ad-click suppression (phase 2) |
| `launchCount` | Int | `0` | Number of app launches (first-run window: suppress until 5) |
| `sessionPrompted` | Boolean (in-memory only) | `false` | Process-lifetime session flag (FR-003); reset on process start |

## Storage

- **Store**: DataStore Preferences, file name `review_gate` (new), matching the `ThemePreferences` pattern (`data/local/preferences/`).
- **Keys** (preferences keys): `last_prompt_at_ms`, `prompt_count`, `last_engaged_at_ms`, `suppress_forever`, `launch_count`.
- **Events** (append-only): `ReviewGateEvent(type, reason, epochMs)` — `shown`, `engaged`, or `skipped` with a reason enum (`quota_lifetime`, `interval`, `session`, `engaged`, `first_run`, `suppressed_ad`, `api_unavailable`, `no_activity`). Persisted as a list of records for FR-008 analytics.
- **Migration**: existing SharedPreferences `in_app_review` key is abandoned (only held a 30-day timestamp; superseded by the 90-day interval defaults).

## Validation Rules

- `promptCount >= 0`; timestamps are monotonic non-decreasing (`lastPromptAtEpochMs`, `lastEngagedAtEpochMs`).
- `launchCount` increments once per cold process start.
- No clock-drift protection required beyond monotonic checks (a user changing the clock can only delay a prompt, never force one early beyond the interval check).

## State Transitions

```text
operationCompleted (convert / merge / split / export)
        │
        ▼
┌────────────────────── GATE EVALUATION ──────────────────────┐
│ 1. suppressForever?            → skip (reason: suppressed_ad)│
│ 2. lastEngagedAtMs > 0?        → skip (reason: engaged)      │
│ 3. promptCount >= 3?           → skip (reason: quota_lifetime)│
│ 4. now - lastPromptAt < 90d?   → skip (reason: interval)     │
│ 5. sessionPrompted?            → skip (reason: session)      │
│ 6. launchCount < 5?            → skip (reason: first_run)    │
│ 7. currentActivity == null?    → skip (reason: no_activity)  │
│                       │ ALL PASS                              │
│                       ▼                                      │
│   requestReviewFlow → launchReviewFlow (non-blocking)        │
│        │ success                    │ failure                 │
│        ▼                            ▼                        │
│   record shown (promptCount+1,      skip (reason:            │
│   lastPromptAt, sessionPrompted)    api_unavailable)         │
│        │                                                    │
│        ▼                                                    │
│   flow completes → record engaged (lastEngagedAt)           │
└──────────────────────────────────────────────────────────────┘
```

## Access Interface (planned)

```kotlin
interface ReviewGateStore {
    val state: Flow<ReviewGateState>
    val events: Flow<ReviewGateEvent>
    suspend fun recordLaunch()
    suspend fun recordShown()
    suspend fun recordEngaged()
    suspend fun recordSkipped(reason: ReviewGateEvent.Reason)
    suspend fun setSuppressForever()
}
```

`InAppReviewManager` consumes this interface; tests inject a fake. See `contracts/review-gate.md` for the full contract.
