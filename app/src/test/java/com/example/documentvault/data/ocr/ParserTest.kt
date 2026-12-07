package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.DocumentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    @Test fun aadhaarParsesSyntheticText() {
        val text = "UIDAI Aadhaar\nName: Test User\nDOB: 01/02/2000\nGender: Male\n1234 5678 9012\nAddress: Test Street"
        val fields = AadhaarParser().parse(text)
        assertEquals(DocumentType.AADHAAR, fields.first { it.key == "aadhaarNumber" }.source)
        assertEquals("Test User", fields.first { it.key == "fullName" }.value)
        assertEquals("01/02/2000", fields.first { it.key == "dob" }.value)
        assertNotNull(fields.firstOrNull { it.key == "address" })
    }

    @Test fun rcNormalizesRegistrationNumber() {
        val text = "Registration Certificate\nRegistration No: PB 10 AB 1234\nOwner Name: Test Owner\nChassis No: abc 123\nEngine No: eng 456\nFuel Type: Petrol"
        val fields = RCParser().parse(text)
        assertEquals("PB10AB1234", fields.first { it.key == "registrationNumber" }.value)
        assertEquals("ABC123", fields.first { it.key == "chassisNumber" }.value)
        assertTrue(fields.any { it.key == "fuelType" && it.value == "Petrol" })
    }

    @Test fun classifierSeparatesSyntheticDocuments() {
        assertEquals(DocumentType.AADHAAR, DocumentClassifier().classify("UIDAI Aadhaar 1234 1234 1234"))
        assertEquals(DocumentType.RC, DocumentClassifier().classify("Registration Certificate PB10AB1234 Chassis Engine Fuel"))
    }

    @Test fun parserUsesOcrLineConfidenceForFieldConfidence() {
        val scan = ScanResult(
            rawText = "UIDAI Aadhaar\nName: Test User",
            confidence = .92,
            lines = listOf(OcrLine("UIDAI Aadhaar", .96), OcrLine("Name: Test User", .62))
        )
        val name = AadhaarParser().parse(scan).first { it.key == "fullName" }
        assertEquals(.62, name.confidence, .0001)
    }

    @Test fun invalidDatesAreNotNormalizedIntoFields() {
        assertEquals(null, normalizeIndianDate("31/02/2000"))
        assertEquals("01/02/2000", normalizeIndianDate("1-2-00"))
    }
}
