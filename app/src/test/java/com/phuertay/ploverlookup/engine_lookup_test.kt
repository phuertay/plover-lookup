package com.phuertay.ploverlookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLookupTest {
    @Test
    fun jeffSwrStarEgIsImNotGoing() {
        val engine = JeffEngine(resource("jeff_tables.json"))
        val text = engine.lookup(listOf("SWR*EG"))
        assertNotNull(text)
        assertTrue(text!!.contains("'"))
        assertTrue(text.contains("I") || text.contains("going"))
        assertEquals(listOf("SWR*EG"), engine.reverse(text.trim()))
    }

    @Test
    fun emilySkwhfrIsExclamation() {
        val engine = EmilyEngine(resource("emily_tables.json"))
        val text = engine.lookup(listOf("SKWHFR"))
        assertNotNull(text)
        assertTrue(text!!.contains("!"))
    }

    @Test
    fun harriHashHrgIsEleven() {
        val engine = HarriEngine(resource("harri_tables.json"))
        assertEquals("11", engine.lookup(listOf("#H-RG")))
        assertTrue(engine.reverse("11").contains("#H-RG"))
    }

    @Test
    fun shrimpleKwrShrIsSl() {
        val engine = ShrimpleEngine(resource("shrimple.yaml"))
        assertEquals("sl", engine.lookup(listOf("KWR", "SHR")))
    }

    @Test
    fun afterburnerHopePlusDzIsHoping() {
        val parents = ParentMaps { stroke -> if (stroke == "HOEP") "hope" else null }
        val engine = AfterburnerEngine(resource("afterburner_tables.json"), parents)
        assertEquals("hoping", engine.lookup(listOf("HOEPDZ")))
        assertEquals("hope to hope", engine.lookup(listOf("HOEP", "STOZ")))
    }

    @Test
    fun afterburnerParentWalkIncludesEngine() {
        val jeffish = object : Engine {
            override val longestKey = 1
            override fun lookup(strokes: List<String>) =
                if (strokes == listOf("HOEP")) "hope" else null
        }
        val dicts = listOf(
            Dictionary(1, "jeff-phrasing-contracted.py", false, true, 0, 0, "jeff"),
            Dictionary(2, "Josiah_afterburner.py", false, true, 0, 0, "afterburner"),
        )
        val engines = mapOf(1L to jeffish)
        assertEquals(
            "hope",
            hitOnStack("HOEP", dicts, emptyMap(), engines, stopAtId = 2)?.translation,
        )
        val afterburner = AfterburnerEngine(resource("afterburner_tables.json")) { stroke ->
            hitOnStack(stroke, dicts, emptyMap(), engines, stopAtId = 2)?.translation
        }
        assertEquals("hoping", afterburner.lookup(listOf("HOEPDZ")))
    }

    @Test
    fun bundleStackListsFirmwareEngines() {
        val layers = parseBundleStack(resource("stack.json"))
        assertEquals(
            listOf("shrimple", "jeff", "emily", "harri", "afterburner"),
            layers.mapNotNull { it.engine },
        )
        val maps = layers.filter { it.kind == "map" }
        assertEquals(maps.map { it.file }, maps.map { it.name })
        assertTrue(maps.none { "," in it.name })
        assertTrue(isZipBytes(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)))
    }

    private fun resource(name: String): String {
        val stream = javaClass.classLoader!!.getResourceAsStream(name)
            ?: error("missing test resource $name")
        return stream.reader().readText()
    }
}
