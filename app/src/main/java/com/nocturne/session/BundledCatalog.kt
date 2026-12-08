package com.nocturne.session

import java.io.InputStream

/**
 * One object from a catalogue packed in the APK (`assets/catalogs/nebulae.tsv`, written by
 * `tools/build_nebula_catalog.py`). [type] is a KStars `SkyObject::TYPE`, so the Plan type chips
 * apply as for the rig's objects. [crossId] is an NGC/IC cross-identification, when the source has one.
 */
data class BundledObject(
    val id: String,
    val aliases: List<String>,
    val type: Int,
    val raDeg: Double,
    val decDeg: Double,
    val sizeArcmin: Double?,
    val crossId: String,
) {
    /** [id] and [aliases] reduced by [searchKey], for matching typed text. */
    internal val keys: List<String> = (listOf(id) + aliases).map(::searchKey)
}

/** Lower-case letters and digits only: "Sh2-155", "sh 2 155" and "SH2155" all become "sh2155". */
internal fun searchKey(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

/**
 * Catalogues KStars on the rig does not carry (it ships OpenNGC only): Sharpless (Sh2), Lynds bright
 * and dark (LBN, LDN), van den Bergh (vdB) and Barnard (B). The rig cannot resolve these names, so
 * their rise/set comes from [LocalSky] and goto goes by RA/Dec (`mount_goto_rade`).
 */
class BundledCatalog(val objects: List<BundledObject>) {

    private val byId = objects.associateBy { it.id }

    fun find(id: String): BundledObject? = byId[id]

    /**
     * Objects whose designation contains the typed [query] (see [searchKey]), optionally of one
     * [type]. Prefix matches first, shortest designation first, so "b33" lists B 33 before B 330.
     * A blank query returns every object (of that type).
     */
    fun search(query: String, type: Int? = null): List<BundledObject> {
        val pool = if (type == null) objects else objects.filter { it.type == type }
        val q = searchKey(query)
        if (q.isEmpty()) return pool
        val (prefix, rest) = pool.filter { o -> o.keys.any { it.contains(q) } }
            .partition { o -> o.keys.any { it.startsWith(q) } }
        return prefix.sortedBy { o -> o.keys.filter { it.startsWith(q) }.minOf { it.length } } + rest
    }

    companion object {
        const val ASSET = "catalogs/nebulae.tsv"

        /** Parses the asset's tab-separated lines; malformed lines are skipped. Size and cross-id may be absent. */
        fun parse(text: String): BundledCatalog = BundledCatalog(
            text.lineSequence().mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 5) return@mapNotNull null
                BundledObject(
                    id = f[0],
                    aliases = f[1].split(';').filter { it.isNotBlank() },
                    type = f[2].toIntOrNull() ?: return@mapNotNull null,
                    raDeg = f[3].toDoubleOrNull() ?: return@mapNotNull null,
                    decDeg = f[4].toDoubleOrNull() ?: return@mapNotNull null,
                    sizeArcmin = f.getOrNull(5)?.toDoubleOrNull(),
                    crossId = f.getOrNull(6)?.trim().orEmpty(),
                )
            }.toList(),
        )

        fun load(input: InputStream): BundledCatalog = input.bufferedReader().use { parse(it.readText()) }
    }
}

/** The Plan row for a bundled object. Coords use the same "HHhMMmSSs ±DD°MM′SS″" shape as the rig's rows. */
internal fun BundledObject.toTarget(riseset: com.nocturne.protocol.WireRiseset?): Target = Target(
    id = id,
    common = crossId,
    coords = "${formatRaHours(raDeg / 15.0)} ${formatDecDegrees(decDeg)}",
    size = sizeArcmin?.let { if (it >= 60) "%.1f°".format(it / 60) else "%.0f′".format(it.coerceAtLeast(1.0)) },
    max = riseset?.altitudes?.maxOrNull()?.let { kotlin.math.round(it).toInt() },
    peak = riseset?.transit,
    bundled = true,
    ra0 = raDeg / 15.0,
    de0 = decDeg,
)

/**
 * RA (degrees) and Dec (degrees) as `mount_goto_rade`'s "HH:MM:SS.s" and "±DD:MM:SS" strings,
 * rounded once at the last digit so no field reads 60.
 */
internal fun sexagesimalRaDec(raDeg: Double, decDeg: Double): Pair<String, String> {
    val raTenths = Math.round(((raDeg / 15.0) % 24.0 + 24.0) % 24.0 * 36_000.0) % (24L * 36_000)
    val ra = "%02d:%02d:%04.1f".format(java.util.Locale.ROOT, raTenths / 36_000, raTenths / 600 % 60, raTenths % 600 / 10.0)
    val deSec = Math.round(kotlin.math.abs(decDeg) * 3600.0)
    val de = "%s%02d:%02d:%02d".format(java.util.Locale.ROOT, if (decDeg < 0) "-" else "+", deSec / 3600, deSec / 60 % 60, deSec % 60)
    return ra to de
}
