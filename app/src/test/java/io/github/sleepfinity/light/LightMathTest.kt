package io.github.sleepfinity.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LightMathTest {

    @Test fun hexRoundTrip() {
        val c = LightMath.parseHex("#FF9A3C")!!
        assertEquals(0xFFFF9A3C.toInt(), c)
        assertEquals("#FF9A3C", LightMath.formatHex(c))
        assertEquals(0xFFFFAA33.toInt(), LightMath.parseHex("fa3"))
        assertEquals(0xFF00FF00.toInt(), LightMath.parseHex(" 00ff00 "))
    }

    @Test fun badHexIsRejected() {
        assertNull(LightMath.parseHex("#12345"))
        assertNull(LightMath.parseHex("#GG0000"))
        assertNull(LightMath.parseHex(""))
    }

    @Test fun hsvRoundTrip() {
        for (c in listOf(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFF9A3C, 0xFF5C6BC0, 0xFF808080).map { it.toInt() }) {
            val (h, s, v) = LightMath.argbToHsv(c).toList()
            val back = LightMath.hsvToArgb(h, s, v)
            for (shift in listOf(0, 8, 16)) {
                val d = abs(((c shr shift) and 0xFF) - ((back shr shift) and 0xFF))
                assertTrue("channel off by $d for ${LightMath.formatHex(c)}", d <= 1)
            }
        }
    }

    @Test fun cyclePeriodSpansSlowToFast() {
        assertEquals(LightMath.SLOWEST_CYCLE_MS, LightMath.cyclePeriodMs(0f), 1.0)
        assertEquals(LightMath.FASTEST_CYCLE_MS, LightMath.cyclePeriodMs(1f), 1.0)
        assertTrue(LightMath.cyclePeriodMs(0.5f) < LightMath.SLOWEST_CYCLE_MS)
        assertTrue(LightMath.cyclePeriodMs(0.5f) > LightMath.FASTEST_CYCLE_MS)
    }

    @Test fun cycleWrapsSmoothly() {
        // One full period returns to the starting color; small steps change color only slightly.
        var phase = 0.0
        val start = LightMath.cycleColor(phase)
        val period = LightMath.cyclePeriodMs(0.4f)
        var prev = start
        val steps = 2000
        repeat(steps) {
            phase = LightMath.advancePhase(phase, period / steps, 0.4f)
            val c = LightMath.cycleColor(phase)
            for (shift in listOf(0, 8, 16)) {
                val d = abs(((c shr shift) and 0xFF) - ((prev shr shift) and 0xFF))
                assertTrue("jump of $d", d <= 4)
            }
            prev = c
        }
        assertEquals(start, LightMath.cycleColor(phase))
    }

    @Test fun clockContrastsWithBackground() {
        val onWhite = LightMath.clockColorFor(0xFFFFFFFF.toInt())
        val onBlack = LightMath.clockColorFor(0xFF000000.toInt())
        assertEquals(0, LightMath.red(onWhite))        // dark text on light
        assertEquals(255, LightMath.red(onBlack))      // light text on dark
        assertNotEquals(onWhite, onBlack)
        // Amber default is light enough for dark text.
        assertEquals(0, LightMath.red(LightMath.clockColorFor(0xFFFF9A3C.toInt())))
    }

    @Test fun timeFormats() {
        assertEquals("13:02" to null, LightMath.formatTime(13, 2, use24h = true))
        assertEquals("00:05" to null, LightMath.formatTime(0, 5, use24h = true))
        assertEquals("1:02" to "PM", LightMath.formatTime(13, 2, use24h = false))
        assertEquals("12:00" to "AM", LightMath.formatTime(0, 0, use24h = false))
        assertEquals("12:30" to "PM", LightMath.formatTime(12, 30, use24h = false))
    }

    @Test fun burnInDriftStaysSmallAndMoves() {
        val positions = (0 until 1440).map { LightMath.burnInOffsetDp(it) }
        assertTrue(positions.all { abs(it.first) <= 16f && abs(it.second) <= 16f })
        assertTrue(positions.toSet().size > 1000)
    }
}
