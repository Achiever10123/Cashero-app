package org.cashero.ai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FeedbackEngineTest {

    @Test
    fun allEffectsProduceBoundedNonEmptyWaveforms() {
        for (effect in FeedbackEffect.entries) {
            val pcm = FeedbackEngine.synthesizePcm(effect, FeedbackEngine.DEFAULT_SAMPLE_RATE)
            assertTrue("Expected non-empty waveform for $effect", pcm.isNotEmpty())

            var peak = 0
            for (sample in pcm) {
                val magnitude = abs(sample.toInt())
                assertTrue("Sample out of bounds for $effect: $sample", sample in Short.MIN_VALUE..Short.MAX_VALUE)
                if (magnitude > peak) peak = magnitude
            }
            assertTrue("Expected audible peak amplitude (>500) for $effect, got $peak", peak > 500)
        }
    }

    @Test
    fun waveformsFadeInAndOutWithoutHardClick() {
        for (effect in FeedbackEffect.entries) {
            val pcm = FeedbackEngine.synthesizePcm(effect, FeedbackEngine.DEFAULT_SAMPLE_RATE)
            assertTrue("Start sample too loud for $effect: ${pcm.first()}", abs(pcm.first().toInt()) < 500)
            assertTrue("End sample too loud for $effect: ${pcm.last()}", abs(pcm.last().toInt()) < 500)
        }
    }

    @Test
    fun segmentTimingMatchesExpectedDurationRoughly() {
        val sampleRate = FeedbackEngine.DEFAULT_SAMPLE_RATE
        for (effect in FeedbackEffect.entries) {
            val segments = FeedbackEngine.segmentsFor(effect)
            assertTrue("Expected at least one segment for $effect", segments.isNotEmpty())
            val expectedMs = segments.sumOf { it.durationMs + it.gapAfterMs }
            val pcm = FeedbackEngine.synthesizePcm(effect, sampleRate)
            val actualMs = (pcm.size * 1000.0) / sampleRate
            assertEquals("Duration mismatch for $effect", expectedMs.toDouble(), actualMs, 5.0)
        }
    }

    @Test
    fun invalidSampleRateReturnsEmptyArray() {
        assertTrue(FeedbackEngine.synthesizePcm(FeedbackEffect.TAP, 0).isEmpty())
        assertTrue(FeedbackEngine.synthesizePcm(FeedbackEffect.SUCCESS, -44100).isEmpty())
    }

    @Test
    fun milestoneChimeIsLongerThanTap() {
        val tap = FeedbackEngine.synthesizePcm(FeedbackEffect.TAP)
        val milestone = FeedbackEngine.synthesizePcm(FeedbackEffect.MILESTONE)
        assertTrue("Milestone chime should be longer than a tap", milestone.size > tap.size * 5)
    }

    @Test
    fun noOpControllerReportsDisabledAndDoesNotThrow() {
        assertFalse(NoOpFeedbackController.soundEnabled)
        assertFalse(NoOpFeedbackController.hapticEnabled)
        for (effect in FeedbackEffect.entries) {
            NoOpFeedbackController.play(effect, forceSound = true, forceHaptic = true)
        }
    }
}
