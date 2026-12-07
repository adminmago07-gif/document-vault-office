package com.example.documentvault

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.documentvault.data.security.CryptoManager
import com.example.documentvault.data.security.PasswordCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CryptoRoundTripTest {
    @Test fun keystoreEncryptionRoundTripsSyntheticPayload() {
        val crypto = CryptoManager()
        val plain = "synthetic test payload".toByteArray()
        val encrypted = crypto.encrypt(plain)
        assertFalse(encrypted.contains("synthetic test payload"))
        assertArrayEquals(plain, crypto.decrypt(encrypted))
    }

    @Test fun passwordProtectedBackupRoundTripsSyntheticPayload() {
        val plain = "backup test payload".toByteArray()
        val encrypted = PasswordCrypto.encrypt(plain, "test-only backup password".toCharArray())
        assertFalse(encrypted.contains("backup test payload"))
        assertArrayEquals(plain, PasswordCrypto.decrypt(encrypted, "test-only backup password".toCharArray()))
    }
}
