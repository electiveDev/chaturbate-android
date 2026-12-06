package io.github.electivedev.chaturbateandroid.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Observable state of the embedded browser. */
class BrowserState {

    var title: String? by mutableStateOf(null)

    var url: String by mutableStateOf(SitePolicy.HOME_URL)

    var progress: Int by mutableStateOf(0)

    var isLoading: Boolean by mutableStateOf(false)

    var canGoBack: Boolean by mutableStateOf(false)

    var error: LoadError? by mutableStateOf(null)

    /** Set while a page asks for camera/microphone access. */
    var permissionRequest: WebPermissionRequest? by mutableStateOf(null)


    /** True while the page shows its own native fullscreen video. */
    var isVideoFullscreen: Boolean by mutableStateOf(false)

    /** Incremented when the WebView must be recreated (renderer crash). */
    var generation: Int by mutableStateOf(0)
}
