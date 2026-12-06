package io.github.electivedev.chaturbateandroid.web

/**
 * The result of looking at a navigation request.
 *
 * The app is a single-site browser: only the site and its subdomains are opened
 * in-app, everything else is handed to the system browser. Anything that is not
 * plain HTTP(S) is refused so a page cannot launch arbitrary intents.
 */
sealed interface UrlDecision {
    /** Load this URL inside the app. */
    data class Load(val url: String) : UrlDecision

    /** Hand this URL to the system browser. */
    data class External(val url: String) : UrlDecision

    /** Refuse the navigation. */
    data object Blocked : UrlDecision
}

/**
 * Central navigation policy. Pure logic so it can be unit tested without Android.
 */
object SitePolicy {

    /** Entry point of the embedded site. */
    const val HOME_URL: String = "https://chaturbate.com/"

    /** The signed-in user's followed cams. */
    const val FOLLOWED_CAMS_URL: String = "https://chaturbate.com/followed-cams/"

    /** Domains that may be rendered in-app. Subdomains are included. */
    val allowedDomains: List<String> = listOf("chaturbate.com")

    /**
     * Decide what to do with [rawUrl]. Relative or malformed URLs are blocked:
     * WebView always hands over absolute URLs, so a relative one means a broken caller.
     */
    fun decide(rawUrl: String?): UrlDecision {
        if (rawUrl.isNullOrBlank()) return UrlDecision.Blocked
        val trimmed = rawUrl.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) return UrlDecision.Blocked

        val scheme = trimmed.substring(0, schemeEnd).lowercase()
        if (scheme != "http" && scheme != "https") return UrlDecision.Blocked

        val host = hostOf(trimmed.substring(schemeEnd + 3)) ?: return UrlDecision.Blocked
        if (!isAllowedHost(host)) return UrlDecision.External(trimmed)

        // Never let the WebView talk cleartext; upgrade instead of failing.
        if (scheme == "http") {
            return UrlDecision.Load("https" + trimmed.substring(schemeEnd))
        }
        return UrlDecision.Load(trimmed)
    }

    /** True for the site itself and any of its subdomains. */
    fun isAllowedHost(host: String?): Boolean {
        val normalized = host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        if (normalized.isEmpty()) return false
        return allowedDomains.any { domain ->
            normalized == domain || normalized.endsWith("." + domain)
        }
    }

    /** Extracts the host from a URL authority, tolerating userinfo, ports and IPv6 brackets. */
    internal fun hostOf(authorityAndPath: String): String? {
        var authority = authorityAndPath
        val end = authority.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (end >= 0) authority = authority.substring(0, end)
        if (authority.isEmpty()) return null

        val at = authority.lastIndexOf('@')
        if (at >= 0) authority = authority.substring(at + 1)

        if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            if (close <= 0) return null
            return authority.substring(1, close)
        }

        val colon = authority.indexOf(':')
        if (colon >= 0) authority = authority.substring(0, colon)
        return authority.ifEmpty { null }
    }
}
