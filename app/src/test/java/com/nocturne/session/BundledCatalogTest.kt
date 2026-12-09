package com.nocturne.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledCatalogTest {

    private val sample = BundledCatalog.parse(
        """
        Sh2-155	Sh 2-155;SH2 155	5	344.1826	62.6176	60.0
        Sh2-15	Sh 2-15;SH2 15	5	270.0	-20.0
        LBN 331		5	303.3860	47.6524	120.0	NGC 7000
        B 33	Barnard 33	15	85.2206	-2.4658	4.0
        B 330	Barnard 330	15	85.0	-2.0	4.0
        broken line
        """.trimIndent(),
    )

    @Test
    fun parsesLinesAndSkipsMalformedOnes() {
        assertEquals(5, sample.objects.size)
        val sh2 = sample.find("Sh2-155")!!
        assertEquals(listOf("Sh 2-155", "SH2 155"), sh2.aliases)
        assertEquals(60.0, sh2.sizeArcmin!!, 0.0)
        assertNull(sample.find("Sh2-15")!!.sizeArcmin)
        assertEquals("NGC 7000", sample.find("LBN 331")!!.crossId)
    }

    @Test
    fun matchesIgnoringSpacesDashesAndCase() {
        listOf("Sh2-155", "sh2 155", "SH 2-155", "sh2155").forEach { q ->
            assertTrue(q, sample.search(q).any { it.id == "Sh2-155" })
        }
        assertTrue(sample.search("Barnard 33").first().id == "B 33")
    }

    @Test
    fun prefixMatchesComeFirstShortestFirst() {
        assertEquals(listOf("B 33", "B 330"), sample.search("b33").map { it.id })
        assertEquals(listOf("Sh2-15", "Sh2-155"), sample.search("sh2 15").map { it.id })
    }

    @Test
    fun typeLimitsTheMatches() {
        assertEquals(listOf("B 33", "B 330"), sample.search("", type = 15).map { it.id })
        assertTrue(sample.search("b33", type = 5).isEmpty())
    }

    @Test
    fun rowsLookLikeTheRigsRows() {
        val t = sample.find("LBN 331")!!.toTarget(riseset = null)
        assertTrue(t.bundled)
        assertEquals("LBN 331 — NGC 7000", t.displayName)
        assertEquals("LBN 331", t.realLookupName)
        assertEquals("2.0°", t.size)
        assertEquals(303.3860, t.raDecDegrees!!.first, 1e-6)
        assertEquals("Sh2-155", sample.find("Sh2-155")!!.toTarget(null).displayName)
    }

    /** 2026-12-08: a pushed Sh2-230 job saved into `Nocturne/Unnamed` (blank cross-id was the folder). */
    @Test
    fun captureFolderIsTheCatalogueIdEvenWithoutCrossId() {
        val t = sample.find("Sh2-155")!!.toTarget(null)
        assertEquals("", t.common)
        assertEquals("Sh2-155", CaptureLayout.targetFolder(t.realLookupName))
        assertEquals("LBN_331", CaptureLayout.targetFolder(sample.find("LBN 331")!!.toTarget(null).realLookupName))
    }

    @Test
    fun gotoStringsAreSexagesimal() {
        assertEquals("22:56:43.8" to "+62:37:03", sexagesimalRaDec(344.1826, 62.6176))
        assertEquals("05:40:52.9" to "-02:27:57", sexagesimalRaDec(85.2206, -2.4658))
        // Rounding must carry instead of printing 60.
        assertEquals("00:00:00.0" to "+00:00:00", sexagesimalRaDec(359.99999, 0.0))
    }

    @Test
    fun theShippedAssetHasEveryCatalogue() {
        val cat = File("src/main/assets/${BundledCatalog.ASSET}").inputStream().use(BundledCatalog::load)
        val counts = cat.objects.groupingBy { it.id.takeWhile { c -> c.isLetter() } }.eachCount()
        assertEquals(313, counts["Sh"])
        assertEquals(1125, counts["LBN"])
        assertEquals(158, counts["vdB"])
        assertEquals(349, counts["B"])
        assertTrue((counts["LDN"] ?: 0) > 1700)
        assertEquals(cat.objects.size, cat.objects.map { it.id }.toSet().size)
        assertTrue(cat.search("Sh2-155").first().id == "Sh2-155")
    }
}
