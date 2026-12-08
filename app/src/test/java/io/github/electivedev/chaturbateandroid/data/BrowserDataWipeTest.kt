package io.github.electivedev.chaturbateandroid.data

import io.github.electivedev.chaturbateandroid.data.BrowserDataCleaner.WipePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserDataWipeTest {

    @Test
    fun `webkit path is chosen when DELETE_BROWSING_DATA is supported`() {
        assertEquals(WipePath.WEBKIT, BrowserDataCleaner.wipePath(webKitDeleteSupported = true))
    }

    @Test
    fun `framework fallback is chosen when DELETE_BROWSING_DATA is unsupported`() {
        assertEquals(WipePath.FRAMEWORK, BrowserDataCleaner.wipePath(webKitDeleteSupported = false))
    }

    @Test
    fun `confirmed when all callbacks fired and nothing threw`() {
        assertTrue(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = true,
                webKitCallbackFired = true,
                cookieCallbackFired = true,
                error = false,
            ),
        )
    }

    @Test
    fun `framework path does not require a webkit callback`() {
        assertTrue(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = false,
                webKitCallbackFired = false,
                cookieCallbackFired = true,
                error = false,
            ),
        )
    }

    @Test
    fun `webkit timeout is unconfirmed even when cookies completed`() {
        assertFalse(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = true,
                webKitCallbackFired = false,
                cookieCallbackFired = true,
                error = false,
            ),
        )
    }

    @Test
    fun `cookie timeout is unconfirmed even when webkit completed`() {
        assertFalse(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = true,
                webKitCallbackFired = true,
                cookieCallbackFired = false,
                error = false,
            ),
        )
    }

    @Test
    fun `a thrown exception is unconfirmed regardless of callbacks`() {
        assertFalse(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = false,
                webKitCallbackFired = false,
                cookieCallbackFired = true,
                error = true,
            ),
        )
        assertFalse(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = true,
                webKitCallbackFired = true,
                cookieCallbackFired = true,
                error = true,
            ),
        )
    }

    @Test
    fun `a false cookie callback value still counts as completed - false means no cookies were removed`() {
        // CookieManager.removeAllCookies reports "whether any cookies were removed",
        // so the Boolean value is not a failure signal; only the callback firing is.
        // Modelled here by cookieCallbackFired = true with error = false.
        assertTrue(
            BrowserDataCleaner.isConfirmed(
                webKitUsed = false,
                webKitCallbackFired = false,
                cookieCallbackFired = true,
                error = false,
            ),
        )
    }
}
