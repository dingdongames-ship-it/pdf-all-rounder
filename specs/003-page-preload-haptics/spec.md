# Feature Specification: Page Preload & Haptics

**Feature Branch**: `003-page-preload-haptics`

**Created**: 2026-08-06

**Status**: Draft

**Input**: User description: "N+2 PAGE PRELOAD & HAPTICS SWEEP — Extend look-ahead page pre-rendering in PDFReaderViewModel and PDFEditorViewModel from N±1 to N±2 on Dispatchers.IO, and add subtle haptic feedback triggers across signature creation, page reordering, and document split/merge UI flows."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Page turns are always instant (Priority: P1)

A user reads or edits a document, flipping forward and backward. Every page they land on is already there — no blank frame, no loading spinner, no flash — including the page two turns ahead in either direction. Turning a page is as immediate as turning a printed page.

**Why this priority**: This is the core of the reading experience. The application already prepares nearby pages in advance; this story makes that preparation correct and dependable in every navigation pattern, so the promise "instant page turns" holds everywhere.

**Independent Test**: Open a multi-page document, turn pages forward and backward 50 times → every turn displays the target page immediately with no blank or loading frame. Delivers the core value alone.

**Acceptance Scenarios**:

1. **Given** a multi-page document is open, **When** the user turns to the next page, **Then** the page appears immediately with no blank or loading state.
2. **Given** a multi-page document is open, **When** the user turns back two pages in quick succession, **Then** both pages appear immediately without a blank frame.
3. **Given** the user is on a page that has never been visited before, **When** they turn to it, **Then** it still appears without a blank frame.

---

### User Story 2 - Fast navigation stays smooth and safe (Priority: P1)

A user jumps across a long document — dragging a scroll bar, jumping to page 400 of a 600-page file, or searching and tapping a result. The target page appears promptly, the app never freezes or stutters, no memory warning appears, and nothing the user was doing before the jump is wasted or corrupted.

**Why this priority**: Long documents are where preloading can go wrong — runaway background work, unbounded memory, or stale renders fighting the current page. This story turns the feature from "works in demos" into "works on real files."

**Independent Test**: Open a 500+ page document and repeatedly jump between distant pages → the app stays interactive, the target page appears, and the app is never terminated by memory pressure. Testable independently of User Story 1.

**Acceptance Scenarios**:

1. **Given** a document with many pages, **When** the user jumps from page 1 to a page near the end, **Then** the target page appears promptly and the app remains fully interactive throughout.
2. **Given** the user has jumped far from the previous position, **When** they view the target page, **Then** no preparation work from the old position is still running or interfering.
3. **Given** a very long document, **When** the user reads through it in full, **Then** the app's memory use stays bounded and the app is never terminated for using too much memory.

---

### User Story 3 - Completed actions give a subtle, distinct tap (Priority: P2)

When a user saves a signature, moves a page, completes a merge, or completes a split, they feel a small, distinct confirmation — a light tick, not a buzz. The feedback tells them the action succeeded without demanding attention. A failed operation never feels like a success.

**Why this priority**: Haptic confirmation is the tactile equivalent of a success toast, and it is currently missing on exactly the completion moments that matter. It makes document operations feel deliberate and trustworthy.

**Independent Test**: Complete a merge, a split, a page move, and a signature save → each produces a light, distinct tactile confirmation on a haptic-capable device. Testable independently of the preload stories.

**Acceptance Scenarios**:

1. **Given** a user is creating a signature, **When** the signature is saved, **Then** a light tactile confirmation is felt.
2. **Given** a user is reorganizing pages, **When** a page move succeeds, **Then** a light tactile confirmation is felt.
3. **Given** a user is merging or splitting documents, **When** the operation completes successfully, **Then** a light tactile confirmation is felt.
4. **Given** a merge, split, or save fails, **When** the operation ends, **Then** no success-style tactile confirmation is felt and the failure is shown visually.

---

### User Story 4 - Feedback never gets in the way (Priority: P3)

Haptic feedback follows the device's settings, never fires repeatedly during a continuous gesture, and never delays or blocks the action it accompanies. A user with haptics disabled, or on a device without haptic hardware, experiences the exact same app with simply no vibrations.

**Why this priority**: Feedback that annoys is worse than none. This story guarantees the polish stays polite across devices and settings.

**Independent Test**: Disable system haptics, then perform all four actions → zero vibrations and all actions complete normally. On a device without haptic hardware → no crash, no feedback. Testable independently.

**Acceptance Scenarios**:

1. **Given** system haptics are disabled on the device, **When** the user performs any supported action, **Then** no vibration occurs and the action completes normally.
2. **Given** the device has no haptic hardware, **When** the user performs any supported action, **Then** no vibration occurs, no error appears, and the action completes normally.
3. **Given** a user is dragging or holding a continuous gesture, **When** the gesture is in progress, **Then** no confirmation vibration fires; at most one fires when the gesture commits.

---

### Edge Cases

