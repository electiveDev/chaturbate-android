package io.github.electivedev.chaturbateandroid.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted, stretched hashing for the app-lock PIN.
 *
 * The verifier is a PBKDF2-HMAC-SHA256 digest with a random per-installation
 * salt, so the PIN itself is never stored and two installs with the same PIN
 * produce different verifiers. Pure JVM code: no Android dependency.
 */
object PinHasher {

    const val ITERATIONS: Int = 120_000
    const val SALT_BYTES: Int = 16
    private const val KEY_BITS: Int = 256
    private const val ALGORITHM: String = "PBKDF2WithHmacSHA256"

    fun newSalt(random: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(SALT_BYTES).also(random::nextBytes)

    fun hash(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Constant-time comparison, so a wrong PIN leaks no timing information. */
    fun verify(
        pin: String,
        salt: ByteArray,
        expected: ByteArray,
        iterations: Int = ITERATIONS,
    ): Boolean = MessageDigest.isEqual(hash(pin, salt, iterations), expected)
}
