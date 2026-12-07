package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.model.ExtractedField
import java.util.Locale
import javax.inject.Inject

class AadhaarParser @Inject constructor() {
    fun parse(scan: ScanResult): List<ExtractedField> = applyOcrConfidence(parse(scan.rawText), scan)

    fun parse(text: String): List<ExtractedField> {
        val now = System.currentTimeMillis()
        val out = mutableListOf<ExtractedField>()
        findAadhaar(text)?.let { out += field("aadhaarNumber", "Aadhaar Number", it, .98, now) }
        label(text, listOf("Name", "नाम"))?.let { out += field("fullName", "Full Name", it, .86, now) }
        dob(text)?.let { out += field("dob", "Date of Birth", it, .95, now) }
        label(text, listOf("Year of Birth", "YOB", "जन्म वर्ष"))?.let { value ->
            Regex("(?<!\\d)(19\\d{2}|20\\d{2})(?!\\d)").find(value)?.value?.let {
                out += field("yearOfBirth", "Year of Birth", it, .86, now)
            }
        }
        gender(text)?.let { out += field("gender", "Gender", it, .93, now) }
        label(text, listOf("VID"))?.let { value ->
            val digits = value.filter(Char::isDigit)
            if (digits.length in 12..16) out += field("vid", "VID", digits, .84, now)
        }
        label(text, listOf("Mobile", "Mobile No", "मोबाइल"))?.let { value ->
            val digits = value.replace(" ", "").replace("-", "")
            if (Regex("[6-9]\\d{9}").matches(digits)) out += field("mobileNumber", "Mobile Number", digits, .90, now)
        }
        label(text, listOf("Enrolment", "Enrollment", "Acknowledgement"))?.let {
            if (it.length >= 6) out += field("enrollmentNumber", "Enrolment / Acknowledgement No.", it, .78, now)
        }
        address(text)?.let { out += field("address", "Address", it, .80, now) }
        return out.groupBy { it.key }.values.mapNotNull { it.maxByOrNull(ExtractedField::confidence) }
    }

    private fun field(k: String, l: String, v: String, c: Double, t: Long) =
        ExtractedField(k, l, v.trim(), c, DocumentType.AADHAAR, t)

    private fun findAadhaar(text: String): String? {
        val match = Regex("(?<!\\d)(\\d{4})[ .-]?(\\d{4})[ .-]?(\\d{4})(?!\\d)").find(text) ?: return null
        val digits = match.groupValues.drop(1).joinToString("")
        return if (Verhoeff.isValid(digits)) digits.chunked(4).joinToString(" ") else null
    }

    private fun gender(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            Regex("\\bmale\\b").containsMatchIn(lower) || text.contains("पुरुष") -> "Male"
            Regex("\\bfemale\\b").containsMatchIn(lower) || text.contains("महिला") -> "Female"
            else -> null
        }
    }

    private fun dob(text: String): String? {
        val labelled = Regex("(?i)(?:dob|date of birth|जन्म\\s*तिथि)\\s*[:\\-]?\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})")
            .find(text)?.groupValues?.get(1)
        val value = labelled ?: Regex("(?<!\\d)(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})(?!\\d)")
            .find(text)?.groupValues?.get(1)
        return value?.let(::normalizeIndianDate)
    }

    private fun label(text: String, labels: List<String>): String? {
        val lines = text.lines().map(String::trim).filter(String::isNotBlank)
        for (label in labels) {
            val rx = Regex("(?i)${Regex.escape(label)}\\s*[:\\-]?\\s*(.+)")
            lines.firstNotNullOfOrNull { rx.find(it)?.groupValues?.get(1)?.trim()?.takeIf(String::isNotBlank) }
                ?.let { return clean(it) }
            val index = lines.indexOfFirst { it.contains(label, ignoreCase = true) }
            if (index >= 0 && index + 1 < lines.size) return clean(lines[index + 1])
        }
        return null
    }

    private fun address(text: String): String? {
        val lines = text.lines().map(String::trim).filter(String::isNotBlank)
        val index = lines.indexOfFirst { it.contains("address", true) || it.contains("पता") }
        if (index < 0) return null
        val result = mutableListOf<String>()
        val first = lines[index].substringAfter(':', "").trim()
        if (first.isNotBlank() && first != lines[index]) result += first
        for (i in index + 1 until minOf(lines.size, index + 6)) {
            if (Regex("(?i)^(name|dob|gender|mobile|vid|aadhaar|enrolment)\\b").containsMatchIn(lines[i])) break
            result += lines[i]
        }
        return result.joinToString(", ").takeIf { it.length >= 5 }
    }

    private fun clean(value: String) = value.replace(Regex("\\s+"), " ").trim().trim(':', '-')
}
