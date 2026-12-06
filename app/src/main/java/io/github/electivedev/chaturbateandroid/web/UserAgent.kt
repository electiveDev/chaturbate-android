package io.github.electivedev.chaturbateandroid.web

/**
 * User agent presented to the site.
 *
 * Android WebView appends the "wv" token and a frozen "Version/4.0" token. Many
 * sites read those as "unsupported in-app browser" and show an upgrade banner,
 * even though the engine is the very Chromium build the banner suggests.
 *
 * Only those two markers are removed; the real Chromium version stays intact.
 * Nothing else about the request is changed.
 */
object UserAgent {

    fun forSite(defaultUserAgent: String): String {
        if (defaultUserAgent.isBlank()) return ""
        return defaultUserAgent
            .replace("; wv", "")
            .replace("Version/4.0 ", "")
            .trim()
    }
}
