package io.github.electivedev.chaturbateandroid.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.electivedev.chaturbateandroid.update.UpdatePolicy
import io.github.electivedev.chaturbateandroid.web.StartPage

/** How the app chrome follows the system theme. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Small, local-only settings store.
 *
 * Nothing is uploaded: these values stay in the app's private SharedPreferences.
 * Compose observes the properties, so a change is reflected immediately.
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: ThemeMode by mutableStateOf(readThemeMode())
        private set

    var startPage: StartPage by mutableStateOf(readStartPage())
        private set

    var checkForUpdatesOnStart: Boolean by mutableStateOf(prefs.getBoolean(KEY_UPDATES, true))
        private set

    var disclaimerAccepted: Boolean by mutableStateOf(prefs.getBoolean(KEY_DISCLAIMER, false))
        private set

    var lastUpdateCheck: Long by mutableStateOf(prefs.getLong(KEY_LAST_CHECK, 0L))
        private set

    /** Timestamp before which no automatic check runs again; 0 after a success. */
    var updateRetryAt: Long by mutableLongStateOf(prefs.getLong(KEY_UPDATE_RETRY, 0L))
        private set

    var skippedUpdateVersion: String? by mutableStateOf(prefs.getString(KEY_SKIPPED_VERSION, null))
        private set

    fun selectTheme(mode: ThemeMode) {
        themeMode = mode
        prefs.edit { putString(KEY_THEME, mode.name) }
    }

    fun selectStartPage(page: StartPage) {
        startPage = page
        prefs.edit { putString(KEY_START_PAGE, page.name) }
    }

    fun updateCheckOnStart(enabled: Boolean) {
        checkForUpdatesOnStart = enabled
        prefs.edit { putBoolean(KEY_UPDATES, enabled) }
    }

    fun acceptDisclaimer() {
        disclaimerAccepted = true
        prefs.edit { putBoolean(KEY_DISCLAIMER, true) }
    }

    /** A successful check; it clears the cool-down and starts the 24 h interval. */
    fun recordUpdateSuccess(timestamp: Long) {
        lastUpdateCheck = timestamp
        updateRetryAt = 0L
        prefs.edit {
            putLong(KEY_LAST_CHECK, timestamp)
            putLong(KEY_UPDATE_RETRY, 0L)
        }
    }

    /** A failed automatic check; retried no earlier than one hour later. */
    fun recordUpdateFailure(timestamp: Long) {
        val retryAt = timestamp + UpdatePolicy.FAILURE_RETRY_MS
        updateRetryAt = retryAt
        prefs.edit { putLong(KEY_UPDATE_RETRY, retryAt) }
    }

    fun skipUpdate(version: String) {
        skippedUpdateVersion = version
        prefs.edit { putString(KEY_SKIPPED_VERSION, version) }
    }

    /** Removes every stored preference; used by the forgotten-PIN recovery. */
    fun wipe() {
        prefs.edit { clear() }
        themeMode = ThemeMode.SYSTEM
        startPage = StartPage.HOME
        checkForUpdatesOnStart = true
        disclaimerAccepted = false
        lastUpdateCheck = 0L
        updateRetryAt = 0L
        skippedUpdateVersion = null
    }

    private fun readStartPage(): StartPage {
        val stored = prefs.getString(KEY_START_PAGE, null) ?: return StartPage.HOME
        return runCatching { StartPage.valueOf(stored) }.getOrDefault(StartPage.HOME)
    }

    private fun readThemeMode(): ThemeMode {
        val stored = prefs.getString(KEY_THEME, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(stored) }.getOrDefault(ThemeMode.SYSTEM)
    }

    private companion object {
        const val PREFS_NAME = "app_settings"
        const val KEY_THEME = "theme_mode"
        const val KEY_START_PAGE = "start_page"
        const val KEY_UPDATES = "update_check"
        const val KEY_LAST_CHECK = "last_update_check"
        const val KEY_UPDATE_RETRY = "update_retry_at"
        const val KEY_SKIPPED_VERSION = "skipped_update_version"
        const val KEY_DISCLAIMER = "disclaimer_accepted"
    }
}
