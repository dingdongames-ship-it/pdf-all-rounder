package com.pdfallrounder.app.presentation.haptics

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

private class FakeHapticFeedback : HapticFeedback {
    val calls = mutableListOf<HapticFeedbackType>()
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        calls.add(hapticFeedbackType)
    }
}

class HapticConfirmationTest {

    @Test
    fun `no tick on failure`() {
        val fake = FakeHapticFeedback()
        val confirmation = HapticConfirmation(fake)

        confirmation.emitOnSuccess(false)

        assertEquals(0, fake.calls.size)
    }

    @Test
    fun `one light tick on success`() {
        val fake = FakeHapticFeedback()
        val confirmation = HapticConfirmation(fake)

        confirmation.emitOnSuccess(true)

        assertEquals(listOf(HapticFeedbackType.TextHandleMove), fake.calls)
    }

    @Test
    fun `at most one emission per action on repeat calls`() {
        val fake = FakeHapticFeedback()
        val confirmation = HapticConfirmation(fake)

        confirmation.emitOnSuccess(true)
        confirmation.emitOnSuccess(true) // double-tap collapses to no-op

        assertEquals(1, fake.calls.size)
    }

    @Test
    fun `begin re-arms for the next action`() {
        val fake = FakeHapticFeedback()
        val confirmation = HapticConfirmation(fake)

        confirmation.emitOnSuccess(true)
        confirmation.begin()
        confirmation.emitOnSuccess(true)

        assertEquals(2, fake.calls.size)
    }

    @Test
    fun `custom feedback type is honored`() {
        val fake = FakeHapticFeedback()
        val confirmation = HapticConfirmation(fake, HapticFeedbackType.LongPress)

        confirmation.emitOnSuccess(true)

        assertEquals(listOf(HapticFeedbackType.LongPress), fake.calls)
    }
}
