package io.github.electivedev.chaturbateandroid.update

import org.json.JSONArray
import org.json.JSONObject

/** One GitHub release, reduced to what the updater needs. */
data class ReleaseInfo(
    val tag: String,
    val version: SemVer,
    val name: String,
    /** Release page from the API; blank or foreign values are replaced by [ReleaseUrls]. */
    val htmlUrl: String,
    val body: String,
    val isDraft: Boolean,
    val isPreRelease: Boolean,
)

/** Parsed answer of the releases endpoint; [entries] counts the raw array items. */
data class ReleasePage(val entries: Int, val releases: List<ReleaseInfo>)

/**
 * Parses the JSON of `GET /repos/{owner}/{repo}/releases`.
 *
 * Malformed entries are skipped instead of failing the whole check; the public
 * GitHub API is external input and must not be able to crash the updater.
 */
object ReleaseParser {

    fun parsePage(json: String): ReleasePage? {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return null
        val releases = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            parseOne(item)
        }
        return ReleasePage(array.length(), releases)
    }

    /**
     * Convenience for callers that treat an unparsable answer as "no releases".
     * The updater itself uses [parsePage] to tell a broken answer from an empty one.
     */
    fun parseList(json: String): List<ReleaseInfo> = parsePage(json)?.releases.orEmpty()

    private fun parseOne(item: JSONObject): ReleaseInfo? {
        val tag = item.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
        val version = SemVer.parse(tag) ?: return null
        return ReleaseInfo(
            tag = tag,
            version = version,
            name = item.optString("name").ifBlank { tag },
            htmlUrl = item.optString("html_url").trim(),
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
