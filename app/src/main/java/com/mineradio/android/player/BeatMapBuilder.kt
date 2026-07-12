package com.mineradio.android.player

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure beatmap construction from low/hit energy frames (Win dj-analyzer lite).
 * No Android APIs — unit-testable on JVM.
 */
object BeatMapBuilder {
    fun build(
        key: String,
        lowEnergy: FloatArray,
        hitEnergy: FloatArray,
        hopSec: Float,
        source: String,
    ): BeatMap {
        val n = min(lowEnergy.size, hitEnergy.size)
        if (n < 8 || hopSec <= 0f) {
            return BeatMap(
                key = key,
                hopSec = hopSec.coerceAtLeast(0.01f),
                energy = FloatArray(0),
                bass = FloatArray(0),
                kicks = FloatArray(0),
                kickStrength = FloatArray(0),
                durationSec = 0f,
                source = source,
            )
        }

        // Normalize to 0..1 using robust percentiles.
        val energyNorm = normalize(hitEnergy, n)
        val bassNorm = normalize(lowEnergy, n)

        val onset = FloatArray(n)
        for (i in 3 until n) {
            val prev = lowEnergy[i - 1] * 0.55f + lowEnergy[i - 2] * 0.30f + lowEnergy[i - 3] * 0.15f
            val lowRise = max(0f, lowEnergy[i] - prev)
            val peakRise = max(0f, hitEnergy[i] - hitEnergy[i - 1] * 0.85f)
            onset[i] = lowRise * 1.6f + peakRise * 0.35f
        }

        val winN = max(24, (0.75f / hopSec).toInt())
        val minGap = max(8, (0.20f / hopSec).toInt())
        val candidates = ArrayList<KickCandidate>(n / 8)
        var sumO = 0.0
        var sqO = 0.0
        for (i in 0 until min(winN, n)) {
            val o = onset[i].toDouble()
            sumO += o
            sqO += o * o
        }
        for (f in winN until n - 2) {
            val mean = (sumO / winN).toFloat()
            val std = sqrt(max(0.0, sqO / winN - (sumO / winN) * (sumO / winN))).toFloat()
            val th = mean + std * 1.45f + percentile(lowEnergy, n, 0.5f) * 0.02f
            val o = onset[f]
            if (o > th && o >= onset[f - 1] && o >= onset[f + 1]) {
                val score = (o - th) / max(0.0008f, std + mean * 0.4f)
                val power = score * 0.65f + bassNorm[f] * 0.35f
                if (power > 0.18f && bassNorm[f] > 0.12f) {
                    val cand = KickCandidate(f, f * hopSec, power.coerceIn(0.2f, 1.4f))
                    val last = candidates.lastOrNull()
                    if (last != null && cand.frame - last.frame < minGap) {
                        if (cand.power > last.power) candidates[candidates.lastIndex] = cand
                    } else {
                        candidates += cand
                    }
                }
            }
            val old = onset[f - winN].toDouble()
            val next = onset[f].toDouble()
            sumO += next - old
            sqO += next * next - old * old
        }

        // Tempo estimate from inter-kick gaps.
        val bpm = estimateBpm(candidates)

        return BeatMap(
            key = key,
            hopSec = hopSec,
            energy = energyNorm,
            bass = bassNorm,
            kicks = FloatArray(candidates.size) { candidates[it].time },
            kickStrength = FloatArray(candidates.size) { candidates[it].power },
            durationSec = n * hopSec,
            bpm = bpm,
            source = source,
        )
    }

    private data class KickCandidate(val frame: Int, val time: Float, val power: Float)

    private fun normalize(src: FloatArray, n: Int): FloatArray {
        val p20 = percentile(src, n, 0.20f)
        val p90 = max(p20 + 1e-5f, percentile(src, n, 0.90f))
        val out = FloatArray(n)
        val inv = 1f / (p90 - p20)
        for (i in 0 until n) {
            out[i] = ((src[i] - p20) * inv).coerceIn(0f, 1f)
        }
        return out
    }

    internal fun percentile(arr: FloatArray, n: Int, p: Float): Float {
        if (n <= 0) return 0f
        val sampleN = min(n, 12_000)
        val sample = FloatArray(sampleN)
        if (n <= sampleN) {
            System.arraycopy(arr, 0, sample, 0, n)
            sample.sort(0, n)
            val idx = ((n - 1) * p.coerceIn(0f, 1f)).toInt().coerceIn(0, n - 1)
            return sample[idx]
        }
        val step = (n - 1).toFloat() / (sampleN - 1)
        for (i in 0 until sampleN) {
            sample[i] = arr[min(n - 1, (i * step).toInt())]
        }
        sample.sort()
        val idx = ((sampleN - 1) * p.coerceIn(0f, 1f)).toInt().coerceIn(0, sampleN - 1)
        return sample[idx]
    }

    private fun estimateBpm(candidates: List<KickCandidate>): Float {
        if (candidates.size < 4) return 0f
        val hist = HashMap<Int, Float>()
        val bin = 0.008f
        for (ai in candidates.indices) {
            var bi = ai + 1
            while (bi < candidates.size && bi < ai + 12) {
                val gap = candidates[bi].time - candidates[ai].time
                if (gap < 0.28f) {
                    bi++
                    continue
                }
                if (gap > 1.8f) break
                for (div in 1..4) {
                    val g = gap / div
                    if (g < 0.30f || g > 0.90f) continue
                    val key = (g / bin).toInt()
                    val w = sqrt(candidates[ai].power * candidates[bi].power) / sqrt((bi - ai).toFloat() * div)
                    hist[key] = (hist[key] ?: 0f) + w
                }
                bi++
            }
        }
        var bestKey = -1
        var bestW = 0f
        for ((k, w) in hist) {
            if (w > bestW) {
                bestW = w
                bestKey = k
            }
        }
        if (bestKey < 0) return 0f
        val step = bestKey * bin
        if (step <= 0.01f) return 0f
        return (60f / step).coerceIn(60f, 200f)
    }
}
