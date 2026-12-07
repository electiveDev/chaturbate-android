package io.github.electivedev.chaturbateandroid

/**
 * Decides whether leaving the activity should end the task.
 *
 * The temporary runtime-permission UI is a separate system activity. Android
 * reports it through onUserLeaveHint as well, but it must not be treated like
 * Home or Recents.
 */
internal object ActivityLeavePolicy {

    fun shouldQuitOnUserLeaveHint(
        externalActivityStarted: Boolean,
        isFinishing: Boolean,
        runtimePermissionRequestInFlight: Boolean,
    ): Boolean =
        !externalActivityStarted &&
            !isFinishing &&
            !runtimePermissionRequestInFlight
}
