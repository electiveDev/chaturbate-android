package io.github.electivedev.chaturbateandroid.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

class UpdateCheckerTest {

    private val releases = """
        [{
          "tag_name": "v0.2.0",
          "html_url": "https://github.com/example/app/releases/tag/v0.2.0",
          "draft": false,
          "prerelease": false
        }]
    """.trimIndent()

    @Test
    fun reportsAvailableUpdate() = runBlocking {
        val checker = UpdateChecker("example/app") { _, _ -> releases }
        val result = checker.check("0.1.0-alpha")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
    }

    @Test
    fun reportsUpToDateWhenLatestIsCurrent() = runBlocking {
        val checker = UpdateChecker("example/app") { _, _ -> releases }
        assertTrue(checker.check("0.2.0") is UpdateCheckResult.UpToDate)
    }

    @Test
    fun reportsFailureInsteadOfThrowing() = runBlocking {
        val checker = UpdateChecker("example/app") { _, _ -> error("offline") }
        assertTrue(checker.check("0.1.0") is UpdateCheckResult.Failed)
    }

    @Test
    fun rejectsInvalidCurrentVersion() = runBlocking {
        val checker = UpdateChecker("example/app") { _, _ -> releases }
        assertTrue(checker.check("not-a-version") is UpdateCheckResult.Failed)
    }

    @Test
    fun requestsSelfHostedApiEndpoint() = runBlocking {
        var requested = ""
        val checker = UpdateChecker("owner/name") { url, _ ->
            requested = url
            "[]"
        }
        checker.check("0.1.0")
        assertTrue(requested, requested.startsWith("https://api.github.com/repos/owner/name/releases"))
    }

    @Test
    fun propagatesCancellationInsteadOfReportingFailure() = runBlocking {
        val thrown = try {
            UpdateChecker("o/r") { _, _ -> throw CancellationException("cancelled") }
                .check("0.1.0")
            null
        } catch (error: CancellationException) {
            error
        }
        assertNotNull(thrown)
    }

    @Test
    fun unexpectedResponsesFailInsteadOfReportingUpToDate() = runBlocking {
        listOf("not json", "{}", "", "[{\"tag_name\":\"nightly\"}]").forEach { body ->
            val checker = UpdateChecker("o/r") { _, _ -> body }
            assertTrue(body, checker.check("0.1.0") is UpdateCheckResult.Failed)
        }
    }

    @Test
    fun emptyReleaseArrayIsUpToDate() = runBlocking {
        val checker = UpdateChecker("o/r") { _, _ -> "[]" }
        assertTrue(checker.check("0.1.0") is UpdateCheckResult.UpToDate)
    }

    @Test
    fun missingHtmlUrlFallsBackToRepositoryTagPage() = runBlocking {
        val body = """[{"tag_name":"v0.9.0","draft":false,"prerelease":false}]"""
        val result = UpdateChecker("o/r") { _, _ -> body }.check("0.1.0")
        val update = result as UpdateCheckResult.UpdateAvailable
        assertEquals("https://github.com/o/r/releases/tag/v0.9.0", update.release.htmlUrl)
    }

    @Test
    fun foreignHtmlUrlIsReplaced() = runBlocking {
        val body = """[
          {"tag_name":"v0.9.0","html_url":"https://github.com.evil.example/o/r/releases/tag/v0.9.0","prerelease":false}
        ]""".trimIndent()
        val result = UpdateChecker("o/r") { _, _ -> body }.check("0.1.0")
        val update = result as UpdateCheckResult.UpdateAvailable
        assertEquals("https://github.com/o/r/releases/tag/v0.9.0", update.release.htmlUrl)
    }

    @Test
    fun ownHtmlUrlIsKept() = runBlocking {
        val url = "https://github.com/o/r/releases/tag/v0.9.0"
        val body = "[{\"tag_name\":\"v0.9.0\",\"html_url\":\"" + url + "\",\"prerelease\":false}]"
        val result = UpdateChecker("o/r") { _, _ -> body }.check("0.1.0")
        val update = result as UpdateCheckResult.UpdateAvailable
        assertEquals(url, update.release.htmlUrl)
    }

    @Test
    fun invalidRepositoryNameFailsBeforeAnyRequest() = runBlocking {
        var requested = false
        val checker = UpdateChecker("not a repository") { _, _ ->
            requested = true
            "[]"
        }
        assertTrue(checker.check("0.1.0") is UpdateCheckResult.Failed)
        assertFalse(requested)
    }
}
