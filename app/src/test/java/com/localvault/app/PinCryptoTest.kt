package com.localvault.app

import com.localvault.app.data.security.PinCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinCryptoTest {
    @Test
    fun `valid pin lengths accepted and invalid rejected`() {
        assertTrue(PinCrypto.isValidPin("1234"))
        assertTrue(PinCrypto.isValidPin("12345"))
        assertTrue(PinCrypto.isValidPin("123456"))

        assertFalse(PinCrypto.isValidPin("123"))
        assertFalse(PinCrypto.isValidPin("1234567"))
        assertFalse(PinCrypto.isValidPin("12a4"))
        assertFalse(PinCrypto.isValidPin(""))
    }

    @Test
    fun `hashed pin verifies matching pin and rejects mismatch`() {
        val record = PinCrypto.hashPin("4829")
        assertEquals(4, record.pinLength)
        assertTrue(PinCrypto.verifyPin("4829", record.hashBase64, record.saltBase64))
        assertFalse(PinCrypto.verifyPin("4828", record.hashBase64, record.saltBase64))
        assertFalse(PinCrypto.verifyPin("48290", record.hashBase64, record.saltBase64))
    }

    @Test
    fun `same pin produces unique salted hashes`() {
        val first = PinCrypto.hashPin("246810")
        val second = PinCrypto.hashPin("246810")
        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
    }
}
