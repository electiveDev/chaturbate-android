package io.github.electivedev.chaturbateandroid

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Proves that the device's WebView really decodes H.264 video and AAC audio,
 * which is the codec pair chaturbate.com uses. The clip is a local fixture, so
 * no account and no live stream are involved.
 */
@RunWith(AndroidJUnit4::class)
class MediaPlaybackFixtureTest {

    @Test
    fun playsLocalH264AacClip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebViewTestHarness.newWebView(context)
        val html = """
            <html><body>
            <video id="v" src="${WebViewTestHarness.CLIP_URL}" playsinline></video>
            <script>
              window.probe = function () {
                var v = document.getElementById('v');
                return JSON.stringify({
                  time: v.currentTime,
                  width: v.videoWidth,
                  paused: v.paused,
                  ready: v.readyState,
                  audioBytes: v.webkitAudioDecodedByteCount || 0,
                  error: v.error ? v.error.code : 0
                });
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
            if (state.optDouble("time") > 0.2 && state.optInt("audioBytes") > 0) break
            Thread.sleep(250)
        }

        WebViewTestHarness.destroy(webView)

        assertEquals("unexpected playable width: " + state, 320, state.optInt("width"))
        assertTrue("video did not advance: " + state, state.optDouble("time") > 0.2)
        assertTrue("video stalled: " + state, !state.optBoolean("paused"))
        assertTrue("no audio frames decoded: " + state, state.optInt("audioBytes") > 0)
        assertEquals("video element reported an error: " + state, 0, state.optInt("error"))
        println("Media fixture playback: " + state)
    }
}
