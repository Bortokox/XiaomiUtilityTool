package io.github.bortokox.xiaomiutilitytool.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReplacementsTest {
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    @Test
    fun everyMappedAppIsInTheBloatListAndAlternativesAreNot() {
        val f = listOf(File("src/main/assets/bloatlist.json"), File("app/src/main/assets/bloatlist.json")).first { it.exists() }
        val (entries, _) = BloatList.parse(f.readText())
        val bloat = entries.map { it.pkg }.toSet()
        Replacements.all().forEach { (pkg, alts) ->
            assertTrue("$pkg not in bloat list", pkg in bloat)
            assertTrue("$pkg has no alternatives", alts.isNotEmpty())
            alts.forEach { a ->
                assertTrue(a.pkg, pkgRe.matches(a.pkg))
                assertFalse("${a.pkg} is itself bloat", a.pkg in bloat)
            }
        }
    }
}
