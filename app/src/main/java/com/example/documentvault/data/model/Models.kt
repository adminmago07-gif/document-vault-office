package com.example.documentvault.data.model

import java.util.UUID

enum class DocumentType { AADHAAR, RC, UNKNOWN, PAN }

data class ExtractedField(
    val key: String,
    val label: String,
    val value: String,
    val confidence: Double,
    val source: DocumentType,
    val timestamp: Long = System.currentTimeMillis()
)

data class DocumentRecord(
    val id: String = UUID.randomUUID().toString(),
    val profileId: String,
    val type: DocumentType,
    val title: String,
    val fields: List<ExtractedField>,
    val originalImagePath: String? = null,
    val verified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class UserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val fields: Map<String, String> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class FormField(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val key: String,
    val order: Int = 0,
    val mappedSourceKey: String? = null
)

data class FormTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val fields: List<FormField> = emptyList()
)

data class AppSettings(
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val requireSensitiveFieldAuth: Boolean = true,
    val preventScreenshots: Boolean = true,
    val clipboardClearSeconds: Int = 30,
    val selectedProfileId: String? = null,
    val highConfidenceThreshold: Double = 0.90,
    val reviewConfidenceThreshold: Double = 0.70
)
