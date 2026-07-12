package com.mineradio.android.gesture

import org.junit.Assert.assertTrue
import org.junit.Test

class HandGestureMathTest {
    @Test
    fun openHandScoresClearlyAboveFist() {
        val open = hand(curled = false)
        val fist = hand(curled = true)

        val openMetrics = HandGestureMath.evaluate(open.first, open.second)
        val fistMetrics = HandGestureMath.evaluate(fist.first, fist.second)

        assertTrue("open=${openMetrics.open}", openMetrics.open > 0.7f)
        assertTrue("fist=${fistMetrics.open}", fistMetrics.open < 0.42f)
        assertTrue(openMetrics.open - fistMetrics.open > 0.4f)
    }

    @Test
    fun thumbIndexDistanceProducesStrongPinch() {
        val (x, y) = hand(curled = false)
        x[4] = x[8] + 0.012f
        y[4] = y[8] + 0.008f

        val metrics = HandGestureMath.evaluate(x, y)

        assertTrue("pinch=${metrics.pinch}", metrics.pinch > 0.8f)
    }

    private fun hand(curled: Boolean): Pair<FloatArray, FloatArray> {
        val x = FloatArray(21) { 0.5f }
        val y = FloatArray(21) { 0.72f }
        x[0] = 0.5f; y[0] = 0.82f
        val mcps = intArrayOf(5, 9, 13, 17)
        val pips = intArrayOf(6, 10, 14, 18)
        val tips = intArrayOf(8, 12, 16, 20)
        val columns = floatArrayOf(0.35f, 0.45f, 0.55f, 0.65f)
        for (i in 0..3) {
            x[mcps[i]] = columns[i]; y[mcps[i]] = 0.64f
            x[pips[i]] = columns[i]; y[pips[i]] = 0.49f
            if (curled) {
                x[tips[i]] = columns[i] + if (i < 2) 0.10f else -0.10f
                y[tips[i]] = 0.62f
            } else {
                x[tips[i]] = columns[i]; y[tips[i]] = 0.24f
            }
        }
        x[4] = 0.25f; y[4] = 0.54f
        return x to y
    }
}
