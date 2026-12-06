package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StartPageTest {

    @Test
    fun everyStartPageIsOpenedInApp() {
        StartPage.entries.forEach { page ->
            assertTrue(page.url, SitePolicy.decide(page.url) is UrlDecision.Load)
            assertTrue(page.url, page.url.startsWith("https://chaturbate.com/"))
        }
    }

    @Test
    fun followedCamsUsesTheExpectedPath() {
        assertEquals("https://chaturbate.com/", StartPage.HOME.url)
        assertEquals("https://chaturbate.com/followed-cams/", StartPage.FOLLOWED_CAMS.url)
    }
}
