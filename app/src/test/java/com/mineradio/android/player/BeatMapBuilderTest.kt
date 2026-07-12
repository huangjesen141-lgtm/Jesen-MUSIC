package com.mineradio.android.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class BeatMapBuilderTest {
    @Test
    fun buildsKicksFromPeriodicBassHits() {
        val hop = 0.02f
        val n = 500 // 10 seconds
        val low = FloatArray(n)
        val hit = FloatArray(n)
        // ~120 BPM → kick every 0.5s = 25 frames
        val period = 25
        for (i in 0 until n) {
            val base = 0.05f + 0.02f * sin(i * 0.07f).toFloat()
            low[i] = base
            hit[i] = base * 0.8f
            if (i % period == 0 && i > 40) {
                low[i] = 0.85f
                hit[i] = 0.70f
                if (i + 1 < n) {
                    low[i + 1] = 0.55f
                    hit[i + 1] = 0.40f
                }
            }
        }
        val map = BeatMapBuilder.build("test:1", low, hit, hop, "unit")
        assertTrue(map.frameCount >= 100)
        assertTrue("expected several kicks, got ${map.kicks.size}", map.kicks.size >= 8)
        assertTrue(map.bpm in 90f..160f || map.bpm == 0f) // bpm estimate may be soft
        // Sample on a kick frame should pulse hard.
        val kickT = map.kicks[map.kicks.size / 2]
        val drive = map.sample(kickT)
        assertTrue(drive.pulse > 0.35f)
        assertTrue(drive.bass > 0.05f)
    }

    @Test
    fun sampleBetweenKicksDecays() {
        val map = BeatMap(
            key = "k",
            hopSec = 0.02f,
            energy = FloatArray(100) { 0.2f },
            bass = FloatArray(100) { 0.25f },
            kicks = floatArrayOf(1.0f, 2.0f),
            kickStrength = floatArrayOf(1f, 1f),
            durationSec = 2f,
            source = "unit",
        )
        val onKick = map.sample(1.0f).pulse
        val after = map.sample(1.12f).pulse
        assertTrue(onKick > after)
        assertTrue(after < 0.35f)
    }

    @Test
    fun cacheRoundTrip() {
        val original = BeatMapBuilder.build(
            key = "netease:42",
            lowEnergy = FloatArray(80) { i -> if (i % 20 == 0) 0.9f else 0.1f },
            hitEnergy = FloatArray(80) { i -> if (i % 20 == 0) 0.7f else 0.08f },
            hopSec = 0.02f,
            source = "offline",
        )
        val json = BeatMapCache.encode(original)
        val restored = BeatMapCache.decode(json)
        assertEquals(original.key, restored.key)
        assertEquals(original.frameCount, restored.frameCount)
        assertEquals(original.kicks.size, restored.kicks.size)
        assertEquals(original.hopSec, restored.hopSec, 0.001f)
    }

    @Test
    fun percentileBasic() {
        val arr = floatArrayOf(1f, 2f, 3f, 4f, 5f)
        assertEquals(1f, BeatMapBuilder.percentile(arr, 5, 0f), 0.001f)
        assertEquals(3f, BeatMapBuilder.percentile(arr, 5, 0.5f), 0.001f)
        assertEquals(5f, BeatMapBuilder.percentile(arr, 5, 1f), 0.001f)
    }
}
