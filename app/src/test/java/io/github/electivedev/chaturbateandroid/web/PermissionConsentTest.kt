package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionConsentTest {

    @Test
    fun `an approved request is allowed while unlocked`() {
        assertTrue(PermissionConsent.isAllowed(hasApprovedResource = true, locked = false))
    }

    @Test
    fun `a locked app never shows or grants consent`() {
        assertFalse(PermissionConsent.isAllowed(hasApprovedResource = true, locked = true))
    }

    @Test
    fun `without an approved resource nothing is granted`() {
        assertFalse(PermissionConsent.isAllowed(hasApprovedResource = false, locked = false))
        assertFalse(PermissionConsent.isAllowed(hasApprovedResource = false, locked = true))
    }
}
