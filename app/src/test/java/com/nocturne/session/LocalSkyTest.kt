package com.nocturne.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class LocalSkyTest {

    private fun jdToEpochSec(jd: Double) = Math.round((jd - 2_440_587.5) * 86_400.0)

    @Test
    fun siderealTimeMatchesMeeusExample12a() {
        // 1987 April 10, 0h UT: GMST 13h10m46.3668s = 197.693195°.
        val t = Instant.parse("1987-04-10T00:00:00Z").epochSecond
        assertEquals(197.693195, LocalSky.gmstDeg(t), 1e-4)
    }

    @Test
    fun precessionMatchesMeeusExample21b() {
        // θ Persei, J2000 (proper motion already applied) to JDE 2462088.69.
        val (ra, de) = LocalSky.precess(41.054063, 49.227750, jdToEpochSec(2_462_088.69))
        assertEquals(41.547214, ra, 1e-3)
        assertEquals(49.348483, de, 1e-3)
    }

    @Test
    fun anObjectAtTheSitesLatitudePassesNearTheZenith() {
        val zone = ZoneOffset.ofHours(-8)
        val dayStart = Instant.parse("2026-12-07T20:00:00Z") // site noon, -12 h from midnight
        val rs = LocalSky.riseset("x", raDeg = 60.0, decDeg = 37.0, latDeg = 37.0, lonDeg = -122.0, dayStart = dayStart, zone = zone)
        assertEquals(LocalSky.CURVE_SAMPLES, rs.altitudes.size)
        assertTrue("max ${rs.altitudes.max()}", rs.altitudes.max() > 85.0)
        // Transit is when the curve peaks: within one 30-min sample of it.
        val peakIdx = rs.altitudes.indexOf(rs.altitudes.max())
        val peakLocal = dayStart.plusSeconds(peakIdx * 1800L).atOffset(zone)
        val (h, m) = rs.transit.split(":").map { it.toInt() }
        val diffMin = Math.floorMod((h * 60 + m) - (peakLocal.hour * 60 + peakLocal.minute), 1440).let { minOf(it, 1440 - it) }
        assertTrue("transit ${rs.transit} vs peak $peakLocal", diffMin <= 30)
        assertTrue(rs.rise.matches(Regex("""\d\d:\d\d""")))
        assertTrue(rs.set.matches(Regex("""\d\d:\d\d""")))
    }

    @Test
    fun polarAndFarSouthernObjectsReadLikeTheRig() {
        val zone = ZoneOffset.ofHours(-8)
        val dayStart = Instant.parse("2026-12-07T20:00:00Z")
        val north = LocalSky.riseset("n", 10.0, 88.0, 37.0, -122.0, dayStart, zone)
        assertEquals("Circumpolar", north.rise)
        assertEquals("Circumpolar", north.set)
        val south = LocalSky.riseset("s", 10.0, -80.0, 37.0, -122.0, dayStart, zone)
        assertEquals("Never rises", south.rise)
        assertTrue(south.altitudes.all { it < 0 })
    }

    @Test
    fun hoursAboveCountsHourlySamples() {
        val from = Instant.parse("2026-12-08T04:00:00Z").epochSecond
        // Circumpolar at 37° N and always above 15°: every hourly sample counts.
        assertEquals(10 * 3600, LocalSky.hoursAbove(10.0, 88.0, 37.0, -122.0, from, from + 10 * 3600, 15.0))
        assertEquals(0, LocalSky.hoursAbove(10.0, -80.0, 37.0, -122.0, from, from + 10 * 3600, 15.0))
    }
}
