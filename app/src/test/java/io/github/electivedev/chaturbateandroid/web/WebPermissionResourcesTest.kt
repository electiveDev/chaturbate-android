package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPermissionResourcesTest {

    private val video = WebPermissionResources.VIDEO_CAPTURE
    private val audio = WebPermissionResources.AUDIO_CAPTURE

    @Test
    fun `constants match the documented webview resource names`() {
        assertEquals("android.webkit.resource.VIDEO_CAPTURE", video)
        assertEquals("android.webkit.resource.AUDIO_CAPTURE", audio)
    }

    @Test
    fun `camera and microphone are approved`() {
        assertEquals(listOf(video, audio), WebPermissionResources.approved(listOf(video, audio)))
        assertEquals(listOf(video), WebPermissionResources.approved(listOf(video)))
        assertEquals(listOf(audio), WebPermissionResources.approved(listOf(audio)))
    }

    @Test
    fun `unknown resources are dropped`() {
        val requested = listOf(
            video,
            "android.webkit.resource.MIDI_SYSEX",
            "android.webkit.resource.PROTECTED_MEDIA_ID",
            "android.webkit.resource.SOMETHING_NEW",
        )

        assertEquals(listOf(video), WebPermissionResources.approved(requested))
    }

    @Test
    fun `duplicates are collapsed`() {
        assertEquals(
            listOf(video, audio),
            WebPermissionResources.approved(listOf(video, video, audio, audio)),
        )
    }

    @Test
    fun `nothing supported yields an empty approval`() {
        assertTrue(WebPermissionResources.approved(emptyList()).isEmpty())
        assertTrue(
            WebPermissionResources.approved(listOf("android.webkit.resource.MIDI_SYSEX")).isEmpty(),
        )
    }
}
