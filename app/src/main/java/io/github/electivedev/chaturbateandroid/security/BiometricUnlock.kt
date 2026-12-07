package io.github.electivedev.chaturbateandroid.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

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

/** Step of the enrolment flow, so a failure can name where it happened. */
enum class BiometricStage { AVAILABILITY, KEYSTORE, CIPHER, PROMPT, RESULT }

/** Outcome of an enrolment attempt, with a debug-only detail. */
data class BiometricEnrollResult(
    val success: Boolean,
    val stage: BiometricStage? = null,
    val detail: String? = null,
)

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

/**
 * The keystore side of biometric unlocking.
 *
 * The key requires a fresh strong biometric authentication for every use and is
 * invalidated when the user enrols or removes biometric data, so a fingerprint
 * added later by someone else cannot unlock the app.
 */
object BiometricKeyStore {

    const val ALIAS: String = "app_lock_biometric_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val TRANSFORMATION: String = "AES/GCM/NoPadding"
    const val TAG_BITS: Int = 128

    fun hasKey(alias: String = ALIAS): Boolean = runCatching {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        store.containsAlias(alias)
    }.getOrDefault(false)

    /** Replaces any existing key with a fresh auth-bound one. */
    fun createKey(alias: String = ALIAS) {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        store.deleteEntry(alias)
        val generator = javax.crypto.KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        generator.init(builder.build())
        generator.generateKey()
    }

    fun deleteKey(alias: String = ALIAS) {
        runCatching {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.deleteEntry(alias)
        }
    }

    /** The raw key, for the instrumentation test that pins the IV contract. */
    fun key(alias: String = ALIAS): java.security.Key {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (store.getEntry(alias, null) as KeyStore.SecretKeyEntry).secretKey
    }

    /**
     * Cipher for sealing a new token.
     *
     * The key is created with randomized encryption (the GCM default), so the
     * Keystore generates the IV: passing one to `init` fails with
     * `InvalidAlgorithmParameterException: Caller-provided IV not permitted`.
     * The IV to store is [Cipher.getIV] of the returned cipher.
     */
    fun encryptionCipher(alias: String = ALIAS): Cipher = Cipher.getInstance(TRANSFORMATION).apply {
        init(Cipher.ENCRYPT_MODE, key(alias))
    }

    /** Cipher for unsealing the stored token with the IV it was sealed with. */
    fun decryptionCipher(iv: ByteArray, alias: String = ALIAS): Cipher =
        Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(alias), GCMParameterSpec(TAG_BITS, iv))
        }
}

/**
 * Biometric unlocking with an Android Keystore key that requires a fresh
 * biometric authentication for every use.
 */
