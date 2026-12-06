package io.github.electivedev.chaturbateandroid

import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Asks the device's WebView which streaming features it actually supports.
 *
 * These checks describe the engine, not the site: HLS playback on chaturbate.com
 * is driven by the page's own player (MediaSource + hls.js), so MSE support is
 * the capability that matters. The page is loaded under an https origin because
 * storage APIs are origin-bound and unavailable on about:blank.
 */
@RunWith(AndroidJUnit4::class)
class WebEngineCapabilitiesTest {

    @Test
    fun reportsMediaAndWebRtcCapabilities() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val latch = CountDownLatch(1)
        var result = ""

        instrumentation.runOnMainSync {
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript(SCRIPT) { value ->
                        result = value
                        latch.countDown()
                    }
                }
            }
            webView.loadDataWithBaseURL(
                "https://chaturbate.com/",
                "<html><body>capability probe</body></html>",
                "text/html",
                "utf-8",
                null,
            )
        }

        assertTrue("WebView did not answer", latch.await(30, TimeUnit.SECONDS))
        val decoded = JSONTokener(result).nextValue() as? String ?: result
        val json = JSONObject(decoded)
        assertTrue("HTML5 video missing", json.optBoolean("video"))
        assertTrue("MediaSource missing", json.optBoolean("mediaSource"))
        assertTrue("WebRTC missing", json.optBoolean("webRtc"))
        assertTrue("DOM storage unusable", json.optBoolean("localStorage"))
        println("WebView capabilities: " + json)
    }

    private companion object {
        const val SCRIPT = """
            (function () {
              var v = document.createElement('video');
              return JSON.stringify({
                video: typeof v.canPlayType === 'function',
                nativeHls: v.canPlayType('application/vnd.apple.mpegurl') !== '',
                mediaSource: typeof window.MediaSource !== 'undefined',
                hlsJsMse: typeof window.MediaSource !== 'undefined' &&
                  MediaSource.isTypeSupported('video/mp4; codecs="avc1.42E01E,mp4a.40.2"'),
                webRtc: typeof window.RTCPeerConnection !== 'undefined',
                mediaDevices: !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia),
                legacyGetUserMedia: !!(navigator.getUserMedia || navigator.webkitGetUserMedia),
                mediaRecorder: typeof window.MediaRecorder !== 'undefined',
                webGl: (function () {
                  try {
                    return !!document.createElement('canvas').getContext('webgl2');
                  } catch (e) { return false; }
                })(),
                indexedDb: typeof window.indexedDB !== 'undefined',
                localStorage: (function () {
                  try { localStorage.setItem('t', '1'); localStorage.removeItem('t'); return true; } catch (e) { return false; }
                })(),
                webSockets: typeof window.WebSocket !== 'undefined',
                userAgent: navigator.userAgent
              });
            })();
        """
    }
}
