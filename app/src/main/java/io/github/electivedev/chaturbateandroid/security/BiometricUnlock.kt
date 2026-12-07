package io.github.electivedev.chaturbateandroid.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.os.Build
import android.util.Log

/** What the device can do for biometric unlocking right now. */
enum class BiometricStatus {
    /** Enrolled and a verifier exists. */
    READY,

    /** Hardware available, but the user has not enrolled a fingerprint or face. */
    NOT_ENROLLED,

    /** Enrolled, but the app's key was invalidated (biometric data changed). */
    NEEDS_SETUP,

    /** No usable biometric hardware or it is temporarily locked out. */
    UNAVAILABLE,
}

/**
 * Biometric unlocking with an Android Keystore key that requires a fresh
 * biometric authentication for every use.
 *
 * The key is invalidated when the user enrols or removes biometric data, so a
 * fingerprint added later by someone else cannot unlock the app. When that
 * happens the app falls back to the PIN and asks the user to set the
 * biometric option up again.
 */
class BiometricUnlock(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun status(): BiometricStatus {
        val manager = BiometricManager.from(appContext)
        when (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> return BiometricStatus.NOT_ENROLLED
            else -> return BiometricStatus.UNAVAILABLE
        }
        if (prefs.getString(KEY_TOKEN, null) == null) return BiometricStatus.NEEDS_SETUP
        if (!keyExists()) return BiometricStatus.NEEDS_SETUP
        // Probe the key: an invalidated key throws here, not during the prompt.
        val iv = iv() ?: return BiometricStatus.NEEDS_SETUP
        return try {
            cipher(Cipher.DECRYPT_MODE, iv)
            BiometricStatus.READY
        } catch (invalidated: KeyPermanentlyInvalidatedException) {
            forgetToken()
            BiometricStatus.NEEDS_SETUP
        } catch (other: Exception) {
            Log.w(TAG, "biometric key unusable: " + other.javaClass.simpleName)
            forgetToken()
            BiometricStatus.NEEDS_SETUP
        }
    }

    /**
     * Creates the auth-bound key and seals a random token with it. The user has
     * to authenticate once, which proves the key belongs to the current
     * biometric enrolment.
     */
    fun enroll(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negative: String,
        onDone: (Boolean) -> Unit,
    ) {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = try {
            cipher(Cipher.ENCRYPT_MODE, iv, recreateKey = true)
        } catch (error: Exception) {
            Log.w(TAG, "cannot prepare enrolment: " + error.javaClass.simpleName)
            onDone(false)
            return
        }
        prompt(activity, cipher, title, subtitle, negative, onSucceeded = { unlocked ->
            val sealed = try {
                unlocked.doFinal(ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) })
            } catch (error: Exception) {
                Log.w(TAG, "cannot seal token: " + error.javaClass.simpleName)
                null
            }
            if (sealed == null) {
                onDone(false)
            } else {
                prefs.edit()
                    .putString(KEY_TOKEN, Base64.getEncoder().encodeToString(sealed))
                    .putString(KEY_IV, Base64.getEncoder().encodeToString(iv))
                    .apply()
                onDone(true)
            }
        }, onFailed = { onDone(false) })
    }

    /**
     * Prompts for biometrics and, on success, proves that a fresh
     * authentication happened by decrypting the stored token.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negative: String,
        onSucceeded: () -> Unit,
        onFailed: (BiometricCancelReason) -> Unit,
    ) {
        val token = prefs.getString(KEY_TOKEN, null)?.let { decode(it) }
        val iv = iv()
        if (token == null || iv == null) {
            onFailed(BiometricCancelReason.NOT_CONFIGURED)
            return
        }
        val cipher = try {
            cipher(Cipher.DECRYPT_MODE, iv)
        } catch (invalidated: KeyPermanentlyInvalidatedException) {
            forgetToken()
            onFailed(BiometricCancelReason.NEEDS_SETUP)
            return
        } catch (error: Exception) {
            Log.w(TAG, "cannot prepare authentication: " + error.javaClass.simpleName)
            forgetToken()
            onFailed(BiometricCancelReason.NEEDS_SETUP)
            return
        }
        prompt(activity, cipher, title, subtitle, negative, onSucceeded = { unlocked ->
            val plain = try {
                unlocked.doFinal(token)
            } catch (error: Exception) {
                null
            }
            if (plain == null || plain.size != TOKEN_BYTES) {
                onFailed(BiometricCancelReason.FAILED)
            } else {
                onSucceeded()
            }
        }, onFailed = onFailed)
    }

    /** Removes the stored token; the key stays until the next enrolment. */
    fun forgetToken() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_IV).apply()
    }

    private fun prompt(
        activity: FragmentActivity,
        cipher: Cipher,
        title: String,
        subtitle: String,
        negative: String,
        onSucceeded: (Cipher) -> Unit,
        onFailed: (BiometricCancelReason) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val unlocked = result.cryptoObject?.cipher
                if (unlocked == null) {
                    onFailed(BiometricCancelReason.FAILED)
                } else {
                    onSucceeded(unlocked)
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                ) {
                    onFailed(BiometricCancelReason.CANCELLED)
                } else {
                    Log.w(TAG, "biometric error $errorCode")
                    onFailed(BiometricCancelReason.FAILED)
                }
            }

            override fun onAuthenticationFailed() {
                // One rejected finger: the prompt stays open, the user retries.
            }
        }
        val biometricPrompt = BiometricPrompt(activity, executor, callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .build()
        try {
            biometricPrompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
        } catch (error: Exception) {
            // Some devices refuse the crypto object; treat it as "use the PIN".
            Log.w(TAG, "biometric prompt failed: " + error.javaClass.simpleName)
            onFailed(BiometricCancelReason.FAILED)
        }
    }

    private fun cipher(mode: Int, iv: ByteArray, recreateKey: Boolean = false): Cipher {
        if (recreateKey) generateKey()
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key = (store.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
        return Cipher.getInstance(TRANSFORMATION).apply {
            init(mode, key, javax.crypto.spec.GCMParameterSpec(TAG_BITS, iv))
        }
    }

    private fun generateKey() {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        store.deleteEntry(KEY_ALIAS)
        val generator = javax.crypto.KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG,
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        generator.init(builder.build())
        generator.generateKey()
    }

    private fun keyExists(): Boolean = runCatching {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        store.containsAlias(KEY_ALIAS)
    }.getOrDefault(false)

    private fun iv(): ByteArray? = prefs.getString(KEY_IV, null)?.let { decode(it) }

    private fun decode(value: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(value) }.getOrNull()

    private companion object {
        const val TAG = "BiometricUnlock"
        const val PREFS_NAME = "app_lock_biometric"
        const val KEY_TOKEN = "token"
        const val KEY_IV = "iv"
        const val KEY_ALIAS = "app_lock_biometric_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val TOKEN_BYTES = 32
    }
}

/** Why a biometric prompt did not unlock the app. */
enum class BiometricCancelReason {
    /** The user dismissed the prompt or chose the PIN. */
    CANCELLED,

    /** Authentication succeeded but the token could not be read. */
    FAILED,

    /** The stored key is gone or was invalidated; set biometrics up again. */
    NEEDS_SETUP,

    /** Nothing was enrolled in this app yet. */
    NOT_CONFIGURED,
}
