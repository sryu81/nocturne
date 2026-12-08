package com.nocturne.session

/**
 * Lenient RA/Dec reading for typed or pasted custom-target coordinates (J2000). Accepts what
 * catalogues and planetarium apps print, with any separators:
 *
 *  - RA: `05 35 17.3`, `5:35:17`, `5h35m17s`, `05h35.3m`, `83.82` or `83.82°` (a bare decimal is
 *    degrees, as SIMBAD and VizieR print it; `5.59h` is hours).
 *  - Dec: `-05 23 28`, `-5:23:28`, `-5°23′28″`, `-5d23m28s`, `-5.39`. `−` (Unicode minus) works.
 *
 * Both return degrees, or null when the text cannot be read or is out of range.
 */
object CoordInput {

    /** A decimal point only; a comma separates ("5,35,17" is three numbers). ".5" reads as 0.5. */
    private val NUMBER = Regex("""\d*\.?\d+""")

    private fun numbers(text: String): List<Double> =
        NUMBER.findAll(text).map { it.value.toDouble() }.toList()

    /** Only digits, separators, signs and unit marks: anything else means this is not a coordinate. */
    private val ALLOWED = Regex("""[\d\s.,:+\-−hmsd°'′’"″]+""", RegexOption.IGNORE_CASE)

    /** A unit letter must follow a number ("5h", "35 m"), so a name like "M42" is not read as minutes. */
    private val STRAY_LETTER = Regex("""(?<![\d\s.,])\s*[hmsd]|^\s*[hmsd]""", RegexOption.IGNORE_CASE)

    private fun readable(s: String) = s.isNotEmpty() && ALLOWED.matches(s) && !STRAY_LETTER.containsMatchIn(s)

    fun parseRa(text: String): Double? {
        val s = text.trim()
        if (!readable(s) || s.startsWith("-") || s.startsWith("−")) return null
        val n = numbers(s)
        val degreeMark = s.contains('°') || s.contains('d', ignoreCase = true)
        val hourMark = s.contains('h', ignoreCase = true)
        return when (n.size) {
            1 -> when {
                hourMark -> n[0].takeIf { it < 24 }?.times(15.0)
                else -> n[0].takeIf { it < 360 } // bare decimal or with °: degrees
            }
            2, 3 -> {
                val (a, m) = n[0] to n[1]
                val sec = n.getOrElse(2) { 0.0 }
                if (m >= 60 || sec >= 60) return null
                val value = a + m / 60.0 + sec / 3600.0
                if (degreeMark && !hourMark) value.takeIf { it < 360 } else value.takeIf { it < 24 }?.times(15.0)
            }
            else -> null
        }
    }

    fun parseDec(text: String): Double? {
        val s = text.trim()
        if (!readable(s) || s.contains('h', ignoreCase = true)) return null
        val negative = s.startsWith("-") || s.startsWith("−")
        val n = numbers(s)
        val magnitude = when (n.size) {
            1 -> n[0]
            2, 3 -> {
                val sec = n.getOrElse(2) { 0.0 }
                if (n[1] >= 60 || sec >= 60) return null
                n[0] + n[1] / 60.0 + sec / 3600.0
            }
            else -> return null
        }
        if (magnitude > 90) return null
        return if (negative) -magnitude else magnitude
    }

    /**
     * Splits RA and Dec pasted together ("05 35 17.3 -05 23 28", "83.82 -5.39"): at the Dec's sign
     * if there is one, else by halving 2, 4 or 6 numbers. Null unless both halves parse.
     */
    fun splitCombined(text: String): Pair<String, String>? {
        val s = text.trim()
        val signAt = Regex("""(?<=[\d.\s"″'′sS])\s*[+\-−]\s*\d""").find(s)?.range?.first
        val (ra, dec) = if (signAt != null && signAt > 0) {
            s.substring(0, signAt).trim() to s.substring(signAt).trim()
        } else {
            val tokens = s.split(Regex("""[\s,]+""")).filter { it.isNotEmpty() }
            if (tokens.size !in setOf(2, 4, 6)) return null
            tokens.take(tokens.size / 2).joinToString(" ") to tokens.drop(tokens.size / 2).joinToString(" ")
        }
        return (ra to dec).takeIf { parseRa(ra) != null && parseDec(dec) != null }
    }

    /** RA as whole seconds of time and Dec as whole arcseconds, rounded (not truncated) with carry. */
    private fun parts(raDeg: Double, decDeg: Double): Pair<LongArray, Pair<Boolean, LongArray>> {
        val raSec = Math.round(((raDeg % 360.0 + 360.0) % 360.0) / 15.0 * 3600.0) % 86_400
        val deSec = Math.round(kotlin.math.abs(decDeg) * 3600.0)
        return longArrayOf(raSec / 3600, raSec / 60 % 60, raSec % 60) to
            ((decDeg < 0 && deSec != 0L) to longArrayOf(deSec / 3600, deSec / 60 % 60, deSec % 60))
    }

    /** The app's stored shape, "05h35m17s -05°23′28″" (what [raDecDegrees] and the Scheduler's raBox/decBox read). */
    fun format(raDeg: Double, decDeg: Double): String {
        val (r, d) = parts(raDeg, decDeg)
        val (neg, a) = d
        return "%02dh%02dm%02ds %s%02d°%02d′%02d″".format(java.util.Locale.ROOT, r[0], r[1], r[2], if (neg) "-" else "+", a[0], a[1], a[2])
    }

    /** Plain, re-typeable fields for editing a stored target: "05 35 17" and "-05 23 28". */
    fun editableFields(raDeg: Double, decDeg: Double): Pair<String, String> {
        val (r, d) = parts(raDeg, decDeg)
        val (neg, a) = d
        return "%02d %02d %02d".format(java.util.Locale.ROOT, r[0], r[1], r[2]) to "%s%02d %02d %02d".format(java.util.Locale.ROOT, if (neg) "-" else "+", a[0], a[1], a[2])
    }
}

/**
 * A custom target saved before the RA/Dec form held one free-text coords field. If that text reads
 * as an RA/Dec pair ([CoordInput.splitCombined]: "05 35 17 -05 23 28", "5h35m17s -5°23′28″",
 * "83.82 -5.39"), it is rewritten in the stored shape, so the target goes by RA/Dec
 * ([placedByPhone]). Anything else (a name, empty text) is left as it was; the row asks for RA/Dec.
 */
fun Target.withReadableCoords(): Target {
    if (!custom || raDecDegrees != null) return this
    // Only forms that can't be misread, since nobody confirms this: sexagesimal (3+3 numbers, or a
    // colon) or text with unit marks. Two bare decimals ("5.59 -5.39") may be hours or degrees;
    // those stay as they were and the row asks for RA/Dec.
    val unambiguous = coords.contains(':') || Regex("""[hmsd°'′"″]""", RegexOption.IGNORE_CASE).containsMatchIn(coords) ||
        Regex("""\d+(?:\.\d+)?""").findAll(coords).count() >= 6
    if (!unambiguous) return this
    val (ra, dec) = CoordInput.splitCombined(coords) ?: return this
    return copy(coords = CoordInput.format(CoordInput.parseRa(ra)!!, CoordInput.parseDec(dec)!!))
}
