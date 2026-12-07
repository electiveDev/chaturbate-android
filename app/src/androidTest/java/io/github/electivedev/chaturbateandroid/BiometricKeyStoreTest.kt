package io.github.electivedev.chaturbateandroid

import android.security.keystore.UserNotAuthenticatedException
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.electivedev.chaturbateandroid.security.BiometricKeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.InvalidAlgorithmParameterException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Regression tests for the 0.3.0-alpha biometric failure.
 *
 * Enrolment failed with `InvalidAlgorithmParameterException: Caller-provided IV
 * not permitted`, because the encryption cipher was initialised with an IV of
 * our own. A GCM key in the Android Keystore requires randomised encryption, so
 * only the Keystore may choose the IV, and the app has to read it back from the
 * cipher.
 */
@RunWith(AndroidJUnit4::class)
class BiometricKeyStoreTest {

    private val alias = "app_lock_biometric_test"

    @Before
    fun setUp() {
        BiometricKeyStore.deleteKey(alias)
    }

    @After
    fun tearDown() {
        BiometricKeyStore.deleteKey(alias)
    }

    @Test
    fun createKeyCreatesAnAuthBoundKey() {
        BiometricKeyStore.createKey(alias)

        assertTrue(BiometricKeyStore.hasKey(alias))
        assertEquals("AES", BiometricKeyStore.key(alias).algorithm)
    }

    @Test
    fun encryptionCipherUsesTheKeystoreGeneratedIv() {
        BiometricKeyStore.createKey(alias)

        val cipher = BiometricKeyStore.encryptionCipher(alias)

        assertNotNull("the keystore must supply the GCM IV", cipher.iv)
        assertEquals(12, cipher.iv!!.size)
    }

    @Test
    fun twoEncryptionsUseDifferentIvs() {
        BiometricKeyStore.createKey(alias)

        val first = BiometricKeyStore.encryptionCipher(alias).iv!!
        val second = BiometricKeyStore.encryptionCipher(alias).iv!!

        assertFalse(
            "randomised encryption must not repeat an IV",
            first.contentEquals(second),
        )
    }

    @Test
    fun callerProvidedIvIsRejectedForEncryption() {
        BiometricKeyStore.createKey(alias)
        val callerIv = ByteArray(12) { it.toByte() }

        // This is exactly what 0.3.0-alpha did, and why setup failed on devices.
        assertThrows(InvalidAlgorithmParameterException::class.java) {
            Cipher.getInstance(BiometricKeyStore.TRANSFORMATION).apply {
                init(
                    Cipher.ENCRYPT_MODE,
                    BiometricKeyStore.key(alias),
                    GCMParameterSpec(BiometricKeyStore.TAG_BITS, callerIv),
                )
            }
        }
    }

    @Test
    fun decryptionCipherInitialisesWithTheStoredIv() {
        BiometricKeyStore.createKey(alias)
        val iv = BiometricKeyStore.encryptionCipher(alias).iv!!

        val cipher = BiometricKeyStore.decryptionCipher(iv, alias)

        // Initialising a decrypt cipher must succeed; only the operation itself
        // needs the biometric unlock.
        assertRequiresAuthentication {
            cipher.doFinal(ByteArray(48))
        }
    }

    @Test
    fun keyCannotBeUsedWithoutAFreshAuthentication() {
        BiometricKeyStore.createKey(alias)
        val cipher = BiometricKeyStore.encryptionCipher(alias)

        // The key is auth-per-use: every operation needs a biometric unlock.
        assertRequiresAuthentication {
            cipher.doFinal(ByteArray(32))
        }
    }

    @Test
    fun deletingTheKeyRemovesIt() {
        BiometricKeyStore.createKey(alias)

        BiometricKeyStore.deleteKey(alias)

        assertFalse(BiometricKeyStore.hasKey(alias))
    }
}

/**
 * Using the key without a fresh biometric authentication must fail.
 *
 * The Keystore refuses the operation, but not always with
 * `UserNotAuthenticatedException`: Android 17 wraps the `KeyStoreException`
 * into an `IllegalBlockSizeException`, so the whole cause chain is inspected
 * rather than the top-level type.
 */
private fun assertRequiresAuthentication(block: () -> Unit) {
    val error = runCatching { block() }.exceptionOrNull()
    assertNotNull("the keystore must refuse the operation", error)
    val chain = generateSequence(error) { it?.cause }.filterNotNull().toList()
    val refused = chain.any {
        it is UserNotAuthenticatedException ||
            // android.security.KeyStoreException is a hidden system class, so
            // it is matched by name rather than by type.
            (it.javaClass.simpleName == "KeyStoreException" &&
                it.message.orEmpty().contains("not authenticated", ignoreCase = true))
    }
    assertTrue(
        "expected an authentication error, got ${chain.joinToString(" <- ") { it.javaClass.simpleName }}",
        refused,
    )
}
