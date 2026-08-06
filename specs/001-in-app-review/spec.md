# Feature Specification: In-App Review

**Feature Branch**: `001-in-app-review`

**Created**: 2026-08-06

**Status**: Draft

**Input**: User description: "Prompt satisfied users to rate and review PDF All Rounder on Google Play at natural, high-value moments — after completing a document conversion, merge, split, or export — without interrupting their workflow, spamming repeated prompts, or showing prompts during onboarding or active editing."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Complete an operation, get invited to review (Priority: P1)

A user finishes a satisfying, high-value action — exporting a PDF, converting an image or text file to PDF, or merging/splitting documents. Shortly after the action completes, the app gently offers a Google Play in-app review prompt. The user can rate immediately, dismiss it, or simply continue working; the app never blocks or hijacks their flow.

**Why this priority**: This is the entire purpose of the feature — converting post-success satisfaction into Play Store ratings. Without this story there is no feature.

**Independent Test**: Complete one qualifying operation (e.g., export a PDF) → the review prompt appears as a non-blocking bottom-sheet style dialog within moments. Dismissing it leaves the app fully usable. This story alone delivers the core value and can ship first.

**Acceptance Scenarios**:

1. **Given** the user has just successfully completed a qualifying operation, **When** the operation finishes, **Then** a review prompt is offered without blocking the UI.
2. **Given** the review prompt is visible, **When** the user taps outside it or presses back, **Then** the prompt closes and the user continues exactly where they were.
3. **Given** the review prompt is visible, **When** the user taps a star rating, **Then** the app hands off to the Google Play review flow and the prompt is never shown again in this install.

---

### User Story 2 - No prompt fatigue (Priority: P2)

The app aggressively limits how often prompts appear: at most once per app session, never again for a user who has already rated or actively dismissed, and at most a handful of times over the app's lifetime, mirroring Google's own API frequency limits.

**Why this priority**: A prompt that annoys users destroys the trust the feature is meant to capture. This story is what makes the feature safe to ship at all.

**Independent Test**: Dismiss or rate the prompt, then repeatedly trigger qualifying operations across multiple sessions — no further prompt appears (subject to the app-level lifetime quota). Testable without any of the other stories.

**Acceptance Scenarios**:

1. **Given** the user has rated or dismissed a prompt, **When** they complete further qualifying operations, **Then** no new prompt is offered (lifetime quota enforced).
2. **Given** a user has already seen a prompt in the current session, **When** another qualifying operation completes, **Then** no second prompt appears in that session.
3. **Given** a user has never rated or dismissed, **When** they reach the lifetime prompt cap, **Then** subsequent qualifying operations complete without a prompt.

---

### User Story 3 - Never interrupt sensitive moments (Priority: P3)

Prompts are suppressed while the user is inside an edit/annotation flow, during first-run onboarding, and whenever the app cannot safely show a Play Store review (offline, not installed from Play, or originated from an ad click per Google policy).

**Why this priority**: Shows the app respects user focus and platform policy; without it the feature would feel invasive and could violate Play policy.

**Independent Test**: Begin annotating a document or go through onboarding, and trigger a would-be qualifying event — no prompt appears. The prompt only appears at safe, foreground moments.

**Acceptance Scenarios**:

1. **Given** the user is mid-annotation or mid-edit, **When** a qualifying operation would otherwise complete, **Then** the prompt is deferred or suppressed, never layered over the editor.
2. **Given** the user is in first-run onboarding, **When** any operation completes, **Then** no prompt is offered.
3. **Given** the review API reports it is unavailable (offline, non-Play install, ad-click-originated session), **When** a qualifying operation completes, **Then** the flow silently skips with no error, toast, or crash.

---

### Edge Cases

- Qualifying operations complete back-to-back (e.g., batch export of 10 files): only the first triggers a prompt attempt; the session quota suppresses the rest.
- User backgrounds the app at the exact moment the prompt would appear: the attempt is skipped or deferred; no prompt is shown over a stale activity.
- Review API throws or returns an error (e.g., Play services missing, debug build): caught silently, logged locally, never surfaced to the user.
- App updated or re-installed: the local gate state (already-rated flag) is preserved across upgrades so a loyal user is not re-prompted; a fresh install starts with a clean gate.
- User completes an operation but immediately triggers another action: the prompt never interrupts an in-flight gesture or navigation.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST offer an in-app review prompt after a user successfully completes a qualifying operation (export, convert, merge, or split).
- **FR-002**: The prompt MUST be non-blocking and dismissible without leaving or closing the current screen.
- **FR-003**: System MUST show at most one review prompt per app session.
- **FR-004**: System MUST NOT offer a review prompt to a user who has already rated or reviewed in this install (persisted across app updates).
- **FR-005**: System MUST enforce a lifetime prompt cap (configurable, default 3 attempts) and a minimum interval between attempts (configurable, default 90 days), mirroring Google's own frequency limits.
- **FR-006**: System MUST suppress prompts during first-run onboarding and while an edit/annotation flow is active.
- **FR-007**: System MUST handle review-API unavailability gracefully — no crash, no error message, silent skip.
- **FR-008**: System MUST record, locally, each prompt attempt and its outcome (shown / rated / dismissed / skipped) for later analysis.
- **FR-009**: System MUST NOT prompt users who originated from an ad click, per Google Play policy.

### Key Entities *(include if feature involves data)*

- **ReviewGateState**: Local, per-install record of gate eligibility — last prompt timestamp, attempt counter, already-rated flag, session prompt flag. Stored with the app's existing local preference store (DataStore).
- **QualifyingOperation**: An app-level event (export, convert, merge, split) that, when completed successfully, unlocks the review gate for evaluation.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A review prompt appears within 2 seconds of a qualifying operation completing, with no measurable jank on mid-range devices (perf lint + manual timing on a reference device).
- **SC-002**: At least 60% of users who see a prompt respond to it (rate or dismiss) within 30 seconds — measurable via locally recorded gate outcomes.
- **SC-003**: Fewer than 5% of sessions containing a qualifying operation show more than one prompt.
- **SC-004**: Zero crashes or ANRs attributable to the review flow during the 14-day closed test period (Android Vitals dashboard).
- **SC-005**: Play Store star rating improves versus the pre-launch baseline within 90 days of the first version that includes this feature.

## Assumptions

- The app is distributed exclusively through Google Play, so the Play In-App Review API is always the mechanism used; the app's minSdk already satisfies the API's platform floor.
- No server backend is involved: all gate state is stored on-device in the existing local preference store.
- Existing success-point hooks (conversion/merge/split/export completion) are reused as the qualifying-operation triggers; no new user-facing screens are required.
- Ad-click-originated launches are identifiable via the standard Play Store referrer signal; if not available in a session, the conservative default is to skip the first-session prompt.
- The default quotas (1/session, 3/lifetime, 90-day interval) are safe starting points and will be tuned with the data collected under FR-008.
