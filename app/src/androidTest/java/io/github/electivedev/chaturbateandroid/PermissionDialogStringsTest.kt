package io.github.electivedev.chaturbateandroid

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionDialogStringsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun permissionTitlesMatchTheRequestedResources() {
        assertEquals(
            "Allow camera?",
            context.getString(R.string.permission_title_camera),
        )
        assertEquals(
            "Allow microphone?",
            context.getString(R.string.permission_title_microphone),
        )
        assertEquals(
            "Allow camera and microphone?",
            context.getString(R.string.permission_title_camera_microphone),
        )
    }
}
