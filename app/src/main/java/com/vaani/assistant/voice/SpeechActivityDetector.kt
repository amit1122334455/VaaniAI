package com.vaani.assistant.voice

import kotlin.math.sqrt

/**
 * Lightweight zero-dependency spectral Voice Activity Detector (VAD).
 * Distinguishes human speech from steady fan/AC hum, bass thumps, and silent hiss
 * using adaptive noise floor + zero-crossing rate + high-pass energy differentiation.
 */
class SpeechActivityDetector(
    private val sampleRate: Int = 16000,
    private val initialNoiseFloor: Double = 0.010,
    private val hangoverFrames: Int = 4
) {
    private var noiseFloor = initialNoiseFloor
    private var noiseSamples = 0
    private var activeHangover = 0

    data class FrameDecision(
        val isSpeech: Boolean,
        val rms: Double,
        val speechScore: Double
    )

    fun reset() {
        noiseFloor = initialNoiseFloor
        noiseSamples = 0
        activeHangover = 0
    }

    fun analyze(samples: ShortArray, count: Int, elapsedMs: Long): FrameDecision {
        if (count <= 1) return FrameDecision(false, 0.0, 0.0)

        var sumSq = 0.0
        var diffSq = 0.0
        var zcrCount = 0
        var prev = samples[0]

        for (i in 0 until count) {
            val s = samples[i]
            val f = s / 32768.0
            sumSq += f * f
            val diff = (s - prev) / 32768.0
            diffSq += diff * diff
            if ((s >= 0 && prev < 0) || (s < 0 && prev >= 0)) zcrCount++
            prev = s
        }

        val rms = sqrt(sumSq / count)
        val hfRms = sqrt(diffSq / count) // roughly highlights speech formants vs low AC/bass hum
        val zcr = zcrCount.toDouble() / count

        // Learn ambient noise gently during first 200ms (or very quiet idle frames)
        if (elapsedMs < 200L && noiseSamples < 8) {
            noiseFloor = (noiseFloor * noiseSamples + rms) / (noiseSamples + 1)
            noiseSamples++
        } else if (rms < noiseFloor * 1.45 && activeHangover == 0) {
            noiseFloor = noiseFloor * 0.96 + rms * 0.04
        }

        val dynamicFloor = maxOf(0.022, noiseFloor * 2.15)
        // Human speech at 16kHz typically has ZCR between 0.02 and 0.34 and noticeable formant energy (hfRms/rms)
        val formantRatio = if (rms > 1e-5) hfRms / rms else 0.0
        val speechLikeSpectrum = (zcr in 0.015..0.42) && formantRatio > 0.16
        val loudnessScore = (rms / dynamicFloor).coerceIn(0.0, 3.0) / 3.0
        val isRawSpeech = rms > dynamicFloor && (speechLikeSpectrum || rms > dynamicFloor * 1.85)

        val speechNow = if (isRawSpeech) {
            activeHangover = hangoverFrames
            true
        } else if (activeHangover > 0) {
            activeHangover--
            true
        } else {
            false
        }

        val score = if (speechLikeSpectrum) loudnessScore else loudnessScore * 0.35
        return FrameDecision(isSpeech = speechNow, rms = rms, speechScore = score.coerceIn(0.0, 1.0))
    }
}
