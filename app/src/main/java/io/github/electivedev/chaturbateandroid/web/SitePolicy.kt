package io.github.electivedev.chaturbateandroid.web

import java.net.URI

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
 *
 * URLs are parsed with [java.net.URI] and validated fail-closed: anything a
 * second parser could read differently (backslashes, userinfo, whitespace,
 * control characters, non-ASCII or empty hosts, impossible ports) is refused
 * instead of being guessed at.
 */
object SitePolicy {

    /** Entry point of the embedded site. */
    const val HOME_URL: String = "https://chaturbate.com/"

    /** The signed-in user's followed cams. */
    const val FOLLOWED_CAMS_URL: String = "https://chaturbate.com/followed-cams/"

    /** Domains that may be rendered in-app. Subdomains are included. */
    val allowedDomains: List<String> = listOf("chaturbate.com")

    private val allowedSchemes = setOf("http", "https")

    /**
     * Decide what to do with [rawUrl]. Relative or malformed URLs are blocked:
     * WebView always hands over absolute URLs, so a relative one means a broken caller.
     */
    fun decide(rawUrl: String?): UrlDecision {
        val uri = parse(rawUrl) ?: return UrlDecision.Blocked
        val trimmed = rawUrl.orEmpty().trim()
        val scheme = uri.scheme.lowercase()
        val host = uri.host.orEmpty().trimEnd('.').lowercase()
        val port = uri.port
        if (port != -1 && (port <= 0 || port > 65535)) return UrlDecision.Blocked

        if (!isAllowedHost(host)) {
            // The system browser resolves the URL itself; it is not loaded here.
            return UrlDecision.External(trimmed)
        }

        // Never let the WebView talk cleartext; upgrade instead of failing.
        if (scheme == "http") {
            return UrlDecision.Load("https" + trimmed.substring(4))
        }
        return UrlDecision.Load(trimmed)
    }

    /**
     * The URL to actually load for a remembered or restored value.
     *
     * Anything that is not a plain in-app load - a blocked scheme, an off-site
     * host, a malformed authority - yields [fallback] instead. Used for values
     * that come back from page callbacks (renderer recreation, process death),
     * so a re-created WebView can never load a URL the navigation policy would
     * have refused.
     */
    fun loadOrDefault(rawUrl: String?, fallback: String = HOME_URL): String =
        (decide(rawUrl) as? UrlDecision.Load)?.url ?: fallback

    /**
     * Host of an already validated HTTP(S) URL, or null when it cannot be
     * trusted. Used for the page's camera/microphone origin check.
     */
    fun host(rawUrl: String?): String? =
        parse(rawUrl)?.host?.trimEnd('.')?.lowercase()

    /** True for the site itself and any of its subdomains. */
    fun isAllowedHost(host: String?): Boolean {
        val normalized = host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        if (normalized.isEmpty()) return false
        return allowedDomains.any { domain ->
            normalized == domain || normalized.endsWith("." + domain)
        }
    }

    /**
     * Parses an absolute HTTP(S) URL and returns null unless every component is
     * unambiguous for both this code and the WebView's own parser.
     */
    private fun parse(rawUrl: String?): URI? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // A backslash is a path separator for WHATWG parsers but ordinary text for
        // URI; whitespace and control characters have no place in an HTTP(S) URL.
        if (trimmed.any { it == '\\' || it.isWhitespace() || it.isISOControl() }) return null

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.isAbsolute || uri.isOpaque) return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme !in allowedSchemes) return null
        // "https://user:pw@chaturbate.com/" reads as userinfo here; pages never need it.
        if (uri.rawUserInfo != null) return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        // Bracket hosts (IPv6) never match the domain allowlist; refuse them early.
        if (host.startsWith("[")) return null
        return uri
    }
}
