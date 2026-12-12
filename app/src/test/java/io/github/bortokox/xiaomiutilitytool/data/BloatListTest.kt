package io.github.bortokox.xiaomiutilitytool.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BloatListTest {
    private fun read(path: String): String {
        // Gradle runs unit tests from the module directory
        val f = listOf(File(path), File("../$path"), File("app/$path")).first { it.exists() }
        return f.readText()
    }

    @Test
    fun bundledListHasDescriptionsAndImpactsInBothLanguages() {
        val text = read("src/main/assets/bloatlist.json")
        val (entries, _) = BloatList.parse(text)
        assertTrue(entries.size >= 90)
        entries.forEach { e ->
            assertNotNull(e.pkg, e.impact)
            assertTrue(e.pkg, e.description.isNotBlank())
        }
        val raw = org.json.JSONObject(text).getJSONArray("entries")
        for (i in 0 until raw.length()) {
            val o = raw.getJSONObject(i)
            listOf("description_pl", "impact", "impact_pl").forEach { k ->
                assertTrue("${o.getString("pkg")} $k", o.optString(k).isNotBlank())
            }
        }
    }

    @Test
    fun repositoryCopyMatchesBundledCopy() {
        assertEquals(read("src/main/assets/bloatlist.json"), read("../bloatlist.json"))
    }

    @Test
    fun oldFormatWithoutTranslationsStillParses() {
        val (e, _) = BloatList.parse(
            """{"format":"xiaomi-utility-tool-bloatlist","entries":[{"pkg":"com.a.b","name":"A","description":"d","category":"ADS","safety":"RECOMMENDED"}]}"""
        )
        assertEquals("d", e.single().description)
        assertEquals(null, e.single().impact)
    }
}
