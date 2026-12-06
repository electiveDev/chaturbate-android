package io.github.electivedev.chaturbateandroid.web

import android.webkit.PermissionRequest

/**
 * A camera/microphone request coming from the embedded page.
 *
 * The app asks the user first, then requests the matching Android runtime
 * permissions, and only then forwards the grant to the page. Denying always
 * answers the page, so a request can never be left hanging.
 */
class WebPermissionRequest(
    val origin: String,
    val resources: List<String>,
    private val request: PermissionRequest,
) {

    val wantsCamera: Boolean = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)

    val wantsMicrophone: Boolean = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)

    fun grant() {
        request.grant(request.resources)
    }

    fun deny() {
        request.deny()
    }
}
