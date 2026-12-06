package io.github.electivedev.chaturbateandroid.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Performs the single network request the updater needs. */
fun interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String>): String
}

/** Default fetcher: plain HttpURLConnection, no third-party HTTP stack. */
object UrlConnectionFetcher : HttpFetcher {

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
                    throw IOException("HTTP " + status + " for " + url)
                }
                body
            } finally {
                connection.disconnect()
            }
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

        val url = "https://api.github.com/repos/" + repository + "/releases?per_page=30"
        val body = runCatching {
            fetcher.get(
                url,
                mapOf(
                    "Accept" to "application/vnd.github+json",
                    "X-GitHub-Api-Version" to "2022-11-28",
                    "User-Agent" to "chaturbate-android-updater",
                ),
            )
        }.getOrElse { error ->
            return UpdateCheckResult.Failed(error.message ?: "Network error")
        }

        val releases = ReleaseParser.parseList(body)
        if (releases.isEmpty()) return UpdateCheckResult.UpToDate

        // alpha/beta builds keep track of pre-releases, stable builds do not.
        val includePreReleases = current.preRelease.isNotEmpty()
        val update = ReleaseParser.bestUpdate(releases, current, includePreReleases)
            ?: return UpdateCheckResult.UpToDate
        return UpdateCheckResult.UpdateAvailable(update)
    }
}
