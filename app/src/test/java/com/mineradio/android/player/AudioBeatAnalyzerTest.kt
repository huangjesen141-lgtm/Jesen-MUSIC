package com.mineradio.android.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@UnstableApi
class AudioBeatAnalyzerTest {
    @Test
    fun pcmPassesThroughAndDrivesRealEnergySnapshot() {
        AudioBeatAnalyzer.reset()
        val processor = BeatAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val source = ByteBuffer.allocateDirect(4096 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(4096) { index ->
            val sample = (sin(index * 2.0 * PI * 90.0 / 44_100.0) * 21_000).toInt().toShort()
            source.putShort(sample)
        }
        source.flip()
        val expected = ByteArray(source.remaining()).also { source.duplicate().get(it) }
        processor.queueInput(source)
        val output = processor.output
        val actual = ByteArray(output.remaining()).also(output::get)

        assertArrayEquals(expected, actual)
        val snapshot = AudioBeatAnalyzer.snapshot()
        assertTrue(snapshot.active)
        assertTrue(snapshot.energy > 0.1f)
        assertTrue(snapshot.bass > 0.05f)
    }
}
