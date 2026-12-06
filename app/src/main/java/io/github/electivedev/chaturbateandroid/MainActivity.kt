package io.github.electivedev.chaturbateandroid

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    private var isInPip by mutableStateOf(false)
    private var browserVisible = false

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
                    isInPictureInPicture = isInPip,
                    onEnterPictureInPicture = { enterPip() },
                    onBrowserVisibleChanged = { visible -> updateBrowserVisible(visible) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        controller.onActivityResumed()
        updatePipParams()
    }

    override fun onPause() {
        super.onPause()
        controller.onActivityPaused(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        controller.destroy()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_URL, controller.saveUrl())
        super.onSaveInstanceState(outState)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12+ enters PiP itself through setAutoEnterEnabled.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            if (settings.autoPictureInPicture && settings.disclaimerAccepted && browserVisible) {
                enterPip()
            }
        }
    }

    private fun updateBrowserVisible(visible: Boolean) {
        if (browserVisible == visible) return
        browserVisible = visible
        updatePipParams()
    }

    private fun updatePipParams() {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(
                settings.autoPictureInPicture && settings.disclaimerAccepted && browserVisible,
            )
        }
        runCatching { setPictureInPictureParams(builder.build()) }
    }

    private fun enterPip() {
        if (isInPictureInPictureMode) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    private fun openExternally(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure { messageBus.show(getString(R.string.notice_no_app_for_link)) }
    }

    private companion object {
        const val STATE_URL = "browser_url"
    }
}
