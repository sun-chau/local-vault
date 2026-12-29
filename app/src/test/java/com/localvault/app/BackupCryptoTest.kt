package com.localvault.app

import com.localvault.app.data.security.BackupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException

class BackupCryptoTest {
    @Test
    fun `encrypts and decrypts payload with matching password`() {
        val original = "LocalVault offline backup test payload 12345!".toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encryptBytes(original, "my-secret-pass")
        val out = ByteArrayOutputStream()
        BackupCrypto.decryptStream(encrypted.inputStream(), out, "my-secret-pass")
        assertArrayEquals(original, out.toByteArray())
    }

    @Test
    fun `rejects wrong password with AEAD error`() {
        val original = "Sensitive vault archive".toByteArray(Charsets.UTF_8)
        val encrypted = BackupCrypto.encryptBytes(original, "correct-password")
        var failed = false
        try {
            val out = ByteArrayOutputStream()
            BackupCrypto.decryptStream(encrypted.inputStream(), out, "wrong-password")
        } catch (e: Exception) {
            failed = e is AEADBadTagException || e.cause is AEADBadTagException || e is java.io.IOException
        }
        assertTrue("Expected decryption failure for wrong password", failed)
    }
}
