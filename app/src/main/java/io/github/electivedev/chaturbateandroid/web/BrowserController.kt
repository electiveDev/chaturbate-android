package io.github.electivedev.chaturbateandroid.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.webkit.WebViewFeature
import androidx.webkit.WebSettingsCompat
import io.github.electivedev.chaturbateandroid.BuildConfig
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.data.BrowserDataCleaner

/**
 * Owns the single WebView of the app and translates page events into UI state.
 *
 * Deliberately thin: navigation policy lives in [SitePolicy], error mapping in
 * [LoadErrorClassifier], and no JavaScript bridge exists at all.
 */
class BrowserController(
    private val activity: ComponentActivity,
    private val settings: AppSettings,
    private val onExternalUrl: (String) -> Unit,
    private val onNotice: (BrowserNotice) -> Unit,
) {

    val state = BrowserState()

    private val fullscreenHost = FullscreenVideoHost(activity)

    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    var webView: WebView? = null
        private set

    init {
        state.url = settings.startPage.url
    }

    // region WebView lifecycle

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(context: Context, backgroundColor: Int): WebView {
        webView?.let { old ->
            (old.parent as? ViewGroup)?.removeView(old)
            old.destroy()
        }

        val view = WebView(context).apply {
            setBackgroundColor(backgroundColor)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            isVerticalScrollBarEnabled = false
            configureSettings(this)
            webViewClient = createClient()
            webChromeClient = createChromeClient()
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, true)
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            // Keep the site's own theme; the app chrome follows the system theme.
            runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, false) }
        }

        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        webView = view
        view.loadUrl(state.url)
        return view
    }

    private fun configureSettings(view: WebView) {
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            // A media site should start playback without an extra tap.
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            textZoom = 100
            cacheMode = WebSettings.LOAD_DEFAULT
            // Present the real Chromium engine without WebView-only markers,
            // which sites otherwise read as an unsupported browser.
            userAgentString = UserAgent.forSite(WebSettings.getDefaultUserAgent(view.context))
            // Hardened defaults: no local file access, no saved form data.
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            setSaveFormData(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
    }

    fun reload() {
        state.error = null
        webView?.reload()
    }

    fun loadHome() {
        state.error = null
        state.url = settings.startPage.url
        webView?.loadUrl(state.url)
    }

    fun goBack(): Boolean {
        val view = webView ?: return false
        return if (view.canGoBack()) {
            view.goBack()
            true
        } else {
            false
        }
    }

    /** Returns true when the back gesture was consumed in-app. */
    fun handleBack(): Boolean {
        if (exitVideoFullscreen()) return true
        return goBack()
    }

    fun exitVideoFullscreen(): Boolean {
        if (!state.isVideoFullscreen) return false
        hideVideoFullscreen(notifyPage = true)
        return true
    }

    fun onActivityResumed() {
        webView?.onResume()
    }

    fun onActivityPaused() {
        // Leaving the app stops timers and media; Home finishes the task entirely.
        webView?.onPause()
    }

    /**
     * App-lock integration: while locked the page must not keep playing, and
     * the timers are paused so nothing advances behind the authentication
     * screen. The page itself is untouched; it simply continues after unlock.
     */
    fun onLockStateChanged(locked: Boolean) {
        val view = webView ?: return
        if (locked) {
            // Fullscreen video and permission prompts are separate windows above the
            // lock screen. Close them first, so no page content stays visible and no
            // consent is possible while locked.
            if (LockTransition.shouldExitFullscreen(locked, state.isVideoFullscreen)) {
                hideVideoFullscreen(notifyPage = true)
            }
            if (LockTransition.shouldDenyPermissionRequest(locked, state.permissionRequest != null)) {
                state.permissionRequest?.deny()
                state.permissionRequest = null
            }
            view.evaluateJavascript(LockMedia.PAUSE_MEDIA, null)
            view.onPause()
            view.pauseTimers()
        } else {
            view.resumeTimers()
            view.onResume()
        }
    }

    /** Pauses every media element; exposed for the instrumentation test. */
    fun pauseMediaForLock() {
        webView?.evaluateJavascript(LockMedia.PAUSE_MEDIA, null)
    }

    fun clearBrowsingData() {
        BrowserDataCleaner.clear(activity, webView)
        state.error = null
        state.title = null
        state.canGoBack = false
        state.progress = 0
        webView?.loadUrl(settings.startPage.url)
    }

    fun destroy() {
        state.permissionRequest?.deny()
        state.permissionRequest = null
        hideVideoFullscreen(notifyPage = false)
        fullscreenHost.hide()
        webView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        webView = null
    }

    fun saveUrl(): String = state.url

    /** Restores the last visited URL after process death, before the WebView exists. */
    fun restoreUrl(url: String?) {
        if (!url.isNullOrBlank() && SitePolicy.decide(url) is UrlDecision.Load) {
            state.url = url
        }
    }

    // endregion

    // region Clients

    private fun createClient(): WebViewClient = object : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            // Sub-frames (players, payment forms) are the site's business.
            if (!request.isForMainFrame) return false

            return when (val decision = SitePolicy.decide(request.url.toString())) {
                is UrlDecision.Load -> {
                    if (decision.url != request.url.toString()) {
                        view.loadUrl(decision.url)
                        true
                    } else {
                        false
                    }
                }

                is UrlDecision.External -> {
                    onExternalUrl(decision.url)
                    true
                }

                UrlDecision.Blocked -> {
                    onNotice(BrowserNotice.BLOCKED_LINK)
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
            state.isLoading = true
            state.progress = 0
            state.error = null
            url?.let { state.url = it }
            state.canGoBack = view.canGoBack()
        }

        override fun onPageFinished(view: WebView, url: String?) {
            state.isLoading = false
            state.progress = 100
            state.canGoBack = view.canGoBack()
            state.title = view.title
            url?.let { state.url = it }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            state.canGoBack = view.canGoBack()
            url?.let { state.url = it }
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            state.isLoading = false
            state.error = LoadErrorClassifier.fromWebViewError(
                code = error.errorCode,
                description = error.description?.toString(),
                failingUrl = request.url?.toString(),
            )
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse,
        ) {
            if (!request.isForMainFrame) return
            state.isLoading = false
            state.error = LoadErrorClassifier.fromHttpStatus(
                statusCode = errorResponse.statusCode,
                failingUrl = request.url?.toString(),
            )
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: android.net.http.SslError,
        ) {
            // Certificate failures are never bypassed.
            handler.cancel()
            state.isLoading = false
            state.error = LoadError(
                kind = LoadErrorKind.TLS,
                description = error.primaryError.toString(),
                failingUrl = error.url,
            )
        }

        override fun onSafeBrowsingHit(
            view: WebView,
            request: WebResourceRequest,
            threatType: Int,
            callback: SafeBrowsingResponse,
        ) {
            callback.backToSafety(true)
            onNotice(BrowserNotice.SAFE_BROWSING)
        }

        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail,
        ): Boolean {
            // The WebView is unusable now; drop it and let the UI build a new one.
            state.isLoading = false
            state.isVideoFullscreen = false
            state.error = LoadError(
                kind = LoadErrorKind.RENDERER_GONE,
                description = "Renderer crashed",
                failingUrl = state.url,
            )
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
            if (webView === view) webView = null
            state.generation++
            return true
        }
    }

    private fun createChromeClient(): WebChromeClient = object : WebChromeClient() {

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            state.progress = newProgress
            state.isLoading = newProgress < 100
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            state.title = title
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            customViewCallback = callback
            state.isVideoFullscreen = true
            fullscreenHost.show(view)
        }

        override fun onHideCustomView() {
            hideVideoFullscreen(notifyPage = false)
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val origin = request.origin?.toString().orEmpty()
            val host = SitePolicy.host(origin)
            if (host == null || !SitePolicy.isAllowedHost(host)) {
                request.deny()
                return
            }
            // Never prompt for a resource this app cannot hand over deliberately.
            if (WebPermissionResources.approved(request.resources.toList()).isEmpty()) {
                request.deny()
                return
            }
            // Only one request can be pending; answer the previous one explicitly.
            state.permissionRequest?.deny()
            state.permissionRequest = WebPermissionRequest(
                origin = origin.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                resources = request.resources.toList(),
                request = request,
            )
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: android.webkit.GeolocationPermissions.Callback,
        ) {
            // Geolocation is not needed to watch a stream and is denied by default.
            callback.invoke(origin, false, false)
        }

        override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage): Boolean {
            if (BuildConfig.DEBUG) {
                Log.d(LOG_TAG, consoleMessage.message() + " @" + consoleMessage.lineNumber())
            }
            return true
        }
    }

    private fun hideVideoFullscreen(notifyPage: Boolean) {
        if (!state.isVideoFullscreen) {
            fullscreenHost.hide()
            return
        }
        fullscreenHost.hide()
        state.isVideoFullscreen = false
        val callback = customViewCallback
        customViewCallback = null
        if (notifyPage) callback?.onCustomViewHidden()
    }

    // endregion

    private companion object {
        const val LOG_TAG = "BrowserController"
    }
}
