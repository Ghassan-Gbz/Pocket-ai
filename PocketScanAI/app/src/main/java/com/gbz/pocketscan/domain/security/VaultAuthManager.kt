package com.gbz.pocketscan.domain.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.gbz.pocketscan.data.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * PBKDF2-HMAC-SHA256 PIN verifier with a random 16 byte salt.
 * Implemented on top of javax.crypto.Mac because the JCA "PBKDF2WithHmacSHA256" factory only exists on API 26+
 * while this app supports API 24.
 * Stored format:  pbkdf2-sha256$iterations$saltHex$hashHex
 */
object PinHasher {
    const val ITERATIONS = 120_000
    private const val PREFIX = "pbkdf2-sha256"
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 32

    fun isValidPin(pin: String): Boolean = pin.length in 4..6 && pin.all { it in '0'..'9' }

    fun create(pin: String, salt: ByteArray = randomSalt(), iterations: Int = ITERATIONS): String {
        val hash = pbkdf2(pin.toByteArray(Charsets.UTF_8), salt, iterations)
        return listOf(PREFIX, iterations.toString(), salt.toHex(), hash.toHex()).joinToString("$")
    }

    fun verify(pin: String, stored: String?): Boolean {
        if (stored == null || pin.isEmpty()) return false
        val parts = stored.split("$")
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..2_000_000 } ?: return false
        val salt = parts[2].fromHex() ?: return false
        val expected = parts[3].fromHex() ?: return false
        val actual = pbkdf2(pin.toByteArray(Charsets.UTF_8), salt, iterations)
        return MessageDigest.isEqual(expected, actual) // constant time
    }

    fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray {
        require(iterations >= 1)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        // KEY_BYTES == 32 == one SHA-256 block, so a single PBKDF2 block (index 1) is enough.
        mac.update(salt)
        mac.update(byteArrayOf(0, 0, 0, 1))
        var u = mac.doFinal()
        val result = u.copyOf()
        for (i in 2..iterations) {
            u = mac.doFinal(u)
            for (j in result.indices) result[j] = (result[j].toInt() xor u[j].toInt()).toByte()
        }
        return result.copyOf(KEY_BYTES)
    }

    private fun randomSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return try {
            ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        } catch (e: NumberFormatException) {
            null
        }
    }
}

/** Biometric prompt + PIN storage for the vault. */
class VaultAuthManager(private val context: Context, private val prefs: PreferencesRepository) {

    /**
     * BIOMETRIC_STRONG | DEVICE_CREDENTIAL is only supported from API 30. Below that
     * only strong biometrics are offered (the PIN covers the fallback).
     */
    private val authenticators: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_STRONG

    fun isBiometricAvailable(): Boolean =
        BiometricManager.from(context).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onCancelled: () -> Unit,
        onError: (String) -> Unit
    ) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> onCancelled()
                    else -> onError(errString.toString())
                }
            }
        }
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Vault")
            .setSubtitle("Verify it's you to open your private documents")
            .setAllowedAuthenticators(authenticators)
        if (authenticators and DEVICE_CREDENTIAL == 0) builder.setNegativeButtonText("Cancel")
        BiometricPrompt(activity, ContextCompat.getMainExecutor(context), callback).authenticate(builder.build())
    }

    suspend fun setPin(pin: String) {
        require(PinHasher.isValidPin(pin)) { "PIN must be 4 to 6 digits" }
        val verifier = withContext(Dispatchers.Default) { PinHasher.create(pin) }
        prefs.setPinVerifier(verifier)
    }

    suspend fun verifyPin(pin: String): Boolean {
        val stored = prefs.settings.first().pinVerifier
        return withContext(Dispatchers.Default) { PinHasher.verify(pin, stored) }
    }

    suspend fun removePin() = prefs.setPinVerifier(null)
}
