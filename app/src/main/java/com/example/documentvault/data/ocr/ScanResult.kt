package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.ExtractedField
import java.util.Locale

data class OcrLine(
    val text: String,
    val confidence: Double,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f
)
data class ScanResult(val rawText: String, val confidence: Double, val lines: List<OcrLine> = emptyList())

fun applyOcrConfidence(fields: List<ExtractedField>, scan: ScanResult): List<ExtractedField> {
    val lines = scan.lines.filter { it.confidence > 0.0 }
    return fields.map { field ->
        val value = normalizeForConfidence(field.value)
        val matching = lines.filter { line ->
            val text = normalizeForConfidence(line.text)
            value.isNotBlank() && text.contains(value) ||
                field.value.split(Regex("[^\\p{L}\\p{N}]+"))
                    .map(::normalizeForConfidence)
                    .filter { it.length >= 3 }
                    .any(text::contains)
        }
        val measured = matching.maxOfOrNull(OcrLine::confidence) ?: scan.confidence
        field.copy(confidence = minOf(field.confidence, measured.coerceIn(0.0, 1.0)))
    }
}

private fun normalizeForConfidence(value: String) = value.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)