class BiometricUnlock(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Same probe as [status], but off the main thread: it touches the
     * BiometricManager binder, the Keystore and a cipher init, none of which
     * belong in composition.
     */
    suspend fun statusAsync(): BiometricStatus = withContext(Dispatchers.IO) { status() }

    fun status(): BiometricStatus {
        val manager = BiometricManager.from(appContext)
        val canAuthenticate = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        BiometricDiagnostics.log(
            "status:canAuthenticate",
            detail = "result=$canAuthenticate, hasToken=${prefs.contains(KEY_TOKEN)}, hasKey=${BiometricKeyStore.hasKey()}",
        )
        when (canAuthenticate) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> return BiometricStatus.NOT_ENROLLED
            else -> return BiometricStatus.UNAVAILABLE
        }
        if (prefs.getString(KEY_TOKEN, null) == null) return BiometricStatus.NEEDS_SETUP
        if (!BiometricKeyStore.hasKey()) return BiometricStatus.NEEDS_SETUP
        val iv = iv() ?: return BiometricStatus.NEEDS_SETUP
        return try {
            BiometricKeyStore.decryptionCipher(iv)
            BiometricStatus.READY
        } catch (invalidated: KeyPermanentlyInvalidatedException) {
            BiometricDiagnostics.log("status:key-invalidated", invalidated)
            forgetToken()
            BiometricStatus.NEEDS_SETUP
        } catch (other: Exception) {
            // A probe cannot prove the key is invalid; keep the token so a
            // transient failure does not silently throw away the setup.
            BiometricDiagnostics.log("status:key-unusable", other)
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
        onDone: (BiometricEnrollResult) -> Unit,
    ) {
        BiometricDiagnostics.log("enroll:start")
        val cipher = try {
            BiometricKeyStore.createKey()
            BiometricKeyStore.encryptionCipher()
        } catch (error: Exception) {
            BiometricDiagnostics.log("enroll:keystore-failed", error)
            // Do not leave a half-configured key behind when the cipher failed.
            BiometricKeyStore.deleteKey()
            forgetToken()
            onDone(BiometricEnrollResult(false, BiometricStage.KEYSTORE, BiometricDiagnostics.detail(error)))
            return
        }
        val iv = cipher.iv
        if (iv == null || iv.size != IV_BYTES) {
            BiometricDiagnostics.log("enroll:unexpected-iv", detail = "ivBytes=${iv?.size}")
            BiometricKeyStore.deleteKey()
            forgetToken()
            onDone(BiometricEnrollResult(false, BiometricStage.CIPHER, BiometricDiagnostics.detail(extra = "iv")))
            return
        }
        BiometricDiagnostics.log("enroll:prompting")
        prompt(activity, cipher, title, subtitle, negative, onSucceeded = { unlocked ->
            val sealed = try {
                unlocked.doFinal(ByteArray(TOKEN_BYTES).also { SecureRandom().nextBytes(it) })
            } catch (error: Exception) {
                BiometricDiagnostics.log("enroll:seal-failed", error)
                null
            }
            if (sealed == null) {
                onDone(BiometricEnrollResult(false, BiometricStage.RESULT, null))
            } else {
                prefs.edit()
                    .putString(KEY_TOKEN, Base64.getEncoder().encodeToString(sealed))
                    .putString(KEY_IV, Base64.getEncoder().encodeToString(iv))
                    .apply()
                BiometricDiagnostics.log("enroll:sealed", detail = "ivBytes=${iv.size}")
                onDone(BiometricEnrollResult(true))
            }
        }, onFailed = { reason, detail ->
            BiometricDiagnostics.log("enroll:prompt-failed", detail = "$reason $detail")
            onDone(BiometricEnrollResult(false, BiometricStage.PROMPT, detail))
        })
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
        onFailed: (BiometricCancelReason, String?) -> Unit,
    ) {
        val token = prefs.getString(KEY_TOKEN, null)?.let { decode(it) }
        val iv = iv()
        if (token == null || iv == null) {
            onFailed(BiometricCancelReason.NOT_CONFIGURED, null)
            return
        }
        val cipher = try {
            BiometricKeyStore.decryptionCipher(iv)
        } catch (invalidated: KeyPermanentlyInvalidatedException) {
            BiometricDiagnostics.log("authenticate:key-invalidated", invalidated)
            forgetToken()
            onFailed(BiometricCancelReason.NEEDS_SETUP, null)
            return
        } catch (error: Exception) {
            BiometricDiagnostics.log("authenticate:cipher-failed", error)
            forgetToken()
            onFailed(BiometricCancelReason.NEEDS_SETUP, null)
            return
        }
        BiometricDiagnostics.log("authenticate:prompting")
        prompt(activity, cipher, title, subtitle, negative, onSucceeded = { unlocked ->
            val plain = try {
                unlocked.doFinal(token)
            } catch (error: Exception) {
                BiometricDiagnostics.log("authenticate:unseal-failed", error)
                null
            }
            if (plain == null || plain.size != TOKEN_BYTES) {
                onFailed(BiometricCancelReason.FAILED, null)
            } else {
                BiometricDiagnostics.log("authenticate:ok")
                onSucceeded()
            }
        }, onFailed = { reason, detail ->
            BiometricDiagnostics.log("authenticate:prompt-failed", detail = "$reason $detail")
            onFailed(reason, detail)
        })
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
        onFailed: (BiometricCancelReason, String?) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val unlocked = result.cryptoObject?.cipher
                if (unlocked == null) {
                    BiometricDiagnostics.log("prompt:succeeded-without-cipher")
                    onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(extra = "no cipher"))
                } else {
                    onSucceeded(unlocked)
                }
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val name = BiometricDiagnostics.errorName(errorCode)
                BiometricDiagnostics.log(
                    "prompt:error",
                    detail = "$name code=$errorCode message=${errString.toString().take(120)}",
                )
                if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                ) {
                    onFailed(BiometricCancelReason.CANCELLED, BiometricDiagnostics.detail(extra = name))
                } else {
                    onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(extra = name))
                }
            }

            override fun onAuthenticationFailed() {
                BiometricDiagnostics.log("prompt:rejected")
            }
        }
        if (activity.isFinishing || activity.isDestroyed) {
            BiometricDiagnostics.log("prompt:activity-unavailable")
            onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(extra = "activity"))
            return
        }
        val biometricPrompt = BiometricPrompt(activity, executor, callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .build()
        val cryptoObject = BiometricPrompt.CryptoObject(cipher)

        // The prompt is a fragment transaction: starting it in the same frame
        // that dismisses a Compose dialog can throw "Can not perform this action
        // after onSaveInstanceState". Post it, and retry once if the manager was
        // still busy - a failed start means no prompt was shown.
        fun start(attempt: Int) {
            try {
                biometricPrompt.authenticate(info, cryptoObject)
                BiometricDiagnostics.log("prompt:started", detail = "attempt=$attempt")
            } catch (error: IllegalStateException) {
                BiometricDiagnostics.log("prompt:start-state", error, detail = "attempt=$attempt")
                if (attempt == 1) {
                    val posted = activity.window?.decorView?.postDelayed({ start(2) }, 200L)
                    if (posted != true) {
                        onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(error))
                    }
                } else {
                    onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(error))
                }
            } catch (error: Exception) {
                BiometricDiagnostics.log("prompt:start-failed", error)
                onFailed(BiometricCancelReason.FAILED, BiometricDiagnostics.detail(error))
            }
        }

        val posted = activity.window?.decorView?.post { start(1) }
        if (posted != true) start(1)
    }

    private fun iv(): ByteArray? = prefs.getString(KEY_IV, null)?.let { decode(it) }

    private fun decode(value: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(value) }.getOrNull()

    private companion object {
        const val PREFS_NAME = "app_lock_biometric"
        const val KEY_TOKEN = "token"
        const val KEY_IV = "iv"
        const val IV_BYTES = 12
        const val TOKEN_BYTES = 32
    }
}
