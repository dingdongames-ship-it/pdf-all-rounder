# Quickstart: In-App Review Validation

Phase 1 output for `001-in-app-review`. Runnable validation scenarios proving the feature works end-to-end. Implementation details live in `tasks.md` (phase 2); the data model is in `data-model.md`, contracts in `contracts/review-gate.md`.

## Prerequisites

- JDK 21 (already installed), Android Studio SDK configured (`local.properties`).
- A **Play Store–signed install** for dialog verification — the system review dialog only appears for Play-installed apps. Debug/`assembleDebug` installs will exercise the silent-no-op path (still valuable).

## Build & automated tests

From the repository root (`D:/Coded Software in Python/PDF All Rounder`):

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Expected:
- Build succeeds with 0 errors.
- Unit suite passes, including the new `InAppReviewManagerTest` (Robolectric + MockK) and the existing `MergeSplitViewModelTest`, `PDFEditorViewModelTest`, `ConverterViewModelTest`.

## Manual validation matrix

| # | Scenario | Steps | Expected outcome |
|---|---|---|---|
| V1 | First-run window (FR-006) | Fresh install (Play), complete a conversion on first launch | No prompt (launch count < 5) |
| V2 | Prompt on success (FR-001) | Launch the app ≥5 times, then convert an image/text to PDF | Review prompt appears within ~2 s, non-blocking |
| V3 | Session cap (FR-003) | In the same session as V2, immediately merge + split another doc | No second prompt |
| V4 | Engaged terminal (FR-004) | In V2's prompt, submit a rating or let flow complete; repeat V2 next session | Never prompted again (recorded as engaged) |
| V5 | Lifetime cap (FR-005) | With 3 prompts shown historically, complete more operations | No prompt (cap reached); interval ≥90 days also respected |
| V6 | API unavailable (FR-007) | Airplane mode / non-Play install / debug build, complete a qualifying op | Silent skip — no crash, no toast, no dialog |
| V7 | Ad-click suppression (FR-009, phase 2) | Install via ad-click referrer (test referrer), complete ops | Never prompted (`suppressForever`) |
| V8 | Outcomes recorded (FR-008) | After V2–V6, inspect `review_gate` DataStore / gate events | `shown`/`engaged`/`skipped(reason)` events present with timestamps |

## Verification of success criteria

- **SC-001** (prompt ≤2 s, no jank): V2 with a mid-range reference device; check perf via system traces.
- **SC-002** (≥60% respond): aggregate `ReviewGateEvent` data from V2–V8 testers during the 14-day closed test.
- **SC-003** (<5% sessions with >1 prompt): event data — `shown` events per session.
- **SC-004** (zero crashes/ANRs): Android Vitals dashboard during closed testing.
- **SC-005** (rating improves ≤90 days): Play Console rating trend after launch.

## Notes

- The system dialog is rendered by Google Play, not the app — visual styling is not under our control and not testable in CI.
- V7 requires the phase-2 install-referrer work; skip until then.
