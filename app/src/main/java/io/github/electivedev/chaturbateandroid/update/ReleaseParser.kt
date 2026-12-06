package io.github.electivedev.chaturbateandroid.update

import org.json.JSONArray
import org.json.JSONObject

/** One GitHub release, reduced to what the updater needs. */
data class ReleaseInfo(
    val tag: String,
    val version: SemVer,
    val name: String,
    val htmlUrl: String,
    val body: String,
    val isDraft: Boolean,
    val isPreRelease: Boolean,
)

/**
 * Parses the JSON of `GET /repos/{owner}/{repo}/releases`.
 *
 * Malformed entries are skipped instead of failing the whole check; the public
 * GitHub API is external input and must not be able to crash the updater.
 */
object ReleaseParser {

    fun parseList(json: String): List<ReleaseInfo> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            parseOne(item)
        }
    }

    private fun parseOne(item: JSONObject): ReleaseInfo? {
        val tag = item.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
        val version = SemVer.parse(tag) ?: return null
        val url = item.optString("html_url").takeIf { it.isNotBlank() } ?: return null
        return ReleaseInfo(
            tag = tag,
            version = version,
            name = item.optString("name").ifBlank { tag },
            htmlUrl = url,
            body = item.optString("body"),
            isDraft = item.optBoolean("draft", false),
            isPreRelease = item.optBoolean("prerelease", false) || version.preRelease.isNotEmpty(),
        )
    }

    /**
     * Picks the newest release above [current], ignoring drafts and, unless
     * allowed, pre-releases.
     */
    fun bestUpdate(
        releases: List<ReleaseInfo>,
        current: SemVer,
        includePreReleases: Boolean,
    ): ReleaseInfo? = releases
        .asSequence()
        .filterNot { it.isDraft }
        .filter { includePreReleases || !it.isPreRelease }
        .filter { it.version > current }
        .maxByOrNull { it.version }
}
