# Contract: Review Gate (callers ↔ InAppReviewManager)

Phase 1 output for `001-in-app-review`. Documents the interface between trigger points (ViewModels) and the review gate, plus the DataStore schema.

## 1. Public entry point

```kotlin
object InAppReviewManager {
    fun maybeLaunchReview()  // existing signature — unchanged
    var currentActivity: Activity?  // maintained by MainActivity
}
```

**Contract of `maybeLaunchReview()`**:

- **Precondition**: none strict — safe to call from any thread, any time, any number of times.
- **Postconditions**:
  - At most **one** prompt per process/session (FR-003).
  - At most **3** prompts per install lifetime, **≥90 days** apart (FR-005).
  - Never prompts once a review flow has completed (`lastEngagedAt` set) (FR-004 proxy).
  - Never prompts before launch #5 (first-run window, FR-006).
  - Never throws; never shows error UI; silently no-ops when the Play API is unavailable (FR-007).
  - Records every decision as a `ReviewGateEvent` (FR-008).
- **Threading**: gate evaluation on `Dispatchers.Default/IO`; `requestReviewFlow`/`launchReviewFlow` interaction confined to the main thread; state writes via DataStore (suspend).

## 2. Call sites (existing, unchanged)

| File | Trigger | Line refs |
|---|---|---|
| `ConverterViewModel` | image→PDF conversion success | 2 call sites |
| `ConverterViewModel` | text→PDF conversion success | 2 call sites |
| `MergeSplitViewModel` | merge success | 1 call site |
| `MergeSplitViewModel` | split success | 1 call site |
| `PDFEditorViewModel` | annotation export success | 1 call site |

No new call sites are required by this feature.

## 3. Activity lifecycle contract

- `MainActivity.onResume` → `InAppReviewManager.currentActivity = this`
- `MainActivity.onPause` → `InAppReviewManager.currentActivity = null`
- Held via `WeakReference`; launch guarded by `currentActivity === activity && !activity.isFinishing` (prevents presenting on a backgrounded/finished activity).

## 4. DataStore schema (`review_gate`)

| Key | Type | Default | Purpose |
|---|---|---|---|
| `last_prompt_at_ms` | Long | 0 | interval gate |
| `last_session_prompt_at_ms` | Long | 0 | persisted session cooldown (30 min) |
| `prompt_count` | Int | 0 | lifetime cap gate |
| `last_engaged_at_ms` | Long | 0 | terminal engaged gate |
| `suppress_forever` | Boolean | false | ad-click suppression (phase 2) |
| `launch_count` | Int | 0 | first-run window |
| `events` | List<String> | [] | append-only `ReviewGateEvent` records (JSON-encoded) |

## 5. Error contract

- `requestReviewFlow` failure (incl. non-Play install, offline, debug build) → record `skipped(api_unavailable)`, no UI, no crash.
- `launchReviewFlow` failure → recorded, no crash.
- DataStore write failure → logged, prompt still proceeds or is skipped safely; never blocks UI.

## 6. Extensions

No `.specify/extensions.yml` exists — hook sections skipped for this run. Phase-2 install-referrer dependency is additive and does not alter this contract.
