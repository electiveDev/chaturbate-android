package io.github.electivedev.chaturbateandroid.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase

/**
 * Deletes the browsing state this app can reach through public Android APIs.
 *
 * Known gap: service workers, IndexedDB and CacheStorage are owned by the
 * WebView's internal profile and have no public delete API before Android 14.
 * The settings screen therefore also links to the system app-storage screen,
 * which removes everything. See docs/LIMITATIONS.md.
 */
object BrowserDataCleaner {

    fun clear(context: Context, webView: WebView?) {
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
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
    }

    /** Settings > App > Storage, where the user can wipe the whole WebView profile. */
    fun appStorageSettingsIntent(context: Context) =
        android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
}
