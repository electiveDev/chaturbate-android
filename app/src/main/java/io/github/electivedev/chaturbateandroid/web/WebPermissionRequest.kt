package io.github.electivedev.chaturbateandroid.web

import android.webkit.PermissionRequest
import java.util.concurrent.atomic.AtomicBoolean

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

    /** Only camera and microphone are ever granted; other resources are dropped. */
    val approvedResources: List<String> = WebPermissionResources.approved(resources)

    /** A WebView request may only be answered once, e.g. lock and callback may both deny. */
    private val answered = AtomicBoolean(false)

    val wantsCamera: Boolean = approvedResources.contains(WebPermissionResources.VIDEO_CAPTURE)

    val wantsMicrophone: Boolean = approvedResources.contains(WebPermissionResources.AUDIO_CAPTURE)

    fun grant() {
        if (!answered.compareAndSet(false, true)) return
        if (approvedResources.isEmpty()) {
            request.deny()
        } else {
            request.grant(approvedResources.toTypedArray())
        }
    }

    fun deny() {
        if (answered.compareAndSet(false, true)) request.deny()
    }
}
