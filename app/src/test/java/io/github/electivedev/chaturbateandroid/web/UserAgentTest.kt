package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentTest {

    private val webViewUa =
        "Mozilla/5.0 (Linux; Android 10; K; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/145.0.0.0 Mobile Safari/537.36"

    @Test
    fun stripsWebViewMarkersAndKeepsEngineVersion() {
        val result = UserAgent.forSite(webViewUa)
        assertEquals(
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/145.0.0.0 Mobile Safari/537.36",
            result,
        )
        assertTrue(result.contains("Chrome/145.0.0.0"))
    }

    @Test
    fun leavesRegularBrowserAgentsUntouched() {
        val chrome =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/145.0.0.0 Mobile Safari/537.36"
        assertEquals(chrome, UserAgent.forSite(chrome))

        val safari =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"
        assertEquals(safari, UserAgent.forSite(safari))
    }

    @Test
    fun isIdempotentAndSafeForOddInputs() {
        val once = UserAgent.forSite(webViewUa)
        assertEquals(once, UserAgent.forSite(once))
        assertEquals("", UserAgent.forSite(""))
        assertEquals("", UserAgent.forSite("   "))
        assertFalse(UserAgent.forSite(webViewUa).contains("; wv"))
        assertFalse(UserAgent.forSite(webViewUa).contains("Version/4.0"))
    }
}
