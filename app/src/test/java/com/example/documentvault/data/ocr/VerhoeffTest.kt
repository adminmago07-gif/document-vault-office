package com.example.documentvault.data.ocr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerhoeffTest {
    @Test fun knownValidTwelveDigitNumberPasses() {
        assertTrue(Verhoeff.isValid("123456789012"))
    }

    @Test fun changedDigitCanFail() {
        assertFalse(Verhoeff.isValid("123456789010"))
    }
}
