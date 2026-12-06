package io.github.electivedev.chaturbateandroid.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
