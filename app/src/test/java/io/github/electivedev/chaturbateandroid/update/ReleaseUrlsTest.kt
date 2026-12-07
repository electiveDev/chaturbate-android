package io.github.electivedev.chaturbateandroid.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseUrlsTest {

    private val repository = "electiveDev/chaturbate-android"
    private val tag = "v1.2.3"
    private val fallback = "https://github.com/electiveDev/chaturbate-android/releases/tag/v1.2.3"

    @Test
    fun buildsCanonicalTagPage() {
        assertEquals(fallback, ReleaseUrls.tagPage(repository, tag))
    }

    @Test
    fun keepsUrlOfTheConfiguredRepository() {
        assertEquals(fallback, ReleaseUrls.resolve(repository, tag, fallback))
    }

    @Test
    fun replacesForeignOrUnsafeUrls() {
        listOf(
            "",
            "   ",
            "not a url",
            "http://github.com/electiveDev/chaturbate-android/releases/tag/v1.2.3",
            "https://github.com.evil.example/electiveDev/chaturbate-android/releases/tag/v1.2.3",
            "https://github.com@evil.example/electiveDev/chaturbate-android/releases/tag/v1.2.3",
            "https://gitlab.com/electiveDev/chaturbate-android/releases/tag/v1.2.3",
            "https://github.com/other/project/releases/tag/v1.2.3",
            "javascript:alert(1)",
        ).forEach { candidate ->
            assertEquals(candidate, fallback, ReleaseUrls.resolve(repository, tag, candidate))
        }
    }

    @Test
    fun validatesRepositoryFormat() {
        assertTrue(ReleaseUrls.isRepository("electiveDev/chaturbate-android"))
        listOf("", "owner", "owner/", "/name", "own er/name", "owner/na me", "owner/name/extra")
            .forEach { assertFalse(it, ReleaseUrls.isRepository(it)) }
    }
}
