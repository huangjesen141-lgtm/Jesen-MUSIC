package com.mineradio.android.gesture

import kotlin.math.hypot
import kotlin.math.max

/** Pure landmark math, kept Android-free so gesture calibration can be unit tested. */
internal object HandGestureMath {
    data class Metrics(
        val palmX: Float,
        val palmY: Float,
        val open: Float,
        val pinch: Float,
    )

    fun evaluate(x: FloatArray, y: FloatArray): Metrics {
        require(x.size >= 21 && y.size >= 21)
        val palmX = (x[0] + x[5] + x[9] + x[13] + x[17]) / 5f
        val palmY = (y[0] + y[5] + y[9] + y[13] + y[17]) / 5f
        val palmLength = hypot(x[9] - x[0], y[9] - y[0])
        val palmWidth = hypot(x[5] - x[17], y[5] - y[17])
        val palmScale = max(0.04f, (palmLength + palmWidth) * 0.5f)

        val fingers = arrayOf(
            intArrayOf(5, 6, 8),
            intArrayOf(9, 10, 12),
            intArrayOf(13, 14, 16),
            intArrayOf(17, 18, 20),
        )
        var openSum = 0f
        for ((mcp, pip, tip) in fingers) {
            // A straight finger has opposite vectors on either side of PIP (cos ~= -1).
            val ax = x[mcp] - x[pip]
            val ay = y[mcp] - y[pip]
            val bx = x[tip] - x[pip]
            val by = y[tip] - y[pip]
            val denom = max(1e-5f, hypot(ax, ay) * hypot(bx, by))
            val cosAngle = ((ax * bx + ay * by) / denom).coerceIn(-1f, 1f)
            val straight = ((-cosAngle - 0.08f) / 0.82f).coerceIn(0f, 1f)

            // Reach keeps the classifier stable when a fingertip is slightly occluded.
            val mcpReach = max(0.03f, hypot(x[mcp] - x[0], y[mcp] - y[0]))
            val tipReach = hypot(x[tip] - x[0], y[tip] - y[0])
            val reach = ((tipReach / mcpReach - 1.02f) / 0.62f).coerceIn(0f, 1f)
            openSum += straight * 0.68f + reach * 0.32f
        }
        val open = (openSum / fingers.size).coerceIn(0f, 1f)

        val pinchDistance = hypot(x[4] - x[8], y[4] - y[8])
        val pinchRatio = pinchDistance / palmScale
        val pinch = (1f - (pinchRatio - 0.16f) / 0.58f).coerceIn(0f, 1f)
        return Metrics(palmX, palmY, open, pinch)
    }
}
