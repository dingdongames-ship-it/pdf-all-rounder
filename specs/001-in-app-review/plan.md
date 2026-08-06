# Implementation Plan: In-App Review

**Branch**: `001-in-app-review` | **Date**: 2026-08-06 | **Spec**: [spec.md](specs/001-in-app-review/spec.md)

**Input**: Feature specification from `/specs/001-in-app-review/spec.md`

**Note**: This is a **brownfield** plan. The feature is already partially implemented (see commit `feat: baseline profiles, in-app review, biometric trash gate & N+2 preload`). This plan documents the existing design and the work needed to close the gap between the spec (US1–US3, FR-001–FR-009) and the shipped code.

## Summary

Primary requirement (spec): prompt satisfied users to review the app on Google Play after qualifying operations (export, convert, merge, split), with fatigue guards (session + lifetime quotas) and interruption guards (never during onboarding/editing, never for ad-click-originated users).

**Current state (implemented):**
- `InAppReviewManager` (object) in `presentation/` — `maybeLaunchReview()` gated by a **30-day interval** persisted in SharedPreferences (`in_app_review`), stale-activity guard via `WeakReference`, silent no-op on API failure.
- Wired into 3 ViewModels at 5 success points: `ConverterViewModel` (×2 — image→PDF, text→PDF), `MergeSplitViewModel` (×2 — merge, split), `PDFEditorViewModel` (×1 — annotation export).
- `currentActivity` maintained by `MainActivity` lifecycle callbacks.

**Gap analysis (spec → code):**

| Spec item | Status | Gap work |
|---|---|---|
| FR-001 prompt after qualifying ops | ✅ Implemented | — |
| FR-002 non-blocking, dismissible | ✅ Implemented (system dialog) | — |
| FR-007 graceful API unavailability | ✅ Implemented | — |
| FR-003 ≤1 prompt per session | ❌ | Add session cap |
| FR-005 lifetime cap + 90-day interval | ❌ | 30-day → 90-day interval; add lifetime cap 3 |
| FR-004 never re-prompt a rater | ⚠️ Approximated | Treat flow completion as terminal (API does not expose rating outcome) |
| FR-006 suppress during onboarding/first run | ⚠️ Partial | Add first-run suppression window (no onboarding flow exists) |
| FR-008 record outcomes | ❌ | Add gate-outcome recording (DataStore) |
| FR-009 never prompt ad-click users | ❌ | Phase 2: install-referrer detection |

**Approach**: extend `InAppReviewManager` with a DataStore-backed `ReviewGatePreferences` (project convention — see `ThemePreferences`), add session/lifetime/first-run guards, outcome recording, and (phase 2) install-referrer ad-click suppression. Add Robolectric + MockK unit tests. No new UI screens.

## Technical Context

**Language/Version**: Kotlin (JVM target per `app/build.gradle.kts`), Jetpack Compose (BOM), Material 3

**Primary Dependencies**:
- `com.google.android.play:review-ktx` **2.0.1** — already declared (existing)
- `androidx.datastore:datastore-preferences` — already used by `ThemePreferences` (existing)
- `com.android.installreferrer:installreferrer` — **new**, phase 2 only

**Storage**: DataStore Preferences (project convention). Current implementation uses SharedPreferences (`in_app_review`) — to be migrated to DataStore.

**Testing**: JUnit + `kotlinx-coroutines-test` + MockK + Robolectric (existing conventions, e.g. `MergeSplitViewModelTest`)

**Target Platform**: Android 7.0+ — `minSdk 24`, `targetSdk/compileSdk 36`

**Project Type**: mobile-app (single module, MVVM)

**Performance Goals**: prompt appears within 2 s of operation completion, zero measurable jank (SC-001)

**Constraints**: Play Store-only distribution (API requires Play); the review dialog availability is opaque and may silently no-op; the API does **not** expose whether the user actually submitted a rating

**Scale/Scope**: 5 trigger points across 3 ViewModels; ~3 new/changed source files + 1 new test file

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

- ⚠️ **Status: NOT RATIFIED.** `.specify/memory/constitution.md` is still the uninitialized template (`[PLACEHOLDER]` tokens). `/speckit-constitution` has not been run.
- No enforceable principles exist, so no gate violations can be asserted or waived. Re-evaluate after Phase 1.
- **Recommendation**: run `/speckit-constitution` before `/speckit-tasks` so task generation can reference governance rules.

## Project Structure

### Documentation (this feature)

```text
specs/001-in-app-review/
├── plan.md              # This file
├── research.md          # Phase 0 — design decisions
├── data-model.md        # Phase 1 — ReviewGateState
├── quickstart.md        # Phase 1 — validation guide
├── contracts/
│   └── review-gate.md   # Phase 1 — caller ↔ gate contract
└── tasks.md             # NOT created by plan
```

### Source Code (repository root)

```text
app/src/main/java/com/pdfallrounder/app/
├── presentation/
│   ├── InAppReviewManager.kt           # existing — gate evaluation + launch (extend)
│   └── MainActivity.kt                 # existing — currentActivity lifecycle (unchanged)
├── presentation/viewmodel/
│   ├── ConverterViewModel.kt           # existing — 2 triggers (unchanged)
│   ├── MergeSplitViewModel.kt          # existing — 2 triggers (unchanged)
│   └── PDFEditorViewModel.kt           # existing — 1 trigger (unchanged)
└── data/local/preferences/
    └── ReviewGatePreferences.kt        # NEW — DataStore-backed gate store

app/src/test/java/com/pdfallrounder/app/presentation/
└── InAppReviewManagerTest.kt           # NEW — Robolectric + MockK gate tests
```

**Structure Decision**: single-module app; the feature follows the existing MVVM pattern — ViewModels call `InAppReviewManager.maybeLaunchReview()` at success points (already wired); gate persistence is extracted into the existing `data/local/preferences/` layer as DataStore, mirroring `ThemePreferences`. No new modules, no new screens, no changes to trigger call sites.

## Complexity Tracking

> Filled ONLY if Constitution Check has violations that must be justified.

No violations asserted — constitution is uninitialized, so gates are vacuous. N/A.

## Phase 0 — Research

See `research.md` — resolves the gate-design decisions (session/lifetime quotas, rated-outcome observability, storage migration, outcome recording, ad-click suppression, first-run window, test strategy). No unresolved `NEEDS CLARIFICATION` markers remain.

## Phase 1 — Design

See:
- `data-model.md` — `ReviewGateState` entity, fields, transitions, validation
- `contracts/review-gate.md` — the `maybeLaunchReview()` contract, call sites, DataStore schema
- `quickstart.md` — build/test commands and manual validation matrix

**Post-Phase-1 Constitution re-check**: unchanged — constitution still unratified; no new violations introduced by the design (no new dependencies beyond one phase-2 library, no architecture changes).
