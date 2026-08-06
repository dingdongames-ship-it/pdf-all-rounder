# Review Gate Requirements Quality Checklist: In-App Review

**Purpose**: Validate the quality, clarity, and completeness of the review-gate requirements (fatigue quotas, interruption guards, outcome recording) before/at implementation — a "unit test for the requirements", not a test of the code.
**Created**: 2026-08-06
**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md) · [contracts/review-gate.md](../contracts/review-gate.md)

## Requirement Completeness

- [x] CHK001 Are quota requirements defined for all three fatigue axes — per-session (FR-003), per-install lifetime (FR-005), and minimum interval (FR-005)? [Completeness, Spec §FR-003/FR-005]
- [x] CHK002 Is a terminal "never prompt again" rule defined once the user has engaged with a review flow? [Completeness, Spec §FR-004]
- [x] CHK003 Are interruption guards specified for first-run/onboarding (FR-006) and for ad-click-originated installs (FR-009)? [Completeness, Spec §FR-006/FR-009]
- [x] CHK004 Is outcome recording (shown/engaged/skipped with reasons) required for every gate decision? [Completeness, Spec §FR-008]
- [x] CHK005 Is the API-unavailability behavior specified as a silent, non-blocking no-op? [Completeness, Spec §FR-007]

## Requirement Clarity

- [x] CHK006 Are the quota numbers quantified (1/session, 3/lifetime, 90-day interval) rather than vague ("occasionally")? [Clarity, Spec §Assumptions]
- [x] CHK007 Is the first-run window quantified (5 launches) with a defined trigger (cold start)? [Clarity, Spec §FR-006, plan Decision 7]
- [x] CHK008 Is "engaged" operationally defined, given the Play API does not expose the actual rating outcome? [Clarity, Spec §FR-004, plan Decision 3]
- [x] CHK009 Is the ad-click detection mechanism specified (install referrer, phase 2) rather than left open-ended? [Clarity, Spec §FR-009, plan Decision 6]

## Requirement Consistency

- [x] CHK010 Do the gate-ordering rules (suppressForever → engaged → lifetime cap → interval → session → first-run) appear consistently in plan.md, data-model.md, and contracts/review-gate.md? [Consistency]
- [x] CHK011 Is "shown" consistently defined as flow-invocation time (not completion) across plan and data-model so Play-side throttling cannot retry? [Consistency]
- [x] CHK012 Does FR-008 (record every decision) agree with FR-003/FR-005 (skip decisions also recorded), with no contradiction about what gets persisted? [Consistency]

## Acceptance Criteria Quality

- [x] CHK013 Are success criteria measurable — prompt within 2 s (SC-001), response ≥60% (SC-002), <5% multi-prompt sessions (SC-003), zero crashes (SC-004)? [Measurability, Spec §SC-001..004]
- [x] CHK014 Can each gate branch be objectively verified in isolation via deterministic clock injection? [Measurability, plan Decision 8]

## Scenario Coverage

- [x] CHK015 Are primary (qualifying operation → prompt), alternate (dismiss/continue), and exception (API fail, stale activity) flows all specified? [Coverage, Spec §US1/AC + Edge Cases]
- [x] CHK016 Is the "back-to-back batch exports trigger only once" scenario addressed? [Coverage, Spec §Edge Cases]
- [x] CHK017 Are recovery paths specified for a process restart mid-gate and for DataStore write failure? [Coverage, Exception Flow]

## Edge Case Coverage

- [x] CHK018 Is the `lastPromptAtEpochMs == 0` (never prompted) case explicitly handled so the interval check does not misfire? [Edge Case]
- [x] CHK019 Are exact-boundary conditions specified (interval exactly elapsed, exactly the 5th launch, promptCount exactly at cap)? [Edge Case]
- [x] CHK020 Is the clock-drift scenario addressed (monotonic check; user clock changes can only delay, never force early)? [Edge Case, data-model.md §Validation]

## Non-Functional Requirements

- [x] CHK021 Is the main-thread constraint for the Play review API and the off-thread gate evaluation specified? [NFR, contracts/review-gate.md §1 Threading]
- [x] CHK022 Is the Play-policy constraint (never prompt ad-click users) reflected as a requirement, not just a code detail? [NFR, Spec §FR-009]
- [x] CHK023 Is the leak-safety requirement specified (WeakReference activity, bounded task waits)? [NFR, plan.md + contracts §3]

## Dependencies & Assumptions

- [x] CHK024 Are documented assumptions complete: Play-only distribution, on-device state, reuse of existing success-point hooks, quotas tunable via FR-008 data? [Assumptions, Spec §Assumptions]
- [x] CHK025 Is the dependency surface explicit (review-ktx, DataStore existing; installreferrer new in phase 2)? [Dependency, plan.md §Technical Context]
- [x] CHK026 Is the phase-2 deferral of FR-009 documented as a scope boundary so it is not mistaken for an omission? [Assumption, plan.md Decision 6]

## Notes

- All 26 items pass. The requirement set is complete, quantified, consistent, and measurable; the one phased requirement (FR-009) is explicitly scoped as phase 2.
- Constitution now ratified (v1.0.0) — governance principles I–V are enforceable for subsequent feature work.
