package com.mineradio.android.player

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Offline / progressive beat envelope for stage drive.
 * Mobile subset of Win `dj-analyzer` beatmap (kicks + energy frames).
 */
data class BeatMap(
    val key: String,
    val hopSec: Float,
    val energy: FloatArray,
    val bass: FloatArray,
    val kicks: FloatArray,
    val kickStrength: FloatArray,
    val durationSec: Float,
    val bpm: Float = 0f,
    val source: String = "unknown",
) {
    val frameCount: Int get() = min(energy.size, bass.size)

    fun sample(timeSec: Float): BeatDrive {
        if (frameCount <= 0 || hopSec <= 0f) return BeatDrive.IDLE
        val t = timeSec.coerceAtLeast(0f)
        val idx = (t / hopSec).toInt().coerceIn(0, frameCount - 1)
        val next = (idx + 1).coerceAtMost(frameCount - 1)
        val frac = ((t / hopSec) - idx).coerceIn(0f, 1f)
        val e = energy[idx] + (energy[next] - energy[idx]) * frac
        val b = bass[idx] + (bass[next] - bass[idx]) * frac
        // Local rise for continuous "hit" feel between discrete kicks.
        val prevIdx = (idx - 1).coerceAtLeast(0)
        val rise = (bass[idx] - bass[prevIdx]).coerceAtLeast(0f)
        val kick = nearestKickPulse(t)
        val pulse = max(kick, rise * 2.4f + e * 0.18f + b * 0.42f)
        return BeatDrive(
            energy = e.coerceIn(0f, 1f),
            bass = b.coerceIn(0f, 1f),
            pulse = pulse.coerceIn(0f, 1.35f),
            fromMap = true,
        )
    }

    private fun nearestKickPulse(timeSec: Float): Float {
        if (kicks.isEmpty()) return 0f
        // Binary search nearest kick.
        var lo = 0
        var hi = kicks.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (kicks[mid] < timeSec) lo = mid + 1 else hi = mid
        }
        var best = 0f
        val start = (lo - 2).coerceAtLeast(0)
        val end = (lo + 2).coerceAtMost(kicks.lastIndex)
        for (i in start..end) {
            val dt = abs(kicks[i] - timeSec)
            if (dt > 0.14f) continue
            val s = kickStrength.getOrElse(i) { 0.8f }.coerceIn(0.2f, 1.25f)
            // Sharp attack, ~120ms decay.
            val p = s * exp(-dt * 14f)
            if (p > best) best = p
        }
        return best
    }
}

data class BeatDrive(
    val energy: Float = 0f,
    val bass: Float = 0f,
    val pulse: Float = 0f,
    val fromMap: Boolean = false,
) {
    companion object {
        val IDLE = BeatDrive()
    }
}

/** Mutable frame accumulator for progressive / offline analysis. */
internal class BeatFrameBuffer(
    val hopSec: Float = DEFAULT_HOP_SEC,
) {
    private val energy = ArrayList<Float>(4096)
    private val bass = ArrayList<Float>(4096)

    val frameCount: Int get() = energy.size
    val durationSec: Float get() = energy.size * hopSec

    fun clear() {
        energy.clear()
        bass.clear()
    }

    fun push(rms: Float, low: Float) {
        energy += rms.coerceIn(0f, 1f)
        bass += low.coerceIn(0f, 1f)
    }

    fun pushMany(rms: FloatArray, low: FloatArray, count: Int) {
        val n = min(count, min(rms.size, low.size))
        for (i in 0 until n) {
            energy += rms[i].coerceIn(0f, 1f)
            bass += low[i].coerceIn(0f, 1f)
        }
    }

    fun toEnergyArrays(): Pair<FloatArray, FloatArray> =
        energy.toFloatArray() to bass.toFloatArray()

    companion object {
        const val DEFAULT_HOP_SEC = 0.02f
    }
}
