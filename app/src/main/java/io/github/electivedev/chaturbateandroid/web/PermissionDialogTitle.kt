package io.github.electivedev.chaturbateandroid.web

/** The exact title matching the resources a page asked for. */
enum class PermissionDialogTitle {
    CAMERA,
    MICROPHONE,
    CAMERA_AND_MICROPHONE,
}

fun permissionDialogTitle(
    wantsCamera: Boolean,
    wantsMicrophone: Boolean,
): PermissionDialogTitle = when {
    wantsCamera && wantsMicrophone -> PermissionDialogTitle.CAMERA_AND_MICROPHONE
    wantsCamera -> PermissionDialogTitle.CAMERA
    wantsMicrophone -> PermissionDialogTitle.MICROPHONE
    else -> PermissionDialogTitle.CAMERA_AND_MICROPHONE
}
