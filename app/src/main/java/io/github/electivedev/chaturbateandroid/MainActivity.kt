package io.github.electivedev.chaturbateandroid

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.ui.AppRoot
import io.github.electivedev.chaturbateandroid.ui.MessageBus
import io.github.electivedev.chaturbateandroid.ui.theme.ChaturbateAndroidTheme
import io.github.electivedev.chaturbateandroid.web.BrowserController
import io.github.electivedev.chaturbateandroid.web.BrowserNotice

class MainActivity : ComponentActivity() {

    private lateinit var settings: AppSettings
    private lateinit var controller: BrowserController
    private val messageBus = MessageBus()

    /** Set while an external browser/app is opened, so that is not treated as leaving. */
    private var externalActivityStarted = false

    /** Set when the user leaves with Home/Recents: the task and process end. */
    private var quitRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        settings = AppSettings(applicationContext)
        controller = BrowserController(
            activity = this,
            settings = settings,
            onExternalUrl = { url -> openExternally(url) },
            onNotice = { notice ->
                val text = when (notice) {
                    BrowserNotice.BLOCKED_LINK -> R.string.notice_blocked_link
                    BrowserNotice.SAFE_BROWSING -> R.string.notice_safe_browsing
                }
                messageBus.show(getString(text))
            },
        )
        controller.restoreUrl(savedInstanceState?.getString(STATE_URL))

        setContent {
            ChaturbateAndroidTheme(themeMode = settings.themeMode) {
                AppRoot(
                    controller = controller,
                    settings = settings,
                    messageBus = messageBus,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        externalActivityStarted = false
        controller.onActivityResumed()
    }

    override fun onPause() {
        super.onPause()
        controller.onActivityPaused()
    }

    override fun onDestroy() {
        controller.destroy()
        super.onDestroy()
        if (quitRequested) {
            // Home means quit: no cached WebView, no background audio.
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_URL, controller.saveUrl())
        super.onSaveInstanceState(outState)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home or Recents: stop playback and remove the task instead of keeping
        // the page (or a small window) alive in the background.
        if (externalActivityStarted || isFinishing) return
        quitRequested = true
        finishAndRemoveTask()
    }

    private fun openExternally(url: String) {
        externalActivityStarted = true
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure {
                externalActivityStarted = false
                messageBus.show(getString(R.string.notice_no_app_for_link))
            }
    }

    private companion object {
        const val STATE_URL = "browser_url"
    }
}
