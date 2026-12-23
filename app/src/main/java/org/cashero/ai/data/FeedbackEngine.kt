package org.cashero.ai.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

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
    val soundEnabled: Boolean
    val hapticEnabled: Boolean
    fun play(effect: FeedbackEffect, forceSound: Boolean = false, forceHaptic: Boolean = false)
}

object NoOpFeedbackController : FeedbackController {
    override val soundEnabled: Boolean = false
    override val hapticEnabled: Boolean = false
    override fun play(effect: FeedbackEffect, forceSound: Boolean, forceHaptic: Boolean) = Unit
}

data class ToneSegment(
    val startFreqHz: Double,
    val endFreqHz: Double,
    val durationMs: Int,
    val gain: Double = 0.30,
    val harmonicMix: Double = 0.18,
    val gapAfterMs: Int = 0,
)

/**
 * Procedural UI audio (Web Audio API style oscillator synthesis via AudioTrack PCM)
 * paired with native Android haptic waveforms. Requires zero external audio assets.
 */
class FeedbackEngine(
    context: Context,
    @Volatile override var soundEnabled: Boolean = true,
    @Volatile override var hapticEnabled: Boolean = true,
) : FeedbackController {

    private val appContext = context.applicationContext
    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "cashero-ui-audio").apply { isDaemon = true }
    }

    override fun play(effect: FeedbackEffect, forceSound: Boolean, forceHaptic: Boolean) {
        if (forceSound || soundEnabled) {
            playSound(effect)
        }
        if (forceHaptic || hapticEnabled) {
            playHaptic(effect)
        }
    }

    fun playSoundOnly(effect: FeedbackEffect) {
        playSound(effect)
    }

    fun playHapticOnly(effect: FeedbackEffect) {
        playHaptic(effect)
    }

    private val pcmCache = java.util.concurrent.ConcurrentHashMap<FeedbackEffect, ShortArray>()
    private val pendingTaps = java.util.concurrent.atomic.AtomicInteger(0)

    private fun playSound(effect: FeedbackEffect) {
        if (effect == FeedbackEffect.TAP) {
            // Avoid queuing multiple tap clicks during rapid PIN typing or fast tab switching.
            if (pendingTaps.get() >= 1) return
            pendingTaps.incrementAndGet()
        }
        audioExecutor.execute {
            try {
                runCatching {
                    val sampleRate = DEFAULT_SAMPLE_RATE
                    val pcm = pcmCache.getOrPut(effect) { synthesizePcm(effect, sampleRate) }
                    if (pcm.isEmpty()) return@runCatching
                    val byteCount = pcm.size * 2
                    val minBuf = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(byteCount)
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val format = AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(maxOf(minBuf, byteCount))
                        .build()
                    try {
                        track.write(pcm, 0, pcm.size)
                        track.play()
                        val sleepMs = ((pcm.size.toDouble() / sampleRate) * 1000.0).toLong() + 10L
                        Thread.sleep(sleepMs)
                    } finally {
                        runCatching { track.stop() }
                        runCatching { track.release() }
                    }
                }
            } finally {
                if (effect == FeedbackEffect.TAP) {
                    pendingTaps.decrementAndGet()
                }
            }
        }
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

    companion object {
        const val DEFAULT_SAMPLE_RATE = 44100

        fun segmentsFor(effect: FeedbackEffect): List<ToneSegment> = when (effect) {
            FeedbackEffect.TAP -> listOf(
                ToneSegment(startFreqHz = 660.0, endFreqHz = 520.0, durationMs = 28, gain = 0.22, harmonicMix = 0.08)
            )
            FeedbackEffect.TOGGLE_ON -> listOf(
                ToneSegment(startFreqHz = 520.0, endFreqHz = 780.0, durationMs = 62, gain = 0.26, harmonicMix = 0.14)
            )
            FeedbackEffect.TOGGLE_OFF -> listOf(
                ToneSegment(startFreqHz = 620.0, endFreqHz = 410.0, durationMs = 60, gain = 0.24, harmonicMix = 0.10)
            )
            FeedbackEffect.SUCCESS -> listOf(
                ToneSegment(startFreqHz = 523.25, endFreqHz = 523.25, durationMs = 65, gain = 0.25, harmonicMix = 0.18, gapAfterMs = 15),
                ToneSegment(startFreqHz = 659.25, endFreqHz = 659.25, durationMs = 65, gain = 0.25, harmonicMix = 0.18, gapAfterMs = 15),
                ToneSegment(startFreqHz = 783.99, endFreqHz = 783.99, durationMs = 135, gain = 0.28, harmonicMix = 0.22),
            )
            FeedbackEffect.MILESTONE -> listOf(
                ToneSegment(startFreqHz = 523.25, endFreqHz = 523.25, durationMs = 65, gain = 0.25, harmonicMix = 0.20, gapAfterMs = 12),
                ToneSegment(startFreqHz = 659.25, endFreqHz = 659.25, durationMs = 65, gain = 0.25, harmonicMix = 0.20, gapAfterMs = 12),
                ToneSegment(startFreqHz = 783.99, endFreqHz = 783.99, durationMs = 75, gain = 0.27, harmonicMix = 0.22, gapAfterMs = 12),
                ToneSegment(startFreqHz = 1046.50, endFreqHz = 1046.50, durationMs = 190, gain = 0.30, harmonicMix = 0.24),
            )
            FeedbackEffect.DELETE -> listOf(
                ToneSegment(startFreqHz = 250.0, endFreqHz = 135.0, durationMs = 95, gain = 0.26, harmonicMix = 0.12)
            )
            FeedbackEffect.ERROR -> listOf(
                ToneSegment(startFreqHz = 210.0, endFreqHz = 185.0, durationMs = 70, gain = 0.26, harmonicMix = 0.18, gapAfterMs = 35),
                ToneSegment(startFreqHz = 175.0, endFreqHz = 150.0, durationMs = 85, gain = 0.26, harmonicMix = 0.18),
            )
        }

        /**
         * Pure JVM PCM synthesis (16-bit mono) matching a Web Audio oscillator + gain envelope.
         */
        fun synthesizePcm(effect: FeedbackEffect, sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
            val segments = segmentsFor(effect)
            if (segments.isEmpty() || sampleRate <= 0) return ShortArray(0)

            val totalSamples = segments.sumOf { seg ->
                ((seg.durationMs + seg.gapAfterMs) * sampleRate) / 1000
            }
            val output = ShortArray(totalSamples)
            var cursor = 0
            val twoPi = 2.0 * PI

            for (seg in segments) {
                val toneSamples = ((seg.durationMs * sampleRate) / 1000).coerceAtLeast(1)
                val gapSamples = ((seg.gapAfterMs * sampleRate) / 1000).coerceAtLeast(0)
                val attackSamples = min((sampleRate * 0.005).toInt().coerceAtLeast(1), toneSamples / 3)
                val releaseSamples = min((sampleRate * 0.018).toInt().coerceAtLeast(1), toneSamples / 2)
                var phase = 0.0

                for (i in 0 until toneSamples) {
                    if (cursor + i >= totalSamples) break
                    val t = i.toDouble() / toneSamples.toDouble()
                    val freq = seg.startFreqHz + (seg.endFreqHz - seg.startFreqHz) * t
                    phase += twoPi * freq / sampleRate

                    val fundamental = sin(phase)
                    val harmonic = sin(phase * 2.0) * seg.harmonicMix
                    val raw = (fundamental + harmonic) / (1.0 + seg.harmonicMix)

                    val env = when {
                        i < attackSamples -> i.toDouble() / attackSamples.toDouble()
                        i > toneSamples - releaseSamples -> ((toneSamples - i).toDouble() / releaseSamples.toDouble()).coerceIn(0.0, 1.0)
                        else -> 1.0 - (0.18 * t)
                    }

                    val sample = (raw * env * seg.gain * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    output[cursor + i] = sample.toShort()
                }
                cursor += toneSamples + gapSamples
            }
            return output
        }
    }
}
