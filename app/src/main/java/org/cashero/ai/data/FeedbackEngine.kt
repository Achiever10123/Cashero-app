package org.cashero.ai.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class FeedbackEffect {
    TAP,
    TOGGLE_ON,
    TOGGLE_OFF,
    SUCCESS,
    MILESTONE,
    DELETE,
    ERROR,
}

interface FeedbackController {
    val hapticEnabled: Boolean
    fun play(effect: FeedbackEffect, forceHaptic: Boolean = false)
}

object NoOpFeedbackController : FeedbackController {
    override val hapticEnabled: Boolean = false
    override fun play(effect: FeedbackEffect, forceHaptic: Boolean) = Unit
}

/**
 * Haptic-only feedback controller using native Android vibration waveforms.
 * Audio UI effects have been removed intentionally for a quieter, faster experience.
 */
class FeedbackEngine(
    context: Context,
    @Volatile override var hapticEnabled: Boolean = true,
) : FeedbackController {

    private val appContext = context.applicationContext

    override fun play(effect: FeedbackEffect, forceHaptic: Boolean) {
        if (forceHaptic || hapticEnabled) {
            playHaptic(effect)
        }
    }

    fun playHapticOnly(effect: FeedbackEffect) {
        playHaptic(effect)
    }

    @Suppress("DEPRECATION")
    private fun playHaptic(effect: FeedbackEffect) {
        runCatching {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator ?: return
            } else {
                appContext.getSystemService(Vibrator::class.java) ?: return
            }
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                when (effect) {
                    FeedbackEffect.TAP -> vibrator.vibrate(
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    )
                    FeedbackEffect.TOGGLE_ON,
                    FeedbackEffect.TOGGLE_OFF -> vibrator.vibrate(
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    )
                    FeedbackEffect.SUCCESS -> vibrator.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0, 18, 45, 28), intArrayOf(0, 120, 0, 175), -1)
                    )
                    FeedbackEffect.MILESTONE -> vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 22, 38, 28, 38, 46),
                            intArrayOf(0, 140, 0, 180, 0, 230),
                            -1
                        )
                    )
                    FeedbackEffect.DELETE -> vibrator.vibrate(
                        VibrationEffect.createOneShot(32L, 150)
                    )
                    FeedbackEffect.ERROR -> vibrator.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0, 40, 50, 40), intArrayOf(0, 200, 0, 160), -1)
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (timings, amplitudes) = when (effect) {
                    FeedbackEffect.TAP -> longArrayOf(0, 12) to intArrayOf(0, 90)
                    FeedbackEffect.TOGGLE_ON,
                    FeedbackEffect.TOGGLE_OFF -> longArrayOf(0, 18) to intArrayOf(0, 130)
                    FeedbackEffect.SUCCESS -> longArrayOf(0, 18, 45, 28) to intArrayOf(0, 120, 0, 175)
                    FeedbackEffect.MILESTONE -> longArrayOf(0, 22, 38, 28, 38, 46) to intArrayOf(0, 140, 0, 180, 0, 230)
                    FeedbackEffect.DELETE -> longArrayOf(0, 32) to intArrayOf(0, 150)
                    FeedbackEffect.ERROR -> longArrayOf(0, 40, 50, 40) to intArrayOf(0, 200, 0, 160)
                }
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                val ms = when (effect) {
                    FeedbackEffect.TAP -> 12L
                    FeedbackEffect.TOGGLE_ON, FeedbackEffect.TOGGLE_OFF -> 18L
                    FeedbackEffect.SUCCESS -> 32L
                    FeedbackEffect.MILESTONE -> 65L
                    FeedbackEffect.DELETE -> 30L
                    FeedbackEffect.ERROR -> 85L
                }
                vibrator.vibrate(ms)
            }
        }
    }
}