- The user flips through many pages rapidly: no duplicate preparation piles up and stale preparation from earlier positions is abandoned.
- The user jumps to a page that is currently being prepared: the target page is prioritized and appears without waiting for other preparation.
- The document is very long (500+ pages): memory use stays bounded regardless of how far the user travels.
- The user changes zoom while pages are being prepared: the displayed page is correct and preparation does not corrupt or crash.
- The same page is prepared by overlapping background work: only one result is kept and no memory is leaked.
- The user backgrounds or closes the app while preparation is running: preparation stops cleanly with no crash or leak.
- A merge or split fails midway: no success feedback; the failure is clearly communicated.
- The user double-taps save or move: at most one confirmation per committed action.
- Devices with haptics disabled or missing hardware: feedback silently no-ops; the feature never degrades the action itself.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST prepare pages up to two positions ahead of and behind the current position so that turning to any of them displays immediately without a blank or loading state.
- **FR-002**: System MUST keep the prepared set current as the user moves: pages that leave the near range are released, and pages newly in range are prepared.
- **FR-003**: When the user navigates across many pages at once, System MUST abandon preparation of pages no longer near the new position and MUST prioritize the new target page.
- **FR-004**: Page preparation MUST NOT block, freeze, or degrade the page the user is currently viewing or interacting with.
- **FR-005**: System MUST bound the memory used by prepared pages regardless of document length, so long documents cannot cause the app to be terminated for excessive memory use.
- **FR-006**: System MUST NOT prepare the same page twice at the same position, MUST keep overlapping preparation safe (no corruption, no leaked resources), and MUST NOT run competing preparation for the same purpose.
- **FR-007**: Saving a signature MUST produce a subtle tactile confirmation.
- **FR-008**: A successful page move MUST produce a subtle tactile confirmation.
- **FR-009**: A completed document merge MUST produce a subtle tactile confirmation.
- **FR-010**: A completed document split MUST produce a subtle tactile confirmation.
- **FR-011**: Failed operations MUST NOT produce success-style tactile confirmation; failures MUST be communicated visually instead.
- **FR-012**: Tactile feedback MUST respect the device's system haptics setting (silent/vibration-off means no vibration) and MUST NOT fire repeatedly during continuous gestures — at most one confirmation per committed action.
- **FR-013**: Distinct action types MUST use distinct feedback, with confirmations subtle and short rather than heavy; confirmation feedback MUST be distinguishable from selection or press feedback.
- **FR-014**: System MUST NOT crash or misbehave on devices without haptic hardware or with haptics disabled — feedback silently no-ops.

### Key Entities *(include if feature involves data)*

- **Page**: A single document page; its prepared (displayable) state and its proximity to the user's current position determine whether it is shown instantly or prepared on demand.
- **Prepared-Page Store**: The bounded set of pages currently kept ready; capacity is fixed regardless of document length, and entries are released as pages leave the near range.
- **User Action**: A committed operation (signature save, page move, merge, split) that may carry a tactile confirmation.
- **Tactile Feedback Event**: A one-shot, subtle vibration emitted on action completion, respecting the device's settings.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In a 50-page-turn reading test, 100% of page turns display the target page with no blank or loading frame.
- **SC-002**: Jumping from page 1 to the final page of a 500-page document completes with no freeze, and the app remains interactive throughout the jump.
- **SC-003**: Reading through a 500-page document end to end causes 0 app terminations or crashes from memory pressure.
- **SC-004**: On a haptic-capable device, 100% of signature saves, page moves, merges, and splits produce a tactile confirmation, and 0% of failed operations produce a success-style confirmation.
- **SC-005**: With system haptics disabled, 0 vibration events occur while all actions still complete normally.
- **SC-006**: In a usability pass of 5 users, no user describes the confirmation feedback as annoying or excessive.
- **SC-007**: Navigating the same document shows no regression in interaction responsiveness compared with the state before this feature (no new jank during scroll, pinch, or page turns).

## Assumptions

- "Prepared" means the page is fully displayable before the user turns to it; preparation happens in the background and never blocks the current view.
- Both the reading view and the editing view receive the same preload behavior.
- The near range is two pages in each direction from the current position; pages outside that range are not kept prepared.
- The prepared set is bounded by a fixed cap regardless of document length (a cap that does not scale with the number of pages).
- Tactile feedback accompanies the completion of an action and never delays or blocks it; there is no separate in-app toggle — the device's system haptics setting governs it.
- Feedback is a light, short confirmation by default; distinct actions may differ slightly in feel, but all confirmations remain subtle.
- This feature is a hardening pass over behavior that already exists: pages are already prepared two positions out in both directions, and some tactile feedback already fires on a few buttons. The remaining scope is correctness of that behavior (no duplicate or competing preparation, bounded and safe memory, clean abandonment on fast navigation) and feedback quality (completion-time confirmations with distinct, subtle feel). The plan phase will enumerate the exact gaps.

## Dependencies

- The document viewer and editor already expose the current position and page count to the preparation logic; no new capability outside the app is required.
- Signature creation, page management, and merge/split flows already exist as user-visible surfaces; this feature adds confirmation feedback to their successful completions.
