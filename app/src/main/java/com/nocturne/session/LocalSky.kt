package com.nocturne.session

import com.nocturne.protocol.WireRiseset
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Altitude, rise, set and transit computed on the phone, for objects KStars on the rig does not
 * know (the bundled catalogues, see [BundledCatalog]): `astro_get_objects_riseset` resolves by name
 * only. Produces the same [WireRiseset] shape as the rig's reply, so the Plan chart, the "X° max"
 * rows and [realUsableSeconds] treat both alike.
 *
 * Accuracy: precession from J2000 to the date (IAU 1976), mean sidereal time; no nutation, aberration
 * or refraction. Good to a few arcminutes, which is plenty for an altitude chart and HH:MM times.
 */
object LocalSky {

    /** Samples in [riseset]'s altitude curve: 30 min apart over 24 h, as the rig sends. */
    const val CURVE_SAMPLES = 49
    private const val STEP_SEC = 1800L

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun norm360(d: Double) = d - 360.0 * floor(d / 360.0)

    private fun julianDay(epochSec: Long) = epochSec / 86_400.0 + 2_440_587.5

    /** Greenwich mean sidereal time in degrees. */
    fun gmstDeg(epochSec: Long): Double {
        val d = julianDay(epochSec) - 2_451_545.0
        return norm360(280.46061837 + 360.98564736629 * d)
    }

    /** J2000 RA/Dec (degrees) precessed to the mean equator of [epochSec]. */
    fun precess(raDeg: Double, decDeg: Double, epochSec: Long): Pair<Double, Double> {
        val t = (julianDay(epochSec) - 2_451_545.0) / 36_525.0
        val zeta = rad((2306.2181 * t + 0.30188 * t * t) / 3600.0)
        val z = rad((2306.2181 * t + 1.09468 * t * t) / 3600.0)
        val theta = rad((2004.3109 * t - 0.42665 * t * t) / 3600.0)
        val ra = rad(raDeg)
        val dec = rad(decDeg)
        val a = cos(dec) * sin(ra + zeta)
        val b = cos(theta) * cos(dec) * cos(ra + zeta) - sin(theta) * sin(dec)
        val c = sin(theta) * cos(dec) * cos(ra + zeta) + cos(theta) * sin(dec)
        return norm360(deg(atan2(a, b)) + deg(z)) to deg(asin(c.coerceIn(-1.0, 1.0)))
    }

    /** Altitude in degrees of a J2000 position seen from [latDeg]/[lonDeg] (east positive) at [epochSec]. */
    fun altitudeDeg(raDeg: Double, decDeg: Double, latDeg: Double, lonDeg: Double, epochSec: Long): Double {
        val (ra, dec) = precess(raDeg, decDeg, epochSec)
        return altitudeOfDate(ra, dec, latDeg, lonDeg, epochSec)
    }

    private fun altitudeOfDate(ra: Double, dec: Double, latDeg: Double, lonDeg: Double, epochSec: Long): Double {
        val ha = rad(gmstDeg(epochSec) + lonDeg - ra)
        val lat = rad(latDeg)
        val s = sin(lat) * sin(rad(dec)) + cos(lat) * cos(rad(dec)) * cos(ha)
        return deg(asin(s.coerceIn(-1.0, 1.0)))
    }

    /**
     * A [WireRiseset] for one object over the 24 h from [dayStart] (the app's [realDayWindow] start):
     * [CURVE_SAMPLES] altitudes 30 min apart; rise, set and transit as site-local "HH:MM" in [zone],
     * or "Circumpolar"/"Never rises" like the rig when the object does not cross the horizon.
     */
    fun riseset(
        name: String, raDeg: Double, decDeg: Double,
        latDeg: Double, lonDeg: Double, dayStart: Instant, zone: ZoneOffset,
    ): WireRiseset {
        val t0 = dayStart.epochSecond
        // Precess once for the middle of the window; the drift over a day is far below a minute of time.
        val (ra, dec) = precess(raDeg, decDeg, t0 + 43_200)
        val altitudes = List(CURVE_SAMPLES) { i -> altitudeOfDate(ra, dec, latDeg, lonDeg, t0 + i * STEP_SEC) }

        // Horizon crossings at one-minute resolution: the first rise in the window, and the first
        // set after it (or, for an object already up at the start, the first set at all).
        val ups = mutableListOf<Long>()
        val downs = mutableListOf<Long>()
        var prev = altitudeOfDate(ra, dec, latDeg, lonDeg, t0)
        var t = t0 + 60
        while (t <= t0 + 86_400) {
            val alt = altitudeOfDate(ra, dec, latDeg, lonDeg, t)
            if (prev < 0 && alt >= 0) ups += t
            if (prev >= 0 && alt < 0) downs += t
            prev = alt
            t += 60
        }
        val rise = ups.firstOrNull()
        val set = rise?.let { r -> downs.firstOrNull { it > r } } ?: downs.firstOrNull()
        // Transit: hour angle zero. Sidereal time gains 360.9856° a day on the solar clock.
        val haAtStart = norm360(gmstDeg(t0) + lonDeg - ra)
        val transit = t0 + ((360.0 - haAtStart) % 360.0 / 360.98564736629 * 86_400).toLong()

        val crosses = ups.isNotEmpty() || downs.isNotEmpty()
        val noCrossing = if (altitudes.first() > 0) "Circumpolar" else "Never rises"
        return WireRiseset(
            name = name,
            date = Instant.ofEpochSecond(t0 + 43_200).atOffset(zone).toLocalDate().toString(),
            rise = rise?.let { hhmm(it, zone) } ?: if (crosses) "--:--" else noCrossing,
            set = set?.let { hhmm(it, zone) } ?: if (crosses) "--:--" else noCrossing,
            transit = hhmm(transit, zone),
            altitudes = altitudes,
        )
    }

    /**
     * Seconds the object spends at or above [minAltDeg] between [fromSec] and [toSec], sampled hourly,
     * the way the rig's `astro_search_objects` applies its `minAlt`/`minDuration` filter.
     */
    fun hoursAbove(
        raDeg: Double, decDeg: Double, latDeg: Double, lonDeg: Double,
        fromSec: Long, toSec: Long, minAltDeg: Double,
    ): Int {
        val (ra, dec) = precess(raDeg, decDeg, fromSec)
        var seconds = 0
        var t = fromSec
        while (t < toSec) {
            if (altitudeOfDate(ra, dec, latDeg, lonDeg, t) >= minAltDeg) seconds += 3600
            t += 3600
        }
        return seconds
    }

    private fun hhmm(epochSec: Long, zone: ZoneOffset): String {
        val lt = Instant.ofEpochSecond(epochSec).atOffset(zone)
        return "%02d:%02d".format(lt.hour, lt.minute)
    }
}
