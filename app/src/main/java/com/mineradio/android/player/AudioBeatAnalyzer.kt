package com.mineradio.android.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class AudioBeatSnapshot(
    val energy: Float = 0f,
    val bass: Float = 0f,
    val pulse: Float = 0f,
    val active: Boolean = false,
)

/** Receives decoded PCM from Media3; no microphone/recording permission is required. */
object AudioBeatAnalyzer {
    @Volatile private var energy = 0f
    @Volatile private var bass = 0f
    @Volatile private var pulse = 0f
    @Volatile private var updatedAtNs = 0L

    internal fun update(nextEnergy: Float, nextBass: Float, onset: Float) {
        // Faster attack, slower release so the cover "breathes" with the track.
        val e = nextEnergy.coerceIn(0f, 1f)
        val b = nextBass.coerceIn(0f, 1f)
        energy += (e - energy) * if (e > energy) 0.55f else 0.18f
        bass += (b - bass) * if (b > bass) 0.62f else 0.20f
        pulse = max(pulse * 0.78f, onset.coerceIn(0f, 1.35f))
        // Continuous body pulse even without discrete onset.
        val body = (b * 0.85f + e * 0.35f).coerceIn(0f, 1.1f)
        if (body > pulse) pulse += (body - pulse) * 0.28f
        updatedAtNs = System.nanoTime()
    }

    fun snapshot(): AudioBeatSnapshot {
        val ageSeconds = ((System.nanoTime() - updatedAtNs).coerceAtLeast(0L) / 1_000_000_000f)
        val active = updatedAtNs != 0L && ageSeconds < 1.2f
        return AudioBeatSnapshot(
            energy = if (active) energy else 0f,
            bass = if (active) bass else 0f,
            pulse = if (active) (pulse - ageSeconds * 1.6f).coerceAtLeast(0f) else 0f,
            active = active,
        )
    }

    internal fun reset() {
        energy = 0f
        bass = 0f
        pulse = 0f
        updatedAtNs = 0L
    }

    /** Soft reset on flush/seek — keep last envelope so UI does not go flat for a beat. */
    internal fun softReset() {
        pulse *= 0.35f
        // Keep energy/bass and timestamp fresh enough to stay "active".
        updatedAtNs = System.nanoTime()
    }
}

@UnstableApi
internal class BeatAudioProcessor : BaseAudioProcessor() {
    private var lowPass = 0f
    private var averageBass = 0.04f
    private var averageEnergy = 0.05f
    private var lastOnsetNs = 0L
    private var hopAccumSamples = 0
    private var hopSumSquares = 0.0
    private var hopBassSum = 0.0
    private var hopPeak = 0f
    private var hopSize = 882 // ~20ms @ 44.1k mono-equivalent samples

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val rate = inputAudioFormat.sampleRate.takeIf { it > 0 } ?: 44_100
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        // ~20ms of interleaved PCM frames → hop frames for progressive beatmap.
        hopSize = max(128, ((rate * BeatFrameBuffer.DEFAULT_HOP_SEC).toInt()) * channels)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size <= 0) return
        val samples = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        var sumSquares = 0.0
        var bassSum = 0.0
        var peak = 0f
        var count = 0
        while (samples.remaining() >= 2) {
            val sample = samples.short / 32768f
            lowPass += (sample - lowPass) * 0.075f
            val a = abs(sample)
            val lb = abs(lowPass)
            sumSquares += sample * sample
            bassSum += lb
            if (a > peak) peak = a
            count++

            hopSumSquares += sample * sample
            hopBassSum += lb
            if (lb > hopPeak) hopPeak = lb
            hopAccumSamples++
            if (hopAccumSamples >= hopSize) {
                val hopRms = sqrt(hopSumSquares / hopAccumSamples).toFloat()
                val hopBass = (hopBassSum / hopAccumSamples).toFloat()
                // Feed progressive beatmap (no-op once offline map ready).
                BeatMapHub.pushLiveFrame(
                    rms = (hopRms * 3.4f).coerceIn(0f, 1f),
                    bass = (hopBass * 5.0f + hopPeak * 1.2f).coerceIn(0f, 1f),
                )
                hopAccumSamples = 0
                hopSumSquares = 0.0
                hopBassSum = 0.0
                hopPeak = 0f
            }
        }
        if (count > 0) {
            val rms = sqrt(sumSquares / count).toFloat()
            val bassLevel = (bassSum / count).toFloat()
            averageBass += (bassLevel - averageBass) * 0.04f
            averageEnergy += (rms - averageEnergy) * 0.04f
            val now = System.nanoTime()
            val bassRatio = bassLevel / averageBass.coerceAtLeast(0.006f)
            val energyRatio = rms / averageEnergy.coerceAtLeast(0.005f)
            // Lower thresholds so mid-tempo pop also kicks the stage.
            val onset = if (
                (bassRatio > 1.28f || energyRatio > 1.38f) &&
                bassLevel > 0.018f &&
                now - lastOnsetNs > 120_000_000L
            ) {
                lastOnsetNs = now
                val strength = max(bassRatio - 1f, energyRatio - 1f) * 0.95f + bassLevel * 2.2f
                strength.coerceIn(0.40f, 1.35f)
            } else {
                0f
            }
            // Stronger gains so values routinely sit in 0.2–0.9 while music plays.
            AudioBeatAnalyzer.update(
                nextEnergy = (rms * 4.2f + peak * 0.8f).coerceIn(0f, 1f),
                nextBass = (bassLevel * 6.5f + peak * 0.4f).coerceIn(0f, 1f),
                onset = onset,
            )
        }
        replaceOutputBuffer(size).apply {
            put(inputBuffer)
            flip()
        }
    }

    override fun onFlush() {
        lowPass = 0f
        // Keep adaptive floors partially so the next buffer still has context.
        averageBass = (averageBass * 0.6f + 0.04f * 0.4f).coerceAtLeast(0.02f)
        averageEnergy = (averageEnergy * 0.6f + 0.05f * 0.4f).coerceAtLeast(0.02f)
        lastOnsetNs = 0L
        hopAccumSamples = 0
        hopSumSquares = 0.0
        hopBassSum = 0.0
        hopPeak = 0f
        AudioBeatAnalyzer.softReset()
    }

    override fun onReset() {
        onFlush()
        averageBass = 0.04f
        averageEnergy = 0.05f
        AudioBeatAnalyzer.reset()
    }
}

@UnstableApi
internal class BeatRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        // Float output / offload paths can skip or reshape PCM before processors;
        // keep 16-bit software sink so BeatAudioProcessor always sees samples.
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(false)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(BeatAudioProcessor()))
            .build()
    }
}
