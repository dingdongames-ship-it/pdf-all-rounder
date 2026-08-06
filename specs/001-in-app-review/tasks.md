---

description: "Task list for the in-app review gate feature (001-in-app-review)"
---

# Tasks: In-App Review Gate

**Input**: Design documents from `/specs/001-in-app-review/`

**Prerequisites**: plan.md (required), spec.md (required for user stories), research.md, data-model.md, contracts/

**Tests**: Test tasks are included — the spec defines measurable success criteria (SC-001..SC-005) and the project convention is unit-tested gate logic.

**Organization**: Tasks are grouped by user story to enable independent implementation and testing of each story.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: Which user story this task belongs to (e.g., US1, US2, US3)
- Include exact file paths in descriptions

## Path Conventions

- **Mobile (this project)**: `app/src/main/java/com/pdfallrounder/app/` + `app/src/test/java/com/pdfallrounder/app/`
- Storage layer: `data/local/preferences/` (DataStore convention, mirrors `ThemePreferences`)
- Presentation: `presentation/` (singleton service) + `presentation/viewmodel/` (call sites)

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Dependencies and project wiring the gate needs

- [x] T001 Confirm `com.google.android.play:review-ktx` 2.0.1 declared in `gradle/libs.versions.toml` + `app/build.gradle.kts`
- [x] T002 Confirm `androidx.datastore:datastore-preferences` 1.1.1 declared in `gradle/libs.versions.toml` + `app/build.gradle.kts`
- [x] T003 [P] Add `com.android.installreferrer:installreferrer` dependency for ad-click suppression (FR-009) in `gradle/libs.versions.toml` + `app/build.gradle.kts`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: The persisted gate store every user story reads/writes

**⚠️ CRITICAL**: No user story work can begin until this phase is complete

- [x] T004 Create `ReviewGateState` data class + `SkipReason` + `ReviewGateEvent` enums/model in `app/src/main/java/com/pdfallrounder/app/data/local/preferences/ReviewGateStore.kt`
- [x] T005 [P] Define `ReviewGateStore` interface (state/events/recordLaunch/recordShown/recordEngaged/recordSkipped/setSuppressForever) in `app/src/main/java/com/pdfallrounder/app/data/local/preferences/ReviewGateStore.kt`
- [x] T006 [P] Implement `DataStoreReviewGateStore` with `review_gate` preferences file and `last_prompt_at_ms`/`prompt_count`/`last_engaged_at_ms`/`suppress_forever`/`launch_count`/`events` keys in `app/src/main/java/com/pdfallrounder/app/data/local/preferences/ReviewGateStore.kt`
- [x] T007 Implement chronologically-sorted `events()` read (FR-008) in `DataStoreReviewGateStore` (`app/src/main/java/com/pdfallrounder/app/data/local/preferences/ReviewGateStore.kt`)

**Checkpoint**: Foundation ready - user story implementation can now begin in parallel

---

## Phase 3: User Story 1 - Complete an operation, get invited to review (Priority: P1) 🎯 MVP

**Goal**: After a qualifying operation (export/convert/merge/split) succeeds, offer the Play review flow non-blockingly, handing off to the system dialog and never blocking the UI (FR-001, FR-002, FR-007).

**Independent Test**: Complete one qualifying operation → prompt appears within moments, dismissible without interrupting flow (see `specs/001-in-app-review/quickstart.md`).

### Tests for User Story 1

> **NOTE: Write these tests FIRST, ensure they FAIL before implementation**

