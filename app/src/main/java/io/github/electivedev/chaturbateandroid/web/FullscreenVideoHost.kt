package io.github.electivedev.chaturbateandroid.web

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hosts the view a page hands over for HTML5 fullscreen playback.
 *
 * The overlay lives above the Compose tree, which keeps the WebView alive and
 * its video surface attached while the page switches to native fullscreen.
 */
class FullscreenVideoHost(private val activity: ComponentActivity) {

    private var container: FrameLayout? = null
    private var videoView: View? = null

    val isShowing: Boolean
        get() = videoView != null

    fun show(view: View) {
        if (isShowing) hide()

        (view.parent as? ViewGroup)?.removeView(view)

        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        root.addView(
            view,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        (activity.findViewById<ViewGroup>(android.R.id.content)).addView(root)
        container = root
        videoView = view
        hideSystemBars()
    }

    fun hide() {
        videoView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
        }
        container?.let { root ->
            (root.parent as? ViewGroup)?.removeView(root)
        }
        videoView = null
        container = null
        showSystemBars()
    }

    fun hideSystemBars() {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun showSystemBars() {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }
}
