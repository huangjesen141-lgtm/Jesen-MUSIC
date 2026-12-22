package com.mineradio.android.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@UnstableApi
class AudioBeatAnalyzerTest {
    private val analyzer = AudioBeatAnalyzer().apply {
        configure(C.ENCODING_PCM_16BIT, RATE, 2)
        setAnalysisEnabled(true)
    }

    private fun sample(at: Long) = BeatSnapshot().also { analyzer.sampleInto(at, it) }

    private fun tone(windows: Int, rate: Int = RATE, channels: Int = 2, loud: (Int) -> Boolean = { true }): ByteBuffer {
        val hop = (rate + 40) / 80
        val buffer = ByteBuffer.allocateDirect(hop * windows * channels * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(hop * windows) { frame ->
            val value = if (loud(frame / hop)) (sin(frame * 2.0 * PI * 80.0 / rate) * 26_000).toInt() else 0
            repeat(channels) { buffer.putShort(value.toShort()) }
        }
        buffer.flip()
        return buffer
    }

    private fun feed(buffer: ByteBuffer, at: Long = 0L) {
        analyzer.consume(buffer, buffer.position(), buffer.limit(), at, 0)
    }

    private fun assertIdle(at: Long) {
        val result = sample(at)
        assertFalse(result.active)
        assertEquals(0f, result.pulse, 0f)
        assertEquals(0f, result.bass, 0f)
        assertEquals(0f, result.energy, 0f)
    }

    // A real ForwardingAudioSink wrapper, with a delegate that accepts only a byte quota.
    private var quota = Int.MAX_VALUE
    private var duringWrite: (() -> Unit)? = null
    private fun sink(): BeatAudioSink {
        val delegate = Proxy.newProxyInstance(
            AudioSink::class.java.classLoader, arrayOf(AudioSink::class.java),
        ) { _, method, args ->
            when (method.name) {
                "handleBuffer" -> {
                    val buffer = args!![0] as ByteBuffer
                    buffer.position(buffer.position() + minOf(quota, buffer.remaining()))
                    duringWrite?.invoke()
                    !buffer.hasRemaining()
                }
                else -> null
            }
        } as AudioSink
        return BeatAudioSink(delegate, analyzer)
    }

    @Test
    fun partialWritesRetryFromOriginalPtsAndPreserveEveryPcmByte() {
        val sink = sink()
        val offset = 1_000_000_000_000L
        val start = 7_000_000L
        sink.setOutputStreamOffsetUs(offset)
        val source = tone(5)
        val bytes = ByteArray(source.remaining()).also { source.duplicate().get(it) }
        val buffer = ByteBuffer.allocateDirect(bytes.size + 13).apply {
            position(13)
            put(bytes)
            position(13)
        }
        quota = 0
        assertFalse(sink.handleBuffer(buffer, offset + start, 1))
        assertIdle(start + HOP)
        quota = bytes.size / 2 + 1 // split halfway through a PCM16 sample
        assertFalse(sink.handleBuffer(buffer, offset + start, 1))
        assertEquals(13 + quota, buffer.position())
        assertTrue(sample(start + HOP * 2).pulse > 0.95f)
        val partial = sample(start + HOP * 3)
        assertTrue(sink.handleBuffer(buffer, offset + start, 1))
        assertEquals(buffer.limit(), buffer.position())
        assertEquals(ByteOrder.BIG_ENDIAN, buffer.order())
        val actual = ByteArray(bytes.size)
        buffer.position(13)
        buffer.get(actual)
        assertArrayEquals(bytes, actual)
        assertIdle(start)
        assertIdle(offset + start)
        assertTrue(sample(start + HOP * 3).energy > partial.energy)
        val reference = AudioBeatAnalyzer().apply {
            configure(C.ENCODING_PCM_16BIT, RATE, 2)
            setAnalysisEnabled(true)
            consume(source, 0, source.limit(), start, 0)
        }
        for (i in 1..7) {
            val at = start + HOP * i
            val expected = BeatSnapshot().also { reference.sampleInto(at, it) }
            val result = sample(at)
            assertEquals(expected.pulse, result.pulse, 0f)
            assertEquals(expected.bass, result.bass, 0f)
            assertEquals(expected.energy, result.energy, 0f)
        }
    }

    @Test
    fun seekDuringWriteCannotPublishOldPacketIntoNewGeneration() {
        val sink = sink()
        duringWrite = analyzer::invalidate
        assertTrue(sink.handleBuffer(tone(3), 0L, 1))
        assertIdle(HOP)
        duringWrite = null
        assertTrue(sink.handleBuffer(tone(3) { false }, 0L, 1))
        assertEquals(0f, sample(HOP).energy, 0f)
    }

    @Test
    fun packetBoundariesAndResumeMidFramePreserveAlignment() {
        val sink = sink()
        analyzer.setAnalysisEnabled(false)
        val packet = tone(3)
        quota = 3
        assertFalse(sink.handleBuffer(packet, 0L, 1))
        analyzer.setAnalysisEnabled(true)
        quota = Int.MAX_VALUE
        assertTrue(sink.handleBuffer(packet, 0L, 1))
        assertTrue(sample(2 * HOP + 21L).pulse > 0.99f)
        assertTrue(sink.handleBuffer(tone(1), 3 * HOP, 1))
        assertTrue(sample(3 * HOP + 21L).energy > 0.9f)
        sink.setOutputStreamOffsetUs(10_000_000L)
        assertIdle(3 * HOP + 21L)
    }

    @Test
    fun drumAttackReleaseAndRefractoryPeriodFollowMediaTime() {
        feed(tone(20) { it < 2 || it in 7..8 || it in 12..13 })
        assertTrue(sample(HOP).pulse in 0.45f..0.55f)
        assertTrue(sample(2 * HOP).pulse > 0.95f)
        assertTrue(sample(2 * HOP).bass > 0.5f)
        assertTrue(sample(2 * HOP).energy > 0.5f)
        for (i in 3..12) assertTrue(sample(i * HOP).pulse < sample((i - 1) * HOP).pulse)
        assertTrue(sample(14 * HOP).pulse > 0.95f)
    }

    @Test
    fun sustainedBodyDoesNotGenerateNewPulses() {
        feed(tone(32))
        assertEquals(0f, sample(30 * HOP).pulse, 0f)
        assertTrue(sample(30 * HOP).bass > 0.5f)
    }

    @Test
    fun silenceDecaysToZeroAndStaleDataExpires() {
        feed(tone(24) { it < 2 })
        val quiet = sample(22 * HOP)
        assertTrue(quiet.active)
        assertEquals(0f, quiet.energy, 0f)
        assertEquals(0f, quiet.bass, 0f)
        assertEquals(0f, quiet.pulse, 0f)
        assertIdle(45 * HOP)
    }

    @Test
    fun flushDiscontinuityResetAndUiSeekDiscardOldGenerationAndPartialWindow() {
        val sink = sink()
        feed(tone(2))
        assertTrue(sample(2 * HOP).active)
        sink.flush()
        assertIdle(2 * HOP)
        val half = tone(1).apply { limit(limit() / 2) }
        feed(half)
        sink.handleDiscontinuity()
        feed(half)
        assertIdle(HOP)
        sink.flush()
        feed(tone(2))
        analyzer.invalidate()
        assertIdle(2 * HOP)
        feed(tone(2))
        assertTrue(sample(2 * HOP).active)
        sink.reset()
        feed(tone(2))
        assertIdle(2 * HOP)
    }

    @Test
    fun samplingInterpolatesBetweenWindowsAndNeverAnticipatesFuturePacket() {
        val start = 9_000_000L
        feed(tone(2), start)
        assertIdle(start + HOP - 1)
        val a = sample(start + HOP)
        val b = sample(start + 2 * HOP)
        val mid = sample(start + HOP + HOP / 2)
        assertEquals((a.pulse + b.pulse) / 2, mid.pulse, 0.00001f)
        assertEquals((a.bass + b.bass) / 2, mid.bass, 0.00001f)
        assertEquals((a.energy + b.energy) / 2, mid.energy, 0.00001f)
        assertEquals(b.pulse / 2, sample(start + 2 * HOP + 92_500).pulse, 0.00001f)
        assertIdle(start + 2 * HOP + 185_000)
    }

    @Test
    fun disabledAnalysisDoesNotReadPcmOrReplayOldBeats() {
        feed(tone(2))
        analyzer.setAnalysisEnabled(false)
        assertIdle(HOP)
        // An inaccessible range would throw on the very first absolute read.
        analyzer.consume(ByteBuffer.allocate(0), 0, 16, 0L, 0)
        analyzer.setAnalysisEnabled(true)
        assertIdle(HOP)
        feed(tone(3) { false })
        assertEquals(0f, sample(2 * HOP).pulse, 0f)
    }

    @Test
    fun nonPcm16BypassesAnalysisAndAudioStillFlows() {
        val sink = sink()
        val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setSampleRate(RATE).setChannelCount(2).setPcmEncoding(C.ENCODING_PCM_FLOAT).build()
        sink.configure(format, 0, null)
        val data = tone(3)
        assertTrue(sink.handleBuffer(data, 0L, 1))
        assertFalse(data.hasRemaining())
        assertIdle(HOP)
        sink.configure(format.buildUpon().setPcmEncoding(C.ENCODING_PCM_16BIT).build(), 0, null)
        assertTrue(sink.handleBuffer(tone(3), 0L, 1))
        assertTrue(sample(HOP).active)
    }

    @Test
    fun rolloverKeepsOnlyLast256WindowsAndTimestampJumpsStartFresh() {
        feed(tone(280))
        assertIdle(24 * HOP)
        assertTrue(sample(25 * HOP).active)
        assertTrue(sample(280 * HOP).active)
        feed(tone(2) { false }, 20_000_000L)
        assertIdle(280 * HOP)
        assertEquals(0f, sample(20_000_000L + HOP).pulse, 0f)
    }

    @Test
    fun mono44100UsesFrameClockWithoutPerWindowRoundingDrift() {
        analyzer.configure(C.ENCODING_PCM_16BIT, 44_100, 1)
        feed(tone(256, rate = 44_100, channels = 1))
        val end = 256L * 551 * 1_000_000 / 44_100
        assertTrue(sample(end).active)
        assertEquals(1f, sample(end).energy, 0.000001f)
        assertIdle(end + 185_000)
    }

    companion object {
        private const val RATE = 48_000
        private const val HOP = 12_500L
    }
}
