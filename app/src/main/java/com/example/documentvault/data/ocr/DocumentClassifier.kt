package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.DocumentType
import javax.inject.Inject

class DocumentClassifier @Inject constructor() {
    fun classify(text: String): DocumentType {
        val value = text.lowercase()
        val aadhaarTerms = listOf("aadhaar", "uidai", "unique identification", "vid")
        val rcTerms = listOf("registration certificate", "vehicle class", "chassis", "engine no", "registration no", "regn no", "fuel")
        val panTerms = listOf("income tax", "permanent account", "account number card", "आयकर", "e-pan")
        val aadhaarScore = aadhaarTerms.count(value::contains) + if (Regex("\\b\\d{4}\\s?\\d{4}\\s?\\d{4}\\b").containsMatchIn(value)) 2 else 0
        val rcScore = rcTerms.count(value::contains) + if (Regex("\\b[A-Z]{2}[ -]?\\d{1,2}[ -]?[A-Z]{1,3}[ -]?\\d{4}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) 2 else 0
        val panScore = panTerms.count(value::contains) + if (Regex("\\b[A-Z]{3}[ABCFGHLJPT][A-Z]\\d{4}[A-Z]\\b").containsMatchIn(text.uppercase())) 2 else 0
        return when {
            panScore >= 2 && panScore >= aadhaarScore && panScore >= rcScore -> DocumentType.PAN
            aadhaarScore >= 2 && aadhaarScore >= rcScore -> DocumentType.AADHAAR
            rcScore >= 2 -> DocumentType.RC
            else -> DocumentType.UNKNOWN
        }
    }
}
