package com.pdfallrounder.app.presentation.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Completion-time tactile confirmation (spec 003 — haptics contract).
 *
 * Emits at most one light tick per committed action, and only when the
 * operation succeeded. Gating lives here so the three call sites (signature
 * save, page move, merge/split) share identical, unit-testable behavior:
 *
 *  - **H1** — confirmation is emitted only on success ([emitOnSuccess] takes
 *    the success flag; the caller passes the operation result).
 *  - **H2** — exactly one emission per committed action ([begin] re-arms it;
 *    repeat calls inside the same action are no-ops).
 *  - **H3** — [TextHandleMove] is a light short tick, distinct from the heavy
 *    press-time `LongPress` feedback.
 *  - **H4** — the system haptics setting and hardware absence are honored
 *    automatically by the underlying [HapticFeedback] no-op behavior.
 *  - **H5** — emitting never blocks or delays the action it accompanies.
 */
class HapticConfirmation(
    private val haptic: HapticFeedback,
    private val feedbackType: HapticFeedbackType = HapticFeedbackType.TextHandleMove,
) {
    private var emitted = false

    /** Begin a new action — allows exactly one confirmation tick on success. */
    fun begin() {
        emitted = false
    }

    /**
     * Emit the confirmation tick once, and only on success. Subsequent calls
     * (double-tap, repeated state updates) collapse to no-ops.
     */
    fun emitOnSuccess(success: Boolean) {
        if (!success || emitted) return
        emitted = true
        haptic.performHapticFeedback(feedbackType)
    }
}
