package io.github.sleepfinity.service

import io.github.sleepfinity.light.LightMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerPhaseTest {
    private val min = 60_000L
    // 30-minute timer with a 2-minute fade, started at t=1000.
    private val timer = SleepTimerState(startedAt = 1000, endsAt = 1000 + 30 * min, fadeMs = 2 * min)

    @Test fun runsUntilFadeStarts() {
        val p = TimerPhase.at(1000, timer)
        assertEquals(TimerPhase.Running(30 * min), p)
        assertTrue(TimerPhase.at(timer.fadeStartsAt - 1, timer) is TimerPhase.Running)
    }

    @Test fun fadesFromOneToZero() {
        val start = TimerPhase.at(timer.fadeStartsAt, timer) as TimerPhase.Fading
        assertEquals(1f, start.level, 1e-4f)
        val mid = TimerPhase.at(timer.fadeStartsAt + min, timer) as TimerPhase.Fading
        assertEquals(0.5f, mid.level, 1e-4f)
        val nearEnd = TimerPhase.at(timer.endsAt - 1, timer) as TimerPhase.Fading
        assertTrue(nearEnd.level < 0.001f)
    }

    @Test fun doneAtAndAfterEnd() {
        assertEquals(TimerPhase.Done, TimerPhase.at(timer.endsAt, timer))
        assertEquals(TimerPhase.Done, TimerPhase.at(timer.endsAt + 5 * min, timer))
    }

    @Test fun zeroFadeNeverDividesByZero() {
        val t = SleepTimerState(0, 10 * min, 0)
        assertTrue(TimerPhase.at(10 * min - 1, t) is TimerPhase.Running)
        assertEquals(TimerPhase.Done, TimerPhase.at(10 * min, t))
    }

    @Test fun remainingTimeLabels() {
        assertEquals("0:42", TimerPhase.formatRemaining(42_000))
        assertEquals("0:01", TimerPhase.formatRemaining(1))
        assertEquals("1m", TimerPhase.formatRemaining(60_000))
        assertEquals("2m", TimerPhase.formatRemaining(61_000)) // rounds up
        assertEquals("45m", TimerPhase.formatRemaining(45 * min))
        assertEquals("1h 00m", TimerPhase.formatRemaining(60 * min))
        assertEquals("1h 00m", TimerPhase.formatRemaining(59 * min + 30_000))
        assertEquals("8h 00m", TimerPhase.formatRemaining(480 * min))
        assertEquals("1h 05m", TimerPhase.formatRemaining(65 * min))
    }

    @Test fun dimmingIsMonotonicAndBounded() {
        var lastWin = -1f; var lastScale = -1f
        for (i in 0..100) {
            val l = i / 100f
            val w = LightMath.windowBrightness(l)
            val c = LightMath.colorScale(l)
            assertTrue(w in 0.01f..1f && c in 0.2f..1f)
            assertTrue(w > lastWin && c > lastScale)
            lastWin = w; lastScale = c
        }
        // The lowest swipe setting is still a faint glow; only the timer fade reaches black.
        assertEquals(0.2f, LightMath.colorScale(0f), 1e-6f)
        assertEquals(0f, LightMath.colorScale(1f, fade = 0f), 1e-6f)
        assertEquals(0xFF000000.toInt(), LightMath.scaleColor(0xFFFF9A3C.toInt(), 0f))
    }

    @Test fun swipeUpBrightensSwipeDownDims() {
        assertTrue(LightMath.dragLevel(0.5f, -100f, 2400f) > 0.5f)
        assertTrue(LightMath.dragLevel(0.5f, 100f, 2400f) < 0.5f)
        assertEquals(1f, LightMath.dragLevel(0.9f, -5000f, 2400f))
        assertEquals(0f, LightMath.dragLevel(0.1f, 5000f, 2400f))
    }
}
