# Contract: HapticConfirmation

**Feature**: [spec.md](../spec.md) | **Plan**: [plan.md](../plan.md) | **Date**: 2026-08-07

Internal contract for completion-time tactile confirmation in the Compose UI layer. Implemented by a small `HapticConfirmation` helper (e.g. an extension on `HapticFeedback`) and used by `SignatureScreen`, `PageManagerScreen`, and `MergeSplitScreen` (FR-007…FR-014).

## Scope

Caller: the three screens' completion paths · Callee: `emitOnSuccess(action)` · Feedback: `LocalHapticFeedback` + `HapticFeedbackType.TextHandleMove`

## Contract

```text
emitOnSuccess(action)                     // action: SIGNATURE_SAVE | PAGE_MOVE | MERGE_DONE | SPLIT_DONE
  precondition: the operation committed successfully   (FR-011)
  perform: haptic.performHapticFeedback(TextHandleMove)  // light tick (FR-013)
  postcondition: at most one emission per committed action (FR-012)

Call-site rules:
  - SignatureScreen: emit AFTER saveSignatureToCache returns non-null; never on null   (FR-007/011)
  - PageManagerScreen: emit only when a valid selection existed and the move executed   (FR-008/012)
  - MergeSplitScreen: emit from a completion-keyed LaunchedEffect (isMerging/isSplitting
    flipping to false with success), NOT from the button onClick                        (FR-009/010/011)
  - Press-time LongPress feedback is removed from these four buttons                     (FR-013)
```

## Invariants

| # | Invariant | Source |
|---|---|---|
| H1 | Confirmation emitted only on success | FR-011 |
| H2 | Exactly one emission per committed action (buttons' `enabled` guards re-entry) | FR-012 |
| H3 | Feedback is a light short tick (`TextHandleMove`), distinct from press feedback | FR-013 |
| H4 | System haptics setting is honored; no hardware → silent no-op (delegated to `LocalHapticFeedback`) | FR-012, FR-014 |
| H5 | Confirmation never delays or blocks the action it accompanies | Assumptions |
| H6 | Failed operations communicate failure visually (existing snackbar/error UI), never via haptics | FR-011 |

## Failure semantics

- No haptic hardware or haptics disabled: `LocalHapticFeedback` no-ops — no crash, no feedback (FR-014).
- Action fails after a haptic was already emitted (edge): at most one tick occurred at press of the committed attempt; the failure is shown visually; no success tick on the failure path (FR-011).
- Double-tap on save/move: the `enabled` conditions on the buttons plus the success-branch gating collapse the second tap to no-op — no second emission (FR-012).

## Out of scope

- Existing press-time `LongPress` on **other** buttons (e.g. signature **Clear**) — not part of the spec's completion set; left unchanged.
- Vibration patterns, sounds, or any non-haptic feedback.
