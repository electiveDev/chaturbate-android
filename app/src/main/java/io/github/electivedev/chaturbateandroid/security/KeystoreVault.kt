package io.github.electivedev.chaturbateandroid.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small AES-GCM vault backed by the Android Keystore.
 *
 * The key never leaves the keystore, so data stored here cannot be read by
 * copying the app's preference file to another device. It is not bound to user
 * authentication: the PIN verifier must stay readable without a prior unlock,
 * otherwise the app could not check a PIN at all. The key is therefore only a
 * protection against offline extraction, not against a rooted device.
 *
 * Values are stored as `iv || ciphertext`, Base64 encoded by the caller.
 */
object KeystoreVault {

    private const val KEY_ALIAS = "app_lock_vault_v1"

    /**
     * Cached handle for the current process. Building the key loads the whole
     * keystore, which is measurable work; the handle stays valid until the key
     * is deleted (see [deleteKey]) and is not secret material by itself.
     */
    @Volatile
    private var cachedKey: SecretKey? = null
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun encrypt(plain: ByteArray): ByteArray? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        require(iv.size == IV_BYTES)
        iv + cipher.doFinal(plain)
    }.getOrNull()

    fun decrypt(blob: ByteArray): ByteArray? = runCatching {
        if (blob.size <= IV_BYTES) return null
        val iv = blob.copyOfRange(0, IV_BYTES)
        val body = blob.copyOfRange(IV_BYTES, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(body)
    }.getOrNull()

    /** Drops the key, which makes every value encrypted with it unreadable. */
    fun deleteKey() {
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
