package org.cashero.ai.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackEngineTest {

    @Test
    fun noOpControllerReportsHapticsDisabledAndDoesNotThrow() {
        assertFalse(NoOpFeedbackController.hapticEnabled)
        for (effect in FeedbackEffect.entries) {
            NoOpFeedbackController.play(effect, forceHaptic = true)
        }
    }

    @Test
    fun feedbackEffectsContainExpectedCoreActions() {
        val names = FeedbackEffect.entries.map { it.name }.toSet()
        assertTrue(names.contains("TAP"))
        assertTrue(names.contains("SUCCESS"))
        assertTrue(names.contains("ERROR"))
        assertTrue(names.contains("DELETE"))
    }
}
