package io.github.electivedev.chaturbateandroid

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.electivedev.chaturbateandroid.web.LockMedia
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * The lock must stop a running video instead of letting it play on behind the
 * authentication screen. Uses the same script the app evaluates.
 */
@RunWith(AndroidJUnit4::class)
class LockMediaPauseTest {

    @Test
    fun lockingPausesAPlayingVideo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebViewTestHarness.newWebView(context)
        val html = """
            <html><body>
            <video id="v" src="${WebViewTestHarness.CLIP_URL}" playsinline></video>
            <script>
              window.probe = function () {
                var v = document.getElementById('v');
                return JSON.stringify({ time: v.currentTime, paused: v.paused });
              };
              document.getElementById('v').play();
            </script>
            </body></html>
        """.trimIndent()

        val loaded = WebViewTestHarness.load(webView, html)
        assertTrue("fixture page did not load", loaded.await(20, TimeUnit.SECONDS))

        var state = JSONObject("{}")
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            state = JSONObject(WebViewTestHarness.evalJson(webView, "window.probe()"))
            if (state.optDouble("time") > 0.2) break
            Thread.sleep(250)
        }
        assertTrue("fixture never started playing: $state", state.optDouble("time") > 0.2)

        WebViewTestHarness.evalJson(webView, LockMedia.PAUSE_MEDIA)
        Thread.sleep(500)
        val after = JSONObject(WebViewTestHarness.evalJson(webView, "window.probe()"))

        WebViewTestHarness.destroy(webView)

        assertTrue("video kept playing after lock: $after", after.optBoolean("paused"))
    }
}
