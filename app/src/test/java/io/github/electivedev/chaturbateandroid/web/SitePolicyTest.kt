package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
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
    fun userInfoAndPortsDoNotConfuseTheHostCheck() {
        assertEquals(
            UrlDecision.Load("https://user:pw@chaturbate.com:443/rooms/x"),
            SitePolicy.decide("https://user:pw@chaturbate.com:443/rooms/x"),
        )
        assertTrue(
            SitePolicy.decide("https://chaturbate.com@evil.example/") is UrlDecision.External,
        )
    }

    @Test
    fun queryAndFragmentSurvive() {
        val url = "https://chaturbate.com/search/?q=test#top"
        assertEquals(UrlDecision.Load(url), SitePolicy.decide(url))
    }
}
