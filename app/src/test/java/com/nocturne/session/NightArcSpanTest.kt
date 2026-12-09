package com.nocturne.session

import org.junit.Assert.assertEquals
import org.junit.Test

class NightArcSpanTest {
    private val night = 11 * 3600L + 13 * 60 // 18:24 → 05:37
    private fun frac(h: Int, m: Int) = ((h * 60 + m - (18 * 60 + 24) + 1440) % 1440) * 60.0 / night

    /** 2026-12-08: a 5 h job started at 21:37 drew its band 18:24→23:24, from dusk. */
    @Test
    fun freshJobRunsFromNowForItsPlannedTime() {
        val now = frac(21, 37)
        val s = nightArcSpan(now, night, doneSec = 0, plannedSec = 5 * 3600)
        assertEquals(now, s.start, 1e-9)
        assertEquals(frac(2, 37), s.end, 1e-9)
    }

    @Test
    fun doneTimeSitsBeforeNowAndRemainingAfter() {
        val now = frac(23, 0)
        val s = nightArcSpan(now, night, doneSec = 3600, plannedSec = 5 * 3600)
        assertEquals(frac(22, 0), s.start, 1e-9)
        assertEquals(frac(3, 0), s.end, 1e-9)
    }

    @Test
    fun clipsToTheNight() {
        val s = nightArcSpan(frac(3, 0), night, doneSec = 0, plannedSec = 5 * 3600)
        assertEquals(1.0, s.end, 1e-9)
        val t = nightArcSpan(frac(19, 0), night, doneSec = 2 * 3600, plannedSec = 3 * 3600)
        assertEquals(0.0, t.start, 1e-9)
    }
}
