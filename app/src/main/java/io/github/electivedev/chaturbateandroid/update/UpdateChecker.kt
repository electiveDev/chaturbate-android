package io.github.electivedev.chaturbateandroid.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException

/** Performs the single network request the updater needs. */
fun interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String>): String
}

/** A non-2xx answer from the GitHub API, reduced to the status and its own `message`. */
class UpdateHttpException(val status: Int, val serverMessage: String?) : IOException(
    "HTTP " + status + (serverMessage?.let { ": " + it } ?: ""),
)

/** Default fetcher: plain HttpURLConnection, no third-party HTTP stack. */
object UrlConnectionFetcher : HttpFetcher {

    /** Upper bound for a server-provided message; response bodies are never echoed whole. */
    private const val MAX_SERVER_MESSAGE = 200

    override suspend fun get(url: String, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            try {
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw UpdateHttpException(status, apiMessage(body))
                }
                body
            } finally {
                connection.disconnect()
            }
        }

    /**
     * Reads only the API's own `message` field from an error body, so an HTML
     * page or an unbounded payload never reaches the user or the logs.
     */
    private fun apiMessage(body: String): String? {
        if (body.isBlank()) return null
        val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
        return sanitize(message)
    }

    private fun sanitize(raw: String?): String? {
        val text = raw.orEmpty()
            .replace(Regex("[\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isEmpty()) return null
        return if (text.length > MAX_SERVER_MESSAGE) text.take(MAX_SERVER_MESSAGE) + "..." else text
    }
}

/** Outcome of an update check, ready to be shown in the UI. */
sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
}

/**
 * Reads published GitHub releases of the project's own repository.
 *
 * No account, token or third-party service is involved: this is the same public
 * endpoint a browser would use, and it is the only network request the app makes
 * outside of the embedded site.
 */
class UpdateChecker(
    private val repository: String,
    private val fetcher: HttpFetcher = UrlConnectionFetcher,
) {

    suspend fun check(currentVersion: String): UpdateCheckResult {
        val current = SemVer.parse(currentVersion)
            ?: return UpdateCheckResult.Failed("Invalid current version: " + currentVersion)
        if (!ReleaseUrls.isRepository(repository)) {
            return UpdateCheckResult.Failed("Invalid repository name")
        }

        val url = "https://api.github.com/repos/" + repository + "/releases?per_page=30"
        val body = try {
            fetcher.get(
                url,
                mapOf(
                    "Accept" to "application/vnd.github+json",
                    "X-GitHub-Api-Version" to "2022-11-28",
                    "User-Agent" to "chaturbate-android-updater",
                ),
            )
        } catch (cancellation: CancellationException) {
            // A closed screen or a lock must not look like a network failure.
            throw cancellation
        } catch (error: Exception) {
            return UpdateCheckResult.Failed(error.message ?: error.javaClass.simpleName)
        }

        val page = ReleaseParser.parsePage(body)
            ?: return UpdateCheckResult.Failed("Unexpected response from GitHub")
        if (page.entries > 0 && page.releases.isEmpty()) {
            // A populated array without a single usable release is not "no update".
            return UpdateCheckResult.Failed("Unexpected response from GitHub")
        }

        // alpha/beta builds keep track of pre-releases, stable builds do not.
        val includePreReleases = current.preRelease.isNotEmpty()
        val releases = page.releases.map { release ->
            release.copy(htmlUrl = ReleaseUrls.resolve(repository, release.tag, release.htmlUrl))
        }
        val update = ReleaseParser.bestUpdate(releases, current, includePreReleases)
            ?: return UpdateCheckResult.UpToDate
        return UpdateCheckResult.UpdateAvailable(update)
    }
}
