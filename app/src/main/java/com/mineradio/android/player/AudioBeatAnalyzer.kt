package com.mineradio.android.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/** Owned and reused by one rendering consumer. */
internal class BeatSnapshot {
    var pulse = 0f
    var bass = 0f
    var energy = 0f
    var active = false

    fun clear() {
        pulse = 0f
        bass = 0f
        energy = 0f
        active = false
    }
}

/**
 * One Media3 playback thread writes PCM windows. The main thread only controls the
 * requested generation and reads completed windows in media time, never decoder time.
 */
internal class AudioBeatAnalyzer {
    companion object {
        val shared = AudioBeatAnalyzer()
        private const val CAPACITY = 256
        private const val MASK = CAPACITY - 1
        private const val ATTACK_US = 25_000L
        private const val RELEASE_US = 185_000L
        private const val REFRACTORY_US = 130_000L
        private const val GAP_US = 2_000L
    }

    // 256 * (8 + 3 * 4) = 5,120 bytes. No buffer references or per-window objects.
    private val times = LongArray(CAPACITY)
    private val pulses = FloatArray(CAPACITY)
    private val bassLevels = FloatArray(CAPACITY)
    private val energies = FloatArray(CAPACITY)
    private var head = 0
    private var count = 0

    // Odd request = enabled. Only the main thread changes this token. An in-flight
    // callback can finish publishing its old generation but readers will reject it.
    @Volatile internal var request = 0L
        private set
    private var writerRequest = 0L
    @Volatile private var version = 0L // odd during a ring write or a reset

    private var rate = 0
    private var channels = 0
    private var windowFrames = 0
    private var alpha = 0f
    private var originUs = C.TIME_UNSET
    private var frames = 0L
    private var inWindow = 0
    private var lowByte = -1
    private var channel = 0
    private var monoSum = 0f
    private var filtered = 0f
    private var fullPower = 0.0
    private var lowPower = 0.0
    private var previousBass = 0f
    private var baseline = 0f
    private var bass = 0f
    private var energy = 0f
    private var onsetUs = C.TIME_UNSET
    private var strength = 0f

    fun setAnalysisEnabled(enabled: Boolean) {
        if (enabled != (request and 1L != 0L)) request++
    }

    /** Immediate main-thread invalidation, including seeks from a MediaController. */
    fun invalidate() {
        request += 2L
    }

    @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
    internal fun configure(encoding: Int, sampleRate: Int, channelCount: Int) {
        rate = if (encoding == C.ENCODING_PCM_16BIT && sampleRate in 1_000..768_000 &&
            channelCount in 1..32
        ) sampleRate else 0
        channels = channelCount
        windowFrames = (rate + 40) / 80 // 12.5 ms, independent of packet boundaries
        alpha = if (rate == 0) 0f else (1.0 - exp(-2.0 * PI * 150.0 / rate)).toFloat()
        flush()
    }

    /** Playback thread only. Keep the configured format across a flush. */
    internal fun flush() {
        version++
        head = 0
        count = 0
        writerRequest = request
        version++
        originUs = C.TIME_UNSET
        frames = 0
        inWindow = 0
        lowByte = -1
        channel = 0
        monoSum = 0f
        filtered = 0f
        fullPower = 0.0
        lowPower = 0.0
        previousBass = 0f
        baseline = 0f
        bass = 0f
        energy = 0f
        onsetUs = C.TIME_UNSET
        strength = 0f
    }

    internal fun reset() {
        rate = 0
        flush()
    }

    /** Absolute little-endian reads leave position, limit and byte order untouched. */
    internal fun consume(
        buffer: ByteBuffer,
        start: Int,
        end: Int,
        packetUs: Long,
        priorBytes: Int,
        token: Long = request,
    ) {
        if (token != request) return
        if (rate == 0 || token and 1L == 0L || end <= start || packetUs == C.TIME_UNSET) return
        val frameBytes = channels * 2
        val firstUs = packetUs + (priorBytes / frameBytes) * 1_000_000L / rate
        var i = start
        if (writerRequest != token || originUs == C.TIME_UNSET ||
            abs(firstUs - (originUs + frames * 1_000_000L / rate)) > GAP_US
        ) {
            flush()
            if (writerRequest != token) return
            // Re-enabling in the middle of a retried frame must not swap channels.
            val partial = priorBytes % frameBytes
            if (partial != 0) {
                i += frameBytes - partial
                if (i >= end) return
            }
            originUs = firstUs + if (partial == 0) 0L else 1_000_000L / rate
        }

        while (i < end) {
            if (lowByte < 0) {
                lowByte = buffer.get(i++).toInt() and 255
                if (i == end) return
            }
            val sample = ((buffer.get(i++).toInt() shl 8) or lowByte) * (1f / 32768f)
            lowByte = -1
            fullPower += sample * sample
            monoSum += sample
            if (++channel < channels) continue
            filtered += alpha * (monoSum / channels - filtered)
            lowPower += filtered * filtered
            monoSum = 0f
            channel = 0
            frames++
            if (++inWindow == windowFrames) {
                if (request != token) return
                finishWindow(originUs + frames * 1_000_000L / rate)
            }
        }
    }

