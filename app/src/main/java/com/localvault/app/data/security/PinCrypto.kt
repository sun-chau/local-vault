package com.localvault.app.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinHashRecord(
    val hashBase64: String,
    val saltBase64: String,
    val pinLength: Int,
)

object PinCrypto {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6

    private val secureRandom = SecureRandom()

    fun isValidPin(pin: String): Boolean {
        return pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }
    }

    fun hashPin(pin: String): PinHashRecord {
        require(isValidPin(pin)) { "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH digits." }
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = deriveKey(pin.toCharArray(), salt)
        val encoder = Base64.getEncoder()
        return PinHashRecord(
            hashBase64 = encoder.encodeToString(hash),
            saltBase64 = encoder.encodeToString(salt),
            pinLength = pin.length,
        )
    }

    fun verifyPin(candidatePin: String, expectedHashBase64: String, saltBase64: String): Boolean {
        if (!isValidPin(candidatePin)) return false
        return runCatching {
            val decoder = Base64.getDecoder()
            val expectedHash = decoder.decode(expectedHashBase64)
            val salt = decoder.decode(saltBase64)
            val actualHash = deriveKey(candidatePin.toCharArray(), salt)
            MessageDigest.isEqual(actualHash, expectedHash)
        }.getOrDefault(false)
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
