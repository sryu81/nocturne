package com.nocturne.session

import kotlin.math.abs
import kotlin.math.roundToLong

/** Mount card readouts. Ekos sends every coordinate in degrees, RA included. */

private const val NA = "N/A"

/** `hh:mm:ss`; whole seconds, rolling over at 24 h. */
fun formatRa(degrees: Double?): String {
    if (degrees == null) return NA
    val secs = (((degrees % 360.0) + 360.0) % 360.0 / 15.0 * 3600.0).roundToLong() % 86_400L
    return "%02d:%02d:%02d".format(java.util.Locale.ROOT, secs / 3600, secs / 60 % 60, secs % 60)
}

/** `+dd:mm:ss`. */
fun formatDec(degrees: Double?): String {
    if (degrees == null) return NA
    val secs = (abs(degrees) * 3600.0).roundToLong()
    val sign = if (degrees < 0 && secs != 0L) '-' else '+'
    return "%c%02d:%02d:%02d".format(java.util.Locale.ROOT, sign, secs / 3600, secs / 60 % 60, secs % 60)
}

/** Signed hour angle like Ekos' panel: `+1h23m`, west of the meridian positive. */
fun formatHa(degrees: Double?): String {
    if (degrees == null) return NA
    var d = ((degrees % 360.0) + 360.0) % 360.0
    if (d > 180.0) d -= 360.0
    val mins = (abs(d) / 15.0 * 60.0).roundToLong()
    val sign = if (d < 0 && mins != 0L) '-' else '+'
    return "%c%dh%02dm".format(sign, mins / 60, mins % 60)
}

/** `12.3°`; used for Alt, Az and ZA. */
fun formatDegrees(degrees: Double?): String = degrees?.let { "%.1f°".format(it) } ?: NA

/** Zenith angle: 90° minus altitude. */
fun zenithAngle(altitude: Double?): Double? = altitude?.let { 90.0 - it }

/** J2000 RA hours → "20h59m17s". */
fun formatRaHours(hours: Double): String {
    val h = hours.toInt()
    val remMin = (hours - h) * 60
    val m = remMin.toInt()
    val sec = ((remMin - m) * 60).let { if (it < 0) 0.0 else it }
    return "%02dh%02dm%02ds".format(java.util.Locale.ROOT, h, m, sec.toInt())
}

/** J2000 Dec degrees → "+44°31′44″". */
fun formatDecDegrees(deg: Double): String {
    val sign = if (deg < 0) "-" else "+"
    val a = kotlin.math.abs(deg)
    val d = a.toInt()
    val remMin = (a - d) * 60
    val m = remMin.toInt()
    val sec = ((remMin - m) * 60).let { if (it < 0) 0.0 else it }
    return "$sign%02d°%02d′%02d″".format(java.util.Locale.ROOT, d, m, sec.toInt())
}
