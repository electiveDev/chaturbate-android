package io.github.electivedev.chaturbateandroid.update

import java.net.URI

/**
 * Builds and validates release page URLs.
 *
 * `html_url` comes from an external API, so it is only kept when it points at
 * the configured repository on github.com; otherwise the canonical tag page is
 * rebuilt from the repository, which the app itself controls.
 */
object ReleaseUrls {

    private const val HOST = "github.com"
    private val REPOSITORY = Regex("^[A-Za-z0-9][A-Za-z0-9-]*/[A-Za-z0-9._-]+$")

    /** Guards against a repository name that cannot form a safe URL path. */
    fun isRepository(repository: String): Boolean = REPOSITORY.matches(repository)

    /** Canonical page for a tag, e.g. https://github.com/owner/name/releases/tag/v1.0.0 */
    fun tagPage(repository: String, tag: String): String =
        "https://" + HOST + "/" + repository + "/releases/tag/" + tag

    /**
     * Keeps [candidate] only when it is an `https` URL on github.com inside the
     * configured repository; every other value falls back to [tagPage].
     */
    fun resolve(repository: String, tag: String, candidate: String): String {
        val fallback = tagPage(repository, tag)
        val value = candidate.trim()
        if (value.isEmpty()) return fallback
        val uri = runCatching { URI(value) }.getOrNull() ?: return fallback
        if (!uri.scheme.equals("https", ignoreCase = true)) return fallback
        if (!uri.host.equals(HOST, ignoreCase = true)) return fallback
        val prefix = "/" + repository + "/releases/"
        if (!uri.path.orEmpty().startsWith(prefix)) return fallback
        return value
    }
}
