package io.github.electivedev.chaturbateandroid.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parsesPlainAndPrefixedVersions() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("1.2.3"))
        assertEquals(SemVer(1, 2, 3), SemVer.parse("v1.2.3"))
        assertEquals(SemVer(0, 1, 0), SemVer.parse("v0.1.0"))
    }

    @Test
    fun parsesPreReleaseAndIgnoresBuildMetadata() {
        val version = SemVer.parse("1.0.0-rc.1+build.5")
        assertEquals(listOf("rc", "1"), version?.preRelease)
        assertEquals(SemVer(1, 0, 0, listOf("rc", "1")), version)
    }

    @Test
    fun rejectsInvalidVersions() {
        listOf("", "1.2", "1.2.3.4", "v", "1.2.x", "01.2.3", "1.2.3-", "release-1.2.3")
            .forEach { input -> assertNull(input, SemVer.parse(input)) }
        assertNull(SemVer.parse(null))
    }

    @Test
    fun ordersByMajorMinorPatch() {
        assertTrue(SemVer.parse("1.0.0")!! < SemVer.parse("2.0.0")!!)
        assertTrue(SemVer.parse("1.0.0")!! < SemVer.parse("1.1.0")!!)
        assertTrue(SemVer.parse("1.1.9")!! < SemVer.parse("1.1.10")!!)
        assertEquals(0, SemVer.parse("1.2.3")!!.compareTo(SemVer.parse("v1.2.3")!!))
    }

    @Test
    fun preReleaseSortsBelowRelease() {
        assertTrue(SemVer.parse("0.1.0-alpha")!! < SemVer.parse("0.1.0")!!)
        assertTrue(SemVer.parse("1.0.0-alpha")!! < SemVer.parse("1.0.0-alpha.1")!!)
        assertTrue(SemVer.parse("1.0.0-alpha.1")!! < SemVer.parse("1.0.0-alpha.beta")!!)
        assertTrue(SemVer.parse("1.0.0-alpha.beta")!! < SemVer.parse("1.0.0-beta")!!)
        assertTrue(SemVer.parse("1.0.0-beta")!! < SemVer.parse("1.0.0-beta.2")!!)
        assertTrue(SemVer.parse("1.0.0-beta.2")!! < SemVer.parse("1.0.0-beta.11")!!)
        assertTrue(SemVer.parse("1.0.0-beta.11")!! < SemVer.parse("1.0.0-rc.1")!!)
        assertTrue(SemVer.parse("1.0.0-rc.1")!! < SemVer.parse("1.0.0")!!)
    }

    @Test
    fun rendersCanonicalForm() {
        assertEquals("1.2.3", SemVer(1, 2, 3).toString())
        assertEquals("0.1.0-alpha", SemVer(0, 1, 0, listOf("alpha")).toString())
    }
}
