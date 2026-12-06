package io.github.electivedev.chaturbateandroid

import android.content.Context
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Checks the persistence primitives behind a signed-in session: cookies and
 * DOM storage survive a WebView being destroyed and recreated, which is what
 * happens when the user restarts the app. No account is needed for this test.
 */
@RunWith(AndroidJUnit4::class)
class SessionPersistenceFixtureTest {

    private val origin = "https://chaturbate.com/"

    @Test
    fun cookiesAndDomStorageSurviveWebViewRecreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.removeAllCookies(null)
        cookies.flush()

        val first = WebViewTestHarness.newWebView(context)
        assertTrue(
            "fixture page did not load",
            WebViewTestHarness.load(first, "<html><body>store</body></html>", origin)
                .await(20, TimeUnit.SECONDS),
        )
        WebViewTestHarness.evalJson(
            first,
            """
            (function () {
              document.cookie = 'fixture_session=abc123; path=/; max-age=3600';
              localStorage.setItem('fixture_key', 'persisted');
              return JSON.stringify({ ok: true });
            })()
            """.trimIndent(),
        )
        WebViewTestHarness.destroy(first)

        val second = WebViewTestHarness.newWebView(context)
        assertTrue(
            "fixture page did not reload",
            WebViewTestHarness.load(second, "<html><body>read</body></html>", origin)
                .await(20, TimeUnit.SECONDS),
        )
        val state = JSONObject(
            WebViewTestHarness.evalJson(
                second,
                "JSON.stringify({ cookie: document.cookie, stored: localStorage.getItem('fixture_key') })",
            ),
        )
        WebViewTestHarness.destroy(second)
        cookies.removeAllCookies(null)

        assertTrue("cookie did not persist: " + state, state.optString("cookie").contains("fixture_session=abc123"))
        assertEquals("DOM storage did not persist: " + state, "persisted", state.optString("stored"))
        println("Session fixture: " + state)
    }
}
