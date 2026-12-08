package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SitePolicyTest {

    @Test
    fun homePageLoadsInternally() {
        assertEquals(
            UrlDecision.Load("https://chaturbate.com/"),
            SitePolicy.decide("https://chaturbate.com/"),
        )
    }

    @Test
    fun subdomainsLoadInternally() {
        val url = "https://de.chaturbate.com/rooms/example/"
        assertEquals(UrlDecision.Load(url), SitePolicy.decide(url))
    }

    @Test
    fun foreignHostsOpenExternally() {
        assertEquals(
            UrlDecision.External("https://example.org/article"),
            SitePolicy.decide("https://example.org/article"),
        )
    }

    @Test
    fun lookalikeDomainsAreExternal() {
        listOf(
            "https://chaturbate.com.evil.example/",
            "https://notchaturbate.com/",
            "https://chaturbate.co/",
        ).forEach { url ->
            assertTrue(url, SitePolicy.decide(url) is UrlDecision.External)
        }
    }

    @Test
    fun cleartextRequestsAreUpgraded() {
        assertEquals(
            UrlDecision.Load("https://chaturbate.com/rooms/example/"),
            SitePolicy.decide("http://chaturbate.com/rooms/example/"),
        )
    }

    @Test
    fun nonHttpSchemesAreBlocked() {
        listOf(
            "javascript:alert(1)",
            "intent://scan/#Intent;scheme=zxing;end",
            "file:///etc/passwd",
            "content://com.example/data",
            "data:text/html,<h1>x</h1>",
            "mailto:someone@example.org",
        ).forEach { url ->
            assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url))
        }
    }

    @Test
    fun malformedUrlsAreBlocked() {
        listOf("", "   ", "chaturbate.com", "://chaturbate.com", "https://").forEach { url ->
            assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url))
        }
        assertEquals(UrlDecision.Blocked, SitePolicy.decide(null))
    }

    @Test
    fun hostsAreNormalized() {
        assertTrue(SitePolicy.isAllowedHost("CHATURBATE.com"))
        assertTrue(SitePolicy.isAllowedHost("chaturbate.com."))
        assertTrue(SitePolicy.isAllowedHost("sub.chaturbate.com"))
        assertFalse(SitePolicy.isAllowedHost("evil.example"))
        assertFalse(SitePolicy.isAllowedHost("chaturbate.com.evil.example"))
        assertFalse(SitePolicy.isAllowedHost(null))
        assertFalse(SitePolicy.isAllowedHost(""))
    }

    @Test
    fun portsAreKeptAndOutOfRangePortsAreBlocked() {
        assertEquals(
            UrlDecision.Load("https://chaturbate.com:443/rooms/x"),
            SitePolicy.decide("https://chaturbate.com:443/rooms/x"),
        )
        assertEquals(
            UrlDecision.External("https://example.org:8443/article"),
            SitePolicy.decide("https://example.org:8443/article"),
        )
        listOf(
            "https://chaturbate.com:0/",
            "https://chaturbate.com:65536/",
            "https://chaturbate.com:70000/",
            "https://chaturbate.com:notaport/",
        ).forEach { url -> assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url)) }
    }

    @Test
    fun userInfoIsRejectedInsteadOfGuessedAt() {
        listOf(
            "https://user:pw@chaturbate.com:443/rooms/x",
            "https://chaturbate.com@evil.example/",
            "https://chaturbate.com:443@chaturbate.com/",
        ).forEach { url -> assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url)) }
    }

    @Test
    fun backslashesAreRefusedBecauseBrowsersReadThemAsSeparators() {
        listOf(
            "https://evil.example\\@chaturbate.com/",
            "https://evil.example\\.chaturbate.com/",
            "https://chaturbate.com\\evil.example/",
            "https:\\chaturbate.com/",
        ).forEach { url -> assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url)) }
    }

    @Test
    fun idnAndHomographHostsAreNeverTreatedAsTheSite() {
        listOf(
            "https://chaturbаte.com/",
            "https://bücher.example/",
            "https://xn--chaturbate-9db.com/",
        ).forEach { url ->
            assertFalse(url, SitePolicy.decide(url) is UrlDecision.Load)
        }
        assertEquals(
            UrlDecision.External("https://xn--bcher-kva.example/"),
            SitePolicy.decide("https://xn--bcher-kva.example/"),
        )
    }

    @Test
    fun ambiguousOrMalformedAuthoritiesAreBlocked() {
        listOf(
            "https:///path",
            "https://:443/",
            "https://%63haturbate.com/",
            "https://chaturbate.com/%zz",
            "https://chaturbate.com/a b",
            "https://chaturbate.com\\n/",
        ).forEach { url -> assertEquals(url, UrlDecision.Blocked, SitePolicy.decide(url)) }
    }

    @Test
    fun uppercaseSchemeAndTrailingDotStillLoad() {
        assertEquals(
            UrlDecision.Load("HTTPS://CHATURBATE.COM/rooms/x"),
            SitePolicy.decide("HTTPS://CHATURBATE.COM/rooms/x"),
        )
        assertEquals(
            UrlDecision.Load("https://chaturbate.com./rooms/x"),
            SitePolicy.decide("https://chaturbate.com./rooms/x"),
        )
    }

    @Test
    fun hostExtractionForThePermissionOrigin() {
        assertEquals("chaturbate.com", SitePolicy.host("https://chaturbate.com"))
        assertEquals("de.chaturbate.com", SitePolicy.host("https://DE.chaturbate.com/path"))
        assertEquals("evil.example", SitePolicy.host("https://evil.example/"))
        assertNull(SitePolicy.host("https://user@chaturbate.com"))
        assertNull(SitePolicy.host("javascript:alert(1)"))
        assertNull(SitePolicy.host("not a url"))
        assertNull(SitePolicy.host(null))
    }

    @Test
    fun queryAndFragmentSurvive() {
        val url = "https://chaturbate.com/search/?q=test#top"
        assertEquals(UrlDecision.Load(url), SitePolicy.decide(url))
    }

    @Test
    fun loadOrDefaultKeepsAnAllowedUrl() {
        assertEquals(
            "https://chaturbate.com/rooms/example/",
            SitePolicy.loadOrDefault("https://chaturbate.com/rooms/example/", "https://fallback.example/"),
        )
    }

    @Test
    fun loadOrDefaultUpgradesCleartextLikeTheNavigationPolicy() {
        assertEquals(
            "https://chaturbate.com/followed-cams/",
            SitePolicy.loadOrDefault("http://chaturbate.com/followed-cams/", "https://fallback.example/"),
        )
    }

    @Test
    fun loadOrDefaultReplacesOffSiteUrlsWithTheFallback() {
        val fallback = "https://chaturbate.com/"
        assertEquals(fallback, SitePolicy.loadOrDefault("https://evil.example/", fallback))
        assertEquals(fallback, SitePolicy.loadOrDefault("https://chaturbate.com.evil.example/", fallback))
    }

    @Test
    fun loadOrDefaultReplacesBlockedAndMalformedUrlsWithTheFallback() {
        val fallback = "https://chaturbate.com/"
        for (candidate in listOf(
            null,
            "",
            "   ",
            "javascript:alert(1)",
            "intent://chaturbate.com/#Intent;end",
            "file:///sdcard/secret.html",
            "https://chaturbate.com\\@evil.example/",
            "https://user@chaturbate.com/",
            "not a url",
        )) {
            assertEquals("candidate <$candidate>", fallback, SitePolicy.loadOrDefault(candidate, fallback))
        }
    }

    @Test
    fun loadOrDefaultFallsBackToTheSiteHomeByDefault() {
        assertEquals(SitePolicy.HOME_URL, SitePolicy.loadOrDefault("https://evil.example/"))
        assertEquals(SitePolicy.HOME_URL, SitePolicy.loadOrDefault(null))
    }
}