- [x] T008 [P] [US1] Orchestration test `records shown and engaged when the review flow succeeds` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T009 [P] [US1] Orchestration test `records api_unavailable skip when request fails` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`

### Implementation for User Story 1

- [x] T010 [US1] Implement `InAppReviewManager` object with `maybeLaunchReview()` entry point, `currentActivity` WeakReference lifecycle, and injectable `gateStoreFactory`/`reviewManagerFactory`/`nowMs` in `app/src/main/java/com/pdfallrounder/app/presentation/InAppReviewManager.kt`
- [x] T011 [US1] Implement `launchFlow()` — request + launch review flow with 30s timeout (`REVIEW_TASK_TIMEOUT_MS`), stale-activity guard (`currentActivity === activity && !activity.isFinishing`), silent no-op on API failure in `app/src/main/java/com/pdfallrounder/app/presentation/InAppReviewManager.kt`
- [x] T012 [US1] Wire success-point triggers (5 existing call sites, unchanged): `ConverterViewModel` (image/text→PDF), `MergeSplitViewModel` (merge/split), `PDFEditorViewModel` (annotation export) in `app/src/main/java/com/pdfallrounder/app/presentation/viewmodel/`
- [x] T013 [US1] Maintain `currentActivity` via MainActivity lifecycle callbacks in `app/src/main/java/com/pdfallrounder/app/presentation/MainActivity.kt`

**Checkpoint**: At this point, User Story 1 should be fully functional and testable independently

---

## Phase 4: User Story 2 - No prompt fatigue (Priority: P2)

**Goal**: Max one prompt per session; never again after rating/dismissing; lifetime cap mirroring Google's frequency limits (FR-003, FR-005, FR-004, FR-008).

**Independent Test**: Trigger qualifying operations repeatedly → only one prompt per session, ≤3 lifetime, ≥90 days apart, and never after a completed flow.

### Tests for User Story 2

- [x] T014 [P] [US2] Gate unit test `skips when already prompted this session` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T015 [P] [US2] Gate unit test `skips when lifetime cap reached` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T016 [P] [US2] Gate unit test `skips when inside the minimum interval` + `shows when interval has exactly elapsed` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T017 [P] [US2] Gate unit test `skips when user already engaged with a review flow` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`

### Implementation for User Story 2

- [x] T018 [US2] Implement `evaluateGate()` order: suppressForever → engaged → lifetime cap → 90-day interval → session → first-run → show, with `lifetimeCap`/`minIntervalMs`/`firstRunLaunches` constants in `app/src/main/java/com/pdfallrounder/app/presentation/InAppReviewManager.kt`
- [x] T019 [US2] Record "shown" at flow invocation (not completion) so Play-side throttling cannot retry and burn quota; persist `lastPromptAtEpochMs` + increment `promptCount` in `DataStoreReviewGateStore.recordShown` (`app/src/main/java/com/pdfallrounder/app/data/local/preferences/ReviewGateStore.kt`)
- [x] T020 [US2] Record `recordEngaged()` as terminal marker (`lastEngagedAtEpochMs`) on flow completion in `app/src/main/java/com/pdfallrounder/app/presentation/InAppReviewManager.kt`
- [x] T021 [US2] Record every skip decision as `ReviewGateEvent` via `recordSkipped(reason, now)` in `app/src/main/java/com/pdfallrounder/app/presentation/InAppReviewManager.kt`

**Checkpoint**: At this point, User Stories 1 AND 2 should both work independently

---

## Phase 5: User Story 3 - Never interrupt sensitive moments (Priority: P3)

**Goal**: Suppressed during onboarding/first run and whenever Play review is unavailable; never prompt ad-click-originated users (FR-006, FR-007, FR-009).

**Independent Test**: Fresh install → no prompt before launch #5; ad-click installs (referrer markers) → `suppressForever` set, never prompted.

### Tests for User Story 3

- [x] T022 [P] [US3] Gate unit test `skips during the first-run window` + `shows on the fifth launch` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T023 [P] [US3] Gate unit test `skips when ad-sourced install is suppressed` in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T024 [P] [US3] Test `recordLaunch` increments the launch counter (first-run window driver)

### Implementation for User Story 3

- [x] T025 [US3] Implement `recordLaunch(context)` and wire `InAppReviewManager.recordLaunch(this)` in `MainActivity.onCreate` in `app/src/main/java/com/pdfallrounder/app/presentation/MainActivity.kt`
- [x] T026 [US3] Implement FR-009 ad-click suppression: read install referrer once at first launch; if it contains ad/campaign markers, call `setSuppressForever(atEpochMs)` via `ReviewGateStore` — new `InstallReferrerAdSourceDetector` in `app/src/main/java/com/pdfallrounder/app/data/local/referrer/` + wire in `MainActivity` / `InAppReviewManager`

**Checkpoint**: All user stories should now be independently functional

---

## Phase N: Polish & Cross-Cutting Concerns

**Purpose**: Improvements that affect multiple user stories

