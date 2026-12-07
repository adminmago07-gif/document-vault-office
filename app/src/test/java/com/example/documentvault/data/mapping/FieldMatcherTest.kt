package com.example.documentvault.data.mapping

import org.junit.Assert.assertEquals
import org.junit.Test

class FieldMatcherTest {
    private val matcher = FieldMatcher()

    @Test fun commonLabelsMapToCanonicalKeys() {
        val keys = listOf("fullName", "dob", "yearOfBirth", "gender", "aadhaarNumber", "registrationNumber", "mobileNumber")
        assertEquals("fullName", matcher.match("Applicant Name", keys))
        assertEquals("dob", matcher.match("Date of Birth", keys))
        assertEquals("registrationNumber", matcher.match("Vehicle Registration No", keys))
        assertEquals("yearOfBirth", matcher.match("YOB", keys))
    }
}
