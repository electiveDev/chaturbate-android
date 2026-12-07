package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionDialogTitleTest {

    @Test
    fun cameraOnlyUsesCameraTitle() {
        assertEquals(
            PermissionDialogTitle.CAMERA,
            permissionDialogTitle(wantsCamera = true, wantsMicrophone = false),
        )
    }

    @Test
    fun microphoneOnlyUsesMicrophoneTitle() {
        assertEquals(
            PermissionDialogTitle.MICROPHONE,
            permissionDialogTitle(wantsCamera = false, wantsMicrophone = true),
        )
    }

    @Test
    fun bothResourcesUseCombinedTitle() {
        assertEquals(
            PermissionDialogTitle.CAMERA_AND_MICROPHONE,
            permissionDialogTitle(wantsCamera = true, wantsMicrophone = true),
        )
    }

    @Test
    fun noSupportedResourceFallsBackToCombinedTitle() {
        assertEquals(
            PermissionDialogTitle.CAMERA_AND_MICROPHONE,
            permissionDialogTitle(wantsCamera = false, wantsMicrophone = false),
        )
    }
}
