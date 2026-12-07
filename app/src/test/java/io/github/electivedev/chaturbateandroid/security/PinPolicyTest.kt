package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPolicyTest {

    @Test
    fun `accepts four to eight digits`() {
        assertTrue(PinPolicy.isValid("1234"))
        assertTrue(PinPolicy.isValid("12345678"))
    }

    @Test
    fun `rejects shorter or longer pins`() {
        assertFalse(PinPolicy.isValid("123"))
        assertFalse(PinPolicy.isValid("123456789"))
        assertFalse(PinPolicy.isValid(""))
    }

    @Test
    fun `rejects anything that is not a digit`() {
        assertFalse(PinPolicy.isValid("12a4"))
        assertFalse(PinPolicy.isValid("12 4"))
        assertFalse(PinPolicy.isValid("１２３４"))
    }

    @Test
    fun `is complete only at the maximum length`() {
        assertFalse(PinPolicy.isComplete("1234567"))
        assertTrue(PinPolicy.isComplete("12345678"))
    }
}
