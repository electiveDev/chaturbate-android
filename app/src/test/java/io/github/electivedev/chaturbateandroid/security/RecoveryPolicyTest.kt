package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryPolicyTest {

    @Test
    fun `a secure device requires the device credential before the reset`() {
        assertTrue(RecoveryPolicy.requiresDeviceCredential(deviceSecure = true))
    }

    @Test
    fun `a device without a screen lock uses the typed confirmation instead`() {
        assertFalse(RecoveryPolicy.requiresDeviceCredential(deviceSecure = false))
    }

    @Test
    fun `only the exact DELETE text confirms the reset`() {
        assertTrue(RecoveryPolicy.isDeleteConfirmationValid("DELETE"))
    }

    @Test
    fun `anything else cancels the reset`() {
        for (input in listOf("", "delete", "Delete", " DELETE", "DELETE ", "DELET", "DELETEE", "ERASE")) {
            assertFalse("input <$input> must not confirm", RecoveryPolicy.isDeleteConfirmationValid(input))
        }
    }
}