    private fun finishWindow(timeUs: Long) {
        val rms = sqrt(fullPower / (windowFrames * channels)).toFloat()
        val low = sqrt(lowPower / windowFrames).toFloat()
        fullPower = 0.0
        lowPower = 0.0
        inWindow = 0

        val audible = rms > 0.004f
        val rise = low - previousBass - baseline * 0.18f
        val startUs = timeUs - windowFrames * 1_000_000L / rate
        if (audible && low > max(0.018f, baseline * 1.25f) && rise > 0.012f &&
            (onsetUs == C.TIME_UNSET || startUs - onsetUs >= REFRACTORY_US)
        ) {
            onsetUs = startUs
            strength = (rise / (baseline + 0.095f)).coerceIn(0.25f, 1f)
        }
        previousBass = low
        baseline += (low - baseline) * 0.045f
        val targetBass = if (audible) (low * 3.5f).coerceAtMost(1f) else 0f
        val targetEnergy = if (audible) (rms * 2.8f).coerceAtMost(1f) else 0f
        bass += (targetBass - bass) * if (targetBass > bass) 0.65f else 0.32f
        energy += (targetEnergy - energy) * if (targetEnergy > energy) 0.6f else 0.32f
        if (bass < 0.001f) bass = 0f
        if (energy < 0.001f) energy = 0f

        val age = timeUs - onsetUs
        val phase = when {
            onsetUs == C.TIME_UNSET || age >= ATTACK_US + RELEASE_US -> 0f
            age < ATTACK_US -> age.toFloat() / ATTACK_US
            else -> 1f - (age - ATTACK_US).toFloat() / RELEASE_US
        }
        version++
        times[head] = timeUs
        pulses[head] = strength * phase * phase * (3f - 2f * phase)
        bassLevels[head] = bass
        energies[head] = energy
        head = (head + 1) and MASK
        if (count < CAPACITY) count++
        version++
    }

    /** Read a consistent pair of slots. Never wait for the writer or extrapolate future beats. */
    fun sampleInto(playbackPositionUs: Long, out: BeatSnapshot) {
        out.clear()
        val token = request
        if (token and 1L == 0L) return
        var attempts = 0
        while (attempts++ < 3) {
            val before = version
            if (before and 1L != 0L) continue
            val size = count
            if (size == 0 || token != writerRequest) return
            val oldest = (head - size) and MASK
            if (playbackPositionUs < times[oldest]) return
            var lo = 0
            var hi = size
            while (hi - lo > 1) {
                val mid = (lo + hi) ushr 1
                if (times[(oldest + mid) and MASK] <= playbackPositionUs) lo = mid else hi = mid
            }
            val a = (oldest + lo) and MASK
            val b = if (hi == size) a else (a + 1) and MASK
            val age = playbackPositionUs - times[a]
            val t = if (a == b) 0f else age.toFloat() / (times[b] - times[a]).coerceAtLeast(1L)
            val fade = if (a == b) (1f - age.toFloat() / RELEASE_US).coerceIn(0f, 1f) else 1f
            val pulse = (pulses[a] + (pulses[b] - pulses[a]) * t) * fade
            val bass = (bassLevels[a] + (bassLevels[b] - bassLevels[a]) * t) * fade
            val energy = (energies[a] + (energies[b] - energies[a]) * t) * fade
            if (version == before && request == token) {
                out.active = fade > 0f
                out.pulse = pulse
                out.bass = bass
                out.energy = energy
                return
            }
        }
    }
}

@UnstableApi
internal class BeatAudioSink(
    delegate: AudioSink,
    private val analyzer: AudioBeatAnalyzer = AudioBeatAnalyzer.shared,
) : ForwardingAudioSink(delegate) {
    private var streamOffsetUs = 0L
    private var priorBytes = 0

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        priorBytes = 0
        val encoding = if (inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW) inputFormat.pcmEncoding else C.ENCODING_INVALID
        analyzer.configure(encoding, inputFormat.sampleRate, inputFormat.channelCount)
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
        if (streamOffsetUs != outputStreamOffsetUs) {
            streamOffsetUs = outputStreamOffsetUs
            priorBytes = 0
            analyzer.flush()
        }
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // A seek or visibility change can race with the delegate's write.
        val token = analyzer.request
        val start = buffer.position()
        val handled = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        val end = buffer.position()
        val consumed = end - start
        if (consumed > 0 && presentationTimeUs != C.TIME_UNSET) {
            analyzer.consume(buffer, start, end, presentationTimeUs - streamOffsetUs, priorBytes, token)
        }
        // On false Media3 resubmits the same packet with its original PTS and advanced position.
        priorBytes = if (handled) 0 else priorBytes + consumed
        return handled
    }

    override fun handleDiscontinuity() {
        priorBytes = 0
        analyzer.flush()
        super.handleDiscontinuity()
    }

    override fun flush() {
        priorBytes = 0
        analyzer.flush()
        super.flush()
    }

    override fun reset() {
        priorBytes = 0
        streamOffsetUs = 0L
        analyzer.reset()
        super.reset()
    }
}

@UnstableApi
internal class BeatRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink? {
        val sink = super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams) ?: return null
        return BeatAudioSink(sink)
    }
}