- [x] T027 [P] Documentation: keep `specs/001-in-app-review/plan.md` gap table + `contracts/review-gate.md` in sync with shipped code
- [x] T028 [P] Additional unit tests: `records skip when gate blocks and never launches`, `does not launch when activity is no longer current`, timeout-bounded task test in `app/src/test/java/com/pdfallrounder/app/presentation/InAppReviewManagerTest.kt`
- [x] T029 Run verification loop: `./gradlew :app:assembleDebug` + `./gradlew :app:testDebugUnitTest` — zero errors, zero failures
- [x] T030 [P] Run `specs/001-in-app-review/quickstart.md` manual validation matrix

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: No dependencies - can start immediately
- **Foundational (Phase 2)**: Depends on Setup completion - BLOCKS all user stories
- **User Stories (Phase 3+)**: All depend on Foundational phase completion
  - User stories can then proceed in parallel (if staffed)
  - Or sequentially in priority order (P1 → P2 → P3)
- **Polish (Final Phase)**: Depends on all desired user stories being complete

### User Story Dependencies

- **User Story 1 (P1)**: Can start after Foundational (Phase 2) - No dependencies on other stories
- **User Story 2 (P2)**: Can start after Foundational (Phase 2) - May integrate with US1 but should be independently testable
- **User Story 3 (P3)**: Can start after Foundational (Phase 2) - May integrate with US1/US2 but should be independently testable

### Within Each User Story

- Tests (if included) MUST be written and FAIL before implementation
- Models before services
- Services before endpoints
- Core implementation before integration
- Story complete before moving to next priority

### Parallel Opportunities

- T003/T005/T006/T007 run in parallel (different files/concerns)
- All gate unit tests (T014–T017, T022–T024) run in parallel (pure logic, no shared state)
- US1 orchestration tests (T008/T009) run in parallel with gate tests

---

## Parallel Example: User Story 2

```bash
# Launch all gate unit tests together:
Task: "Gate unit test: skips when already prompted this session"
Task: "Gate unit test: skips when lifetime cap reached"
Task: "Gate unit test: skips when inside the minimum interval"
Task: "Gate unit test: skips when user already engaged with a review flow"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete Phase 1: Setup
2. Complete Phase 2: Foundational (CRITICAL - blocks all stories)
3. Complete Phase 3: User Story 1
4. **STOP and VALIDATE**: Test User Story 1 independently
5. Deploy/demo if ready

### Incremental Delivery

1. Complete Setup + Foundational → Foundation ready
2. Add User Story 1 → Test independently → Deploy/Demo (MVP!)
3. Add User Story 2 → Test independently → Deploy/Demo
4. Add User Story 3 → Test independently → Deploy/Demo
5. Each story adds value without breaking previous stories

---

## Notes

- [P] tasks = different files, no dependencies
- [Story] label maps task to specific user story for traceability
- Each user story should be independently completable and testable
- Verify tests fail before implementing
- Commit after each task or logical group
- Stop at any checkpoint to validate story independently
- Avoid: vague tasks, same file conflicts, cross-story dependencies that break independence
- **Brownfield note**: FR-001–FR-008 shipped in commit `29dbd56`; T026 (FR-009) is the remaining unbuilt task at the time of this run

---

## Phase 6: Convergence

**Purpose**: Gaps found by /speckit-converge against spec, plan, research decisions, and the ratified constitution v1.0.0.

- [x] T031 Bound `readInstallReferrer()` await with `withTimeout` (e.g. 30 s, mirroring `InAppReviewManager.REVIEW_TASK_TIMEOUT_MS`), resuming null on timeout so a hung referrer-service binder cannot suspend the coroutine forever in the process-lifetime scope — per Constitution IV in `app/src/main/java/com/pdfallrounder/app/data/local/referrer/InstallReferrerAdSourceDetector.kt` (constitution violation, CRITICAL)
- [x] T032 Add persisted 30-minute session-cooldown fallback: new `last_session_prompt_at_ms` key in `DataStoreReviewGateStore`, set on `recordShown`, and checked in `evaluateGate` (skip reason `Session`) so a process restart within minutes cannot reset the session cap — per research Decision 1 / FR-003 (partial)
- [x] T033 Sync stale doc references: `ReviewGatePreferences.kt` → `ReviewGateStore.kt` and MainActivity "unchanged" → includes FR-009 wiring, across `research.md`, `data-model.md`, `contracts/review-gate.md` (partial, docs)
