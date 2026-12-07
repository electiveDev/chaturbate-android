package io.github.electivedev.chaturbateandroid.web

/**
 * The only WebView resources this app ever hands to a page.
 *
 * The strings are the documented values of `android.webkit.PermissionRequest`
 * (`RESOURCE_VIDEO_CAPTURE` and `RESOURCE_AUDIO_CAPTURE`). Everything else a page
 * asks for — protected media, MIDI, and any future resource — is refused instead
 * of being forwarded, so the consent dialog can never grant more than the user
 * was asked about.
 */
object WebPermissionResources {

    const val VIDEO_CAPTURE: String = "android.webkit.resource.VIDEO_CAPTURE"
    const val AUDIO_CAPTURE: String = "android.webkit.resource.AUDIO_CAPTURE"

    /** The requested resources this app understands, without duplicates. */
    fun approved(requested: List<String>): List<String> =
        requested.filter { it == VIDEO_CAPTURE || it == AUDIO_CAPTURE }.distinct()
}

/**
 * Whether a pending permission request may be shown and granted right now.
 *
 * Consent is only possible while the app is unlocked and at least one supported
 * resource was requested; everything else is denied.
 */
object PermissionConsent {

    fun isAllowed(hasApprovedResource: Boolean, locked: Boolean): Boolean =
        hasApprovedResource && !locked
}
