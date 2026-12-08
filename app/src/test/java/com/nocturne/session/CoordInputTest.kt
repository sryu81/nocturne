package com.nocturne.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordInputTest {

    // M42: 05h35m17.3s, -05°23′28″ = 83.822083°, -5.391111°
    private val m42Ra = 83.822083
    private val m42Dec = -5.391111

    @Test
    fun raReadsEveryCommonShape() {
        listOf("05 35 17.3", "5:35:17.3", "05h35m17.3s", "5h 35m 17.3s", "05h35.2883m", "  05 35 17.3 ").forEach {
            assertEquals(it, m42Ra, CoordInput.parseRa(it)!!, 1e-3)
        }
        assertEquals(m42Ra, CoordInput.parseRa("83.822083")!!, 1e-6)   // bare decimal: degrees
        assertEquals(m42Ra, CoordInput.parseRa("83.822083°")!!, 1e-6)
        assertEquals(m42Ra, CoordInput.parseRa("5.588139h")!!, 1e-4)   // decimal hours need the h
        assertEquals(10.6847, CoordInput.parseRa("10.6847")!!, 1e-6)   // M31 in degrees is not 10 hours
    }

    @Test
    fun decReadsEveryCommonShape() {
        listOf("-05 23 28", "-5:23:28", "-5°23′28″", "-5°23'28\"", "-5d23m28s", "−05 23 28", "-5.391111").forEach {
            assertEquals(it, m42Dec, CoordInput.parseDec(it)!!, 1e-4)
        }
        assertEquals(62.616667, CoordInput.parseDec("+62 37")!!, 1e-6)
        assertEquals(-0.5, CoordInput.parseDec("-00 30 00")!!, 1e-9)   // the sign survives a zero degree
    }

    @Test
    fun nonsenseAndOutOfRangeAreRejected() {
        listOf("", "abc", "M42", "25 00 00", "12 61 00", "-05 35 17", "400", "1 2 3 4").forEach {
            assertNull(it, CoordInput.parseRa(it))
        }
        listOf("", "north", "91", "+10 75 00", "5h", "1 2 3 4").forEach {
            assertNull(it, CoordInput.parseDec(it))
        }
    }

    @Test
    fun aLeadingPointAndCommasReadAsWritten() {
        assertEquals(-0.5, CoordInput.parseDec("-.5")!!, 1e-9)
        assertEquals((5 + 35 / 60.0 + 17 / 3600.0) * 15, CoordInput.parseRa("5,35,17")!!, 1e-6)   // commas separate
    }

    @Test
    fun storedShapeUsesAsciiDigitsInAnyLocale() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
            assertEquals("05h35m17s -05°23′28″", CoordInput.format(m42Ra, m42Dec))
            assertEquals("05:35:17.3" to "-05:23:28", sexagesimalRaDec(m42Ra, m42Dec))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }

    @Test
    fun pastedPairsSplit() {
        assertEquals("05 35 17.3" to "-05 23 28", CoordInput.splitCombined("05 35 17.3 -05 23 28"))
        assertEquals("83.82" to "-5.39", CoordInput.splitCombined("83.82 -5.39"))
        assertEquals("22 56 48" to "62 37 00", CoordInput.splitCombined("22 56 48 62 37 00"))
        assertEquals("05h35m17s" to "+22°00′52″", CoordInput.splitCombined("05h35m17s +22°00′52″"))
        assertNull(CoordInput.splitCombined("05 35 17"))
    }

    @Test
    fun storedShapeRoundTripsThroughTheTargetAndTheEditor() {
        val coords = CoordInput.format(m42Ra, m42Dec)
        assertEquals("05h35m17s -05°23′28″", coords)
        val t = Target(id = "custom_1", common = "Orion", coords = coords, custom = true)
        val (ra, dec) = t.raDecDegrees!!
        assertEquals(m42Ra, ra, 0.01)
        assertEquals(m42Dec, dec, 0.001)
        assertTrue(t.placedByPhone)
        val (raField, decField) = CoordInput.editableFields(ra, dec)
        assertEquals("05 35 17" to "-05 23 28", raField to decField)
        assertEquals(ra, CoordInput.parseRa(raField)!!, 1e-6)
    }

    @Test
    fun anOldFreeTextTargetStillGoesByName() {
        assertTrue(!Target(id = "custom_2", common = "M 42", coords = "orion somewhere", custom = true).placedByPhone)
    }

    @Test
    fun oldFreeTextTargetsConvertWhenTheTextReadsAsRaDec() {
        val cases = mapOf(
            "05 35 17.3 -05 23 28" to "05h35m17s -05°23′28″",
            "5h35m17s -5°23'28\"" to "05h35m17s -05°23′28″",
            "22 56 48 +62 37 00" to "22h56m48s +62°37′00″",
        )
        for ((old, new) in cases) {
            val t = Target(id = "custom_1", common = "x", coords = old, custom = true).withReadableCoords()
            assertEquals(old, new, t.coords)
            assertTrue(old, t.placedByPhone)
        }
    }

    @Test
    fun unreadableOrAlreadyConvertedTargetsAreLeftAlone() {
        val name = Target(id = "custom_1", common = "M 42", coords = "orion somewhere", custom = true)
        assertEquals(name, name.withReadableCoords())
        val good = Target(id = "custom_2", common = "x", coords = "05h35m17s -05°23′28″", custom = true)
        assertEquals(good, good.withReadableCoords())
        // Two bare decimals could be hours or degrees: not converted, nobody would confirm the guess.
        val bare = Target(id = "custom_3", common = "M 42", coords = "5.59 -5.39", custom = true)
        assertEquals(bare, bare.withReadableCoords())
        val catalog = Target(id = "M 42", common = "M 42", coords = "05 35 17 -05 23 28")
        assertEquals(catalog, catalog.withReadableCoords())   // only custom targets are rewritten
    }
}
