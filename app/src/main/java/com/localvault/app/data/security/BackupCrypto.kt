package com.localvault.app.data.security

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JDK AES-256-GCM + PBKDF2WithHmacSHA256 streaming encryption helper for offline .zip backups.
 * Format: [4-byte magic "LVE1"][16-byte salt][12-byte GCM IV][AES-256-GCM ciphertext + 16-byte tag]
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('L'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    const val ENCRYPTED_FLAG_ENTRY = "encrypted.flag"
    const val ENCRYPTED_PAYLOAD_ENTRY = "payload.enc"

    private val secureRandom = SecureRandom()

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptStream(plainInput: InputStream, encryptedOutput: OutputStream, password: String) {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

        encryptedOutput.write(MAGIC)
        encryptedOutput.write(salt)
        encryptedOutput.write(iv)

        CipherOutputStream(encryptedOutput, cipher).use { cipherOut ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = plainInput.read(buffer)
                if (read < 0) break
                cipherOut.write(buffer, 0, read)
            }
            cipherOut.flush()
        }
    }

    /**
     * Decrypts an encrypted payload stream into [plainOutput].
     * Throws [javax.crypto.AEADBadTagException] if the password is incorrect or the archive was modified.
     */
    fun decryptStream(encryptedInput: InputStream, plainOutput: OutputStream, password: String) {
        val magic = readExact(encryptedInput, MAGIC.size)
        if (!magic.contentEquals(MAGIC)) {
            throw SecurityException("Invalid encrypted backup header.")
        }
        val salt = readExact(encryptedInput, SALT_BYTES)
        val iv = readExact(encryptedInput, IV_BYTES)
        val key = deriveKey(password, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

        // Read through CipherInputStream; GCM tag verification runs at EOF.
        val buffer = ByteArray(64 * 1024)
        CipherInputStream(encryptedInput, cipher).use { cipherIn ->
            while (true) {
                val read = cipherIn.read(buffer)
                if (read < 0) break
                plainOutput.write(buffer, 0, read)
            }
            plainOutput.flush()
        }
    }

    fun encryptBytes(plainBytes: ByteArray, password: String): ByteArray {
        val out = ByteArrayOutputStream()
        encryptStream(plainBytes.inputStream(), out, password)
        return out.toByteArray()
    }

    private fun readExact(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read < 0) throw SecurityException("Truncated encrypted backup file.")
            offset += read
        }
        return buf
    }
}
