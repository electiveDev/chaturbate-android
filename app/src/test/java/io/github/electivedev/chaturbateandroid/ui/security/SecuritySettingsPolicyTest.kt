package io.github.electivedev.chaturbateandroid.ui.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecuritySettingsPolicyTest {

    @Test
    fun `changing the auto-lock interval asks for the existing pin`() {
        assertTrue(autoLockRequiresVerification(hasPin = true))
    }

    @Test
    fun `a lock without a pin does not dead-end the setting`() {
        assertFalse(autoLockRequiresVerification(hasPin = false))
    }
}
