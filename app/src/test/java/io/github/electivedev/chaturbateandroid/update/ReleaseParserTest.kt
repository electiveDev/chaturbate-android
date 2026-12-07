package io.github.electivedev.chaturbateandroid.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseParserTest {

    private val json = """
        [
          {
            "tag_name": "v0.2.0",
            "name": "0.2.0",
            "html_url": "https://github.com/example/app/releases/tag/v0.2.0",
            "body": "Notes",
            "draft": false,
            "prerelease": false
          },
          {
            "tag_name": "v0.3.0-beta.1",
            "html_url": "https://github.com/example/app/releases/tag/v0.3.0-beta.1",
            "draft": false,
            "prerelease": true
          },
          {
            "tag_name": "nightly",
            "html_url": "https://github.com/example/app/releases/tag/nightly",
            "draft": false,
            "prerelease": false
          }
        ]
    """.trimIndent()

    @Test
    fun parsesReleasesAndSkipsUnknownTags() {
        val releases = ReleaseParser.parseList(json)
        assertEquals(2, releases.size)
        assertEquals("v0.2.0", releases[0].tag)
        assertEquals("v0.3.0-beta.1", releases[1].tag)
        assertTrue(releases[1].isPreRelease)
    }

    @Test
    fun malformedJsonYieldsEmptyList() {
        assertTrue(ReleaseParser.parseList("not json").isEmpty())
        assertTrue(ReleaseParser.parseList("").isEmpty())
        assertTrue(ReleaseParser.parseList("{}").isEmpty())
    }

    @Test
    fun stableBuildIgnoresPreReleases() {
        val releases = ReleaseParser.parseList(json)
        val update = ReleaseParser.bestUpdate(releases, SemVer(0, 1, 0), includePreReleases = false)
        assertEquals("v0.2.0", update?.tag)
    }

    @Test
    fun preReleaseBuildSeesPreReleases() {
        val releases = ReleaseParser.parseList(json)
        val update = ReleaseParser.bestUpdate(releases, SemVer(0, 1, 0), includePreReleases = true)
        assertEquals("v0.3.0-beta.1", update?.tag)
    }

    @Test
    fun noUpdateWhenCurrentIsNewest() {
        val releases = ReleaseParser.parseList(json)
        assertNull(ReleaseParser.bestUpdate(releases, SemVer(0, 3, 0), includePreReleases = true))
    }

    @Test
    fun draftsAreIgnored() {
        val withDraft = """
            [{
              "tag_name": "v9.9.9",
              "html_url": "https://github.com/example/app/releases/tag/v9.9.9",
              "draft": true,
              "prerelease": false
            }]
        """.trimIndent()
        val releases = ReleaseParser.parseList(withDraft)
        assertNull(ReleaseParser.bestUpdate(releases, SemVer(0, 1, 0), includePreReleases = true))
    }

    @Test
    fun parsePageRejectsNonArrayResponses() {
        listOf("not json", "", "{}", "{\"message\":\"Not Found\"}").forEach { input ->
            assertNull(input, ReleaseParser.parsePage(input))
        }
    }

    @Test
    fun parsePageCountsEntriesThatWereSkipped() {
        val page = ReleaseParser.parsePage(json)!!
        assertEquals(3, page.entries)
        assertEquals(2, page.releases.size)
    }

    @Test
    fun releaseWithoutHtmlUrlIsParsed() {
        val page = ReleaseParser.parsePage("""[{"tag_name":"v1.0.0"}]""")!!
        assertEquals(1, page.releases.size)
        assertEquals("", page.releases[0].htmlUrl)
    }
}
