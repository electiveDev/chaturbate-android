package io.github.electivedev.chaturbateandroid

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewAssetLoader
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Shared plumbing for fixture tests.
 *
 * Fixtures are served from WebViewAssetLoader under a real https origin, which
 * is what storage and media APIs require; nothing leaves the device.
 */
object WebViewTestHarness {

    const val BASE_URL: String = "https://appassets.androidplatform.net/"
    const val CLIP_URL: String = BASE_URL + "assets/test-clip.mp4"

    private var cachedLoader: WebViewAssetLoader? = null

    private fun assetLoader(context: Context): WebViewAssetLoader {
        cachedLoader?.let { return it }
        return WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
            .also { cachedLoader = it }
    }

    fun newWebView(context: Context): WebView {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var webView: WebView
        instrumentation.runOnMainSync {
            webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = object : WebViewClient() {}
            }
        }
        return webView
    }

    fun load(webView: WebView, html: String, baseUrl: String = BASE_URL): CountDownLatch {
        val latch = CountDownLatch(1)
        val context = webView.context
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            webView.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest,
                ): WebResourceResponse? = assetLoader(context).shouldInterceptRequest(request.url)

                override fun onPageFinished(view: WebView, url: String?) {
                    latch.countDown()
                }
            }
            webView.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", null)
        }
        return latch
    }

    /** Evaluates JS on the UI thread and decodes the JSON-encoded string result. */
    fun evalJson(webView: WebView, script: String, timeoutSeconds: Long = 10): String {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val latch = CountDownLatch(1)
        val result = AtomicReference("")
        instrumentation.runOnMainSync {
            webView.evaluateJavascript(script) { value ->
                result.set(value)
                latch.countDown()
            }
        }
        check(latch.await(timeoutSeconds, TimeUnit.SECONDS)) { "JS did not answer: " + script }
        val raw = result.get()
        return JSONTokener(raw).nextValue() as? String ?: raw
    }

    fun destroy(webView: WebView) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            webView.destroy()
        }
    }
}
