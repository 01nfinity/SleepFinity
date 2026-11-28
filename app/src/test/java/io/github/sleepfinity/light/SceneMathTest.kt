package io.github.sleepfinity.light

import io.github.sleepfinity.data.LightMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SceneMathTest {

    @Test fun noiseIsBoundedAndSmooth() {
        var prev = SceneMath.noise(0.0)
        var t = 0.0
        while (t < 200) {
            val v = SceneMath.noise(t)
            assertTrue(v in 0f..1f)
            assertTrue("jump at $t", abs(v - prev) < 0.05f) // steps of 0.01 → no sudden jumps
            prev = v
            t += 0.01
        }
    }

    @Test fun candleFlickerStaysInRangeAndMoves() {
        val samples = (0 until 6000).map { SceneMath.candleFlicker(it / 30.0) } // 200 s at 30 fps
        assertTrue(samples.all { it.height in 0.85f..1.15f && it.sway in -1f..1f && it.glow in 0.8f..1f })
        val heights = samples.map { it.height }
        assertTrue("flame should move", heights.max() - heights.min() > 0.08f)
        // Calm on average: frame-to-frame changes stay small.
        val maxStep = samples.zipWithNext { a, b -> abs(a.height - b.height) }.max()
        assertTrue("step $maxStep", maxStep < 0.05f)
    }

    @Test fun starFieldIsDeterministicAndOnScreen() {
        val a = SceneMath.starField(240, 7)
        val b = SceneMath.starField(240, 7)
        assertEquals(a, b)
        assertTrue(a.all { it.x in 0f..1f && it.y in 0f..1f && it.radius in 0.5f..2.8f && it.tint in 0..2 })
        // Stars are spread out, not clumped.
        assertTrue(a.count { it.x < 0.5f } in 90..150)
        assertTrue(a.count { it.y < 0.5f } in 90..150)
        assertTrue(SceneMath.starField(240, 8) != a)
    }

    @Test fun twinkleStaysVisible() {
        val star = SceneMath.starField(1, 1).first()
        for (i in 0 until 1000) {
            val a = SceneMath.twinkle(star, i * 0.1)
            assertTrue(a in 0.05f..1f)
        }
    }

    @Test fun shootingStarsAreOccasionalAndBrief() {
        // Over an hour at 10 samples/s, meteors should be visible a small fraction of the time.
        val total = 36_000
        val visible = (0 until total).count { SceneMath.meteorAt(it / 10.0) != null }
        val fraction = visible / total.toDouble()
        assertTrue("fraction $fraction", fraction in 0.005..0.04)
        // Any visible meteor has a progress in [0, 1] and starts on screen.
        (0 until total).mapNotNull { SceneMath.meteorAt(it / 10.0) }.forEach {
            assertTrue(it.progress in 0f..1f && it.x0 in 0f..1f && it.y0 in 0f..1f)
        }
    }

    @Test fun wavesStayNearTheirBaseline() {
        for (layer in 0 until 6) {
            val amp = 0.004f + layer * 0.006f
            for (i in 0..200) for (step in 0 until 50) {
                val y = SceneMath.waveY(i / 200f, step * 0.7, layer, 0.6f, amp)
                assertTrue(abs(y - 0.6f) <= amp + 1e-4f)
            }
        }
    }

    @Test fun everySceneGetsAReadableClock() {
        for (mode in LightMode.entries.filter { it.isScene }) {
            val clock = LightMath.clockColorFor(SceneMath.representativeColor(mode))
            assertEquals("$mode clock should be light", 255, LightMath.red(clock))
        }
    }
}
