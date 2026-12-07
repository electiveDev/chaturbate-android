package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class PinHasherTest {

    private val random = SecureRandom()

    @Test
    fun `produces a 256 bit digest`() {
        val digest = PinHasher.hash("1234", PinHasher.newSalt(random))

        assertEquals(32, digest.size)
    }

    @Test
    fun `is deterministic for the same pin and salt`() {
        val salt = PinHasher.newSalt(random)

        val first = PinHasher.hash("482915", salt)
        val second = PinHasher.hash("482915", salt)

        assertArrayEquals(first, second)
    }

    @Test
    fun `salts are unique and change the digest`() {
        val firstSalt = PinHasher.newSalt(random)
        val secondSalt = PinHasher.newSalt(random)

        assertNotEquals(firstSalt.toList(), secondSalt.toList())
        assertFalse(PinHasher.hash("1234", firstSalt).contentEquals(PinHasher.hash("1234", secondSalt)))
    }

    @Test
    fun `verifies the right pin and rejects a wrong one`() {
        val salt = PinHasher.newSalt(random)
        val digest = PinHasher.hash("246810", salt)

        assertTrue(PinHasher.verify("246810", salt, digest))
        assertFalse(PinHasher.verify("246811", salt, digest))
        assertFalse(PinHasher.verify("2468100", salt, digest))
    }

    @Test
    fun `honours the iteration count it was stored with`() {
        val salt = PinHasher.newSalt(random)
        val digest = PinHasher.hash("1357", salt, iterations = 1_000)

        assertTrue(PinHasher.verify("1357", salt, digest, iterations = 1_000))
        assertFalse(PinHasher.verify("1357", salt, digest, iterations = 2_000))
    }

    private fun assertArrayEquals(expected: ByteArray, actual: ByteArray) {
        assertEquals(expected.toList(), actual.toList())
    }
}
