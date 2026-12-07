package com.example.documentvault.data.model

import java.util.UUID

data class ImportedFormField(
    val id: String = UUID.randomUUID().toString(),
    val formLabel: String,
    val sourceKey: String,
    val sourceLabel: String,
    val suggestedValue: String,
    val confidence: Double,
    val pageIndex: Int = 0,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f
)
