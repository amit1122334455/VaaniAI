package com.vaani.assistant.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.nio.FloatBuffer
import kotlin.math.sqrt

/**
 * Pure frame-chunking & context-window helper for Silero VAD v6 (512 samples @ 16 kHz, 64-sample context).
 */
class SileroFrameBuffer(
    private val windowSize: Int = WINDOW_SIZE,
    private val contextSize: Int = CONTEXT_SIZE
) {
    private val pending = FloatArray(windowSize)
    private var pendingLen = 0
    private val context = FloatArray(contextSize)

    /**
     * Feeds arbitrary-length 16 kHz PCM samples and invokes [onFrame576] for every complete 512-sample frame
     * prefixed with the rolling 64-sample left context.
     */
    fun feed(samples: ShortArray, count: Int, onFrame576: (FloatArray) -> Float): Float {
        var maxProb = 0f
        var sawFrame = false
        for (i in 0 until count) {
            pending[pendingLen++] = (samples[i] / 32768.0f).coerceIn(-1f, 1f)
            if (pendingLen == windowSize) {
                val frame576 = FloatArray(contextSize + windowSize)
                context.copyInto(frame576, 0, 0, contextSize)
                pending.copyInto(frame576, contextSize, 0, windowSize)
                val p = onFrame576(frame576)
                if (p > maxProb) maxProb = p
                sawFrame = true
                // Slide last 64 samples into rolling context
                pending.copyInto(context, 0, windowSize - contextSize, windowSize)
                pendingLen = 0
            }
        }
        return if (sawFrame) maxProb else -1f
    }

    fun reset() {
        pendingLen = 0
        context.fill(0f)
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val WINDOW_SIZE = 512
        const val CONTEXT_SIZE = 64
    }
}

/**
 * Real neural on-device Silero VAD (MIT, snakers4/silero-vad v6, 2.2 MB asset)
 * powered by Microsoft ONNX Runtime Android.
 * Automatically falls back to lightweight spectral [SpeechActivityDetector] if unavailable.
 */
class SileroVadEngine private constructor(
    private val env: OrtEnvironment?,
    private val session: OrtSession?,
    private val fallback: SpeechActivityDetector = SpeechActivityDetector(sampleRate = 16000)
) : AutoCloseable {

    private val frameBuffer = SileroFrameBuffer()
    private val state = FloatArray(2 * 1 * 128) // [2, 1, 128]
    private var lastProb = 0f
    private var hangover = 0
    val isNeuralActive: Boolean get() = session != null

    data class VadDecision(
        val isSpeech: Boolean,
        val probability: Float,
        val rms: Double,
        val usedNeural: Boolean
    )

    fun reset() {
        frameBuffer.reset()
        state.fill(0f)
        lastProb = 0f
        hangover = 0
        fallback.reset()
    }

    fun analyze(samples: ShortArray, count: Int, elapsedMs: Long, threshold: Float = 0.48f): VadDecision {
        if (count <= 0) return VadDecision(false, 0f, 0.0, isNeuralActive)
        var sumSq = 0.0
        for (i in 0 until count) {
            val f = samples[i] / 32768.0
            sumSq += f * f
        }
        val rms = sqrt(sumSq / count)

        val e = env
        val s = session
        if (e == null || s == null) {
            val fb = fallback.analyze(samples, count, elapsedMs)
            return VadDecision(fb.isSpeech, fb.speechScore.toFloat(), rms, usedNeural = false)
        }

        val maxProb = runCatching {
            frameBuffer.feed(samples, count) { frame576 -> runInference(e, s, frame576) }
        }.getOrElse {
            val fb = fallback.analyze(samples, count, elapsedMs)
            return VadDecision(fb.isSpeech, fb.speechScore.toFloat(), rms, usedNeural = false)
        }

        if (maxProb >= 0f) lastProb = maxProb
        val speechNow = if (lastProb >= threshold) {
            hangover = HANGOVER_CHUNKS
            true
        } else if (hangover > 0) {
            hangover--
            true
        } else {
            false
        }
        return VadDecision(speechNow, lastProb, rms, usedNeural = true)
    }

    private fun runInference(env: OrtEnvironment, session: OrtSession, frame576: FloatArray): Float {
        val inputTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(frame576),
            longArrayOf(1L, frame576.size.toLong())
        )
        val stateTensor = OnnxTensor.createTensor(
            env,
            FloatBuffer.wrap(state),
            longArrayOf(2L, 1L, 128L)
        )
        val srTensor = OnnxTensor.createTensor(env, SileroFrameBuffer.SAMPLE_RATE.toLong())

        return try {
            val inputs = mapOf(
                "input" to inputTensor,
                "state" to stateTensor,
                "sr" to srTensor
            )
            session.run(inputs).use { result ->
                @Suppress("UNCHECKED_CAST")
                val outProb = (result[0].value as Array<FloatArray>)[0][0]
                @Suppress("UNCHECKED_CAST")
                val outState = result[1].value as Array<Array<FloatArray>>
                var idx = 0
                for (a in 0 until 2) {
                    for (c in 0 until 128) {
                        state[idx++] = outState[a][0][c]
                    }
                }
                outProb.coerceIn(0f, 1f)
            }
        } finally {
            inputTensor.close()
            stateTensor.close()
            srTensor.close()
        }
    }

    override fun close() {
        runCatching { session?.close() }
    }

    companion object {
        private const val ASSET_PATH = "voice/silero_vad.onnx"
        private const val HANGOVER_CHUNKS = 5

        fun open(context: Context?): SileroVadEngine {
            if (context == null) return SileroVadEngine(null, null)
            return runCatching {
                val modelBytes = context.applicationContext.assets.open(ASSET_PATH).use { it.readBytes() }
                val env = OrtEnvironment.getEnvironment()
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(1)
                    setInterOpNumThreads(1)
                }
                val session = env.createSession(modelBytes, opts)
                SileroVadEngine(env, session)
            }.getOrElse {
                SileroVadEngine(null, null)
            }
        }
    }
}
