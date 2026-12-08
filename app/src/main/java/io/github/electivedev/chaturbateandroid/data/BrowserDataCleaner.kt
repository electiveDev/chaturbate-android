package io.github.electivedev.chaturbateandroid.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.core.content.ContextCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Deletes the browsing state this app can reach through public APIs.
 *
 * Two paths, chosen by [wipePath] from the runtime WebView feature check:
 *
 * - `WEBKIT`: `WebStorageCompat.deleteBrowsingData` (androidx.webkit 1.13.0+,
 *   feature-detected with `WebViewFeature.isFeatureSupported(DELETE_BROWSING_DATA)`),
 *   documented to delete network cache, cookies and any JavaScript-readable
 *   storage (localStorage/IndexedDB/CacheStorage). Its `doneCallback` is awaited.
 * - `FRAMEWORK`: the framework calls only.
 *
 * The framework calls always run as well: they also cover what the WebKit call
 * does not name (form data, HTTP-auth credentials, history, SSL preferences), and
 * they are the whole wipe on WebViews without DELETE_BROWSING_DATA support.
 *
 * Threading: `CookieManager`, `WebStorage`, `WebViewDatabase`, `WebStorageCompat`
 * and every `WebView` method require a thread with a Looper, so they are all issued
 * on the main thread. Only the asynchronous callbacks are awaited, off the main
 * thread, each bounded by its own timeout.
 *
 * Result semantics (fail closed): [isConfirmed] returns true only when no call
 * threw and every issued callback fired within its timeout. `CookieManager.
 * removeAllCookies` reports "whether any cookies were removed" (AOSP), so a fired
 * callback counts as completed regardless of its Boolean value — `false` means
 * "no cookies were removed" (e.g. none were stored), not a failure. A timeout or
 * an exception means unconfirmed, so callers can fail closed instead of deleting
 * the app lock while session data may still be on disk.
 *
 * Known gap: service workers are not named in the `deleteBrowsingData`
 * documentation ("network cache, cookies, and any JavaScript-readable storage"),
 * and the framework SDK (verified against the public API surface of API 37) has no
 * delete API for service workers, IndexedDB or CacheStorage at all. They hold no
 * session cookie and stay inside the app-private WebView profile; only the system
 * app-storage screen removes the whole profile. See docs/LIMITATIONS.md.
 */
object BrowserDataCleaner {

    /** Upper bound for waiting on the asynchronous cookie removal. */
    private const val COOKIE_TIMEOUT_MS = 5_000L

    /** Upper bound for waiting on the WebKit deleteBrowsingData callback. */
    private const val WEBKIT_TIMEOUT_MS = 10_000L

    /** Which browsing-data deletion path [clear] takes. */
    enum class WipePath { WEBKIT, FRAMEWORK }

    /** Pure decision: WebKit path only when the WebView supports DELETE_BROWSING_DATA. */
    fun wipePath(webKitDeleteSupported: Boolean): WipePath =
        if (webKitDeleteSupported) WipePath.WEBKIT else WipePath.FRAMEWORK

    /**
     * Pure confirmation rule: no error, the cookie callback fired, and — when the
     * WebKit path was taken — its doneCallback fired too. A `false` cookie callback
     * value is not an error; only a missing callback (timeout) or a thrown
     * exception is.
     */
    fun isConfirmed(
        webKitUsed: Boolean,
        webKitCallbackFired: Boolean,
        cookieCallbackFired: Boolean,
        error: Boolean,
    ): Boolean = !error && cookieCallbackFired && (!webKitUsed || webKitCallbackFired)

    /**
     * Deletes cookies (awaiting the removal callback), plus — on the WebKit path —
     * everything `WebStorageCompat.deleteBrowsingData` covers, plus DOM storage,
     * form data, HTTP-auth credentials, cache, history and SSL preferences.
     *
     * @return true only when the wipe is confirmed per [isConfirmed].
     */
    suspend fun clear(context: Context, webView: WebView?): Boolean {

        val path = wipePath(
            WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA),
        )
        val cookieDone = CompletableDeferred<Unit>()
        val webKitDone = CompletableDeferred<Unit>()
        var error = false
        withContext(Dispatchers.Main) {
            runCatching {
                CookieManager.getInstance().removeAllCookies { cookieDone.complete(Unit) }
            }.onFailure { error = true }
            // Inline feature check so lint's RequiresFeature detector sees the guard.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                runCatching {
                    WebStorageCompat.deleteBrowsingData(
                        WebStorage.getInstance(),
                        ContextCompat.getMainExecutor(context),
                    ) { webKitDone.complete(Unit) }
                }.onFailure { error = true }
            }
            runCatching {
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(context).apply {
                    clearFormData()
                    clearHttpAuthUsernamePassword()
                }
                webView?.apply {
                    clearCache(true)
                    clearFormData()
                    clearHistory()
                    clearSslPreferences()
                }
            }.onFailure { error = true }
        }
        val cookieFired = withTimeoutOrNull(COOKIE_TIMEOUT_MS) { cookieDone.await() } != null
        val webKitFired = if (path == WipePath.WEBKIT) {
            withTimeoutOrNull(WEBKIT_TIMEOUT_MS) { webKitDone.await() } != null
        } else {
            true
        }
        val confirmed = isConfirmed(path == WipePath.WEBKIT, webKitFired, cookieFired, error)
        if (confirmed) {
            withContext(Dispatchers.Main) { CookieManager.getInstance().flush() }
        }
        return confirmed
    }

    /** Settings > App > Storage, where the user can wipe the whole WebView profile. */
    fun appStorageSettingsIntent(context: Context) =
        android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
}
