package com.phuertay.ploverlookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLookupTest {
    @Test
    fun tomlStackFirstWins() {
        val layers = parseBundleStack(
            """
            # comment
            files = [
              "user.json",
              "jeff-phrasing-contracted.py",
              "lapwing-base.json",
              "Josiah_afterburner.py",
            ]
            """.trimIndent(),
        )
        assertEquals(
            listOf("user.json", "jeff-phrasing-contracted.py", "lapwing-base.json", "Josiah_afterburner.py"),
            layers.map { it.file },
        )
        assertEquals(listOf(false, true, false, true), layers.map { it.python })
        assertEquals(layers.map { it.file }, layers.map { it.name })
    }

    @Test
    fun jsonFilesArray() {
        val layers = parseBundleStack("""{"files":["a.json","b.py"]}""")
        assertEquals(listOf("a.json", "b.py"), layers.map { it.file })
        assertEquals(listOf(false, true), layers.map { it.python })
    }

    @Test
    fun oldTopWinsStillParses() {
        val layers = parseBundleStack(
            """
            {
              "top_wins": [
                {"kind": "map", "file": "user.json", "name": "user.json"},
                {"kind": "engine", "engine": "jeff", "file": "jeff-phrasing-contracted.py", "name": "jeff-phrasing-contracted.py"},
                {"kind": "engine", "engine": "shrimple", "file": "shrimple.yaml", "name": "shrimple.yaml"}
              ]
            }
            """.trimIndent(),
        )
        assertEquals(
            listOf("user.json", "jeff-phrasing-contracted.py", "shrimple.yaml"),
            layers.map { it.file },
        )
        assertEquals(listOf(false, true, true), layers.map { it.python })
        assertEquals("shrimple.py", pythonFileName("shrimple.yaml"))
    }

    @Test
    fun zipOrderWhenStackFileIsMissing() {
        val layers = layersFromNames(
            listOf(
                "user.json",
                "shrimple.yaml",
                "jeff-phrasing-contracted.py",
                "stack.toml",
                "lapwing-base.json",
                "__pycache__/x.pyc",
            ),
        )
        assertEquals(
            listOf("user.json", "jeff-phrasing-contracted.py", "lapwing-base.json"),
            layers.map { it.file },
        )
        assertEquals(listOf(false, true, false), layers.map { it.python })
    }

    @Test
    fun afterburnerParentWalkIncludesEngine() {
        val jeffish = object : Engine {
            override val longestKey = 1
            override fun lookup(strokes: List<String>) =
                if (strokes == listOf("HOEP")) "hope" else null
        }
        val dicts = listOf(
            Dictionary(1, "jeff-phrasing-contracted.py", false, true, 0, 0, "jeff-phrasing-contracted.py"),
            Dictionary(2, "Josiah_afterburner.py", false, true, 0, 0, "Josiah_afterburner.py"),
        )
        val engines = mapOf(1L to jeffish)
        assertEquals(
            "hope",
            hitOnStack("HOEP", dicts, emptyMap(), engines, stopAtId = 2)?.translation,
        )
        assertTrue(isZipBytes(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)))
        assertTrue(isPythonDict("emily-symbols.py"))
        assertTrue(isPythonDict("shrimple.yaml"))
    }
}
