package com.example.documentvault.data.ocr

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun normalizeIndianDate(value: String): String? {
    val match = Regex("^(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2}|\\d{4})$").matchEntire(value.trim()) ?: return null
    val day = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    val yearText = match.groupValues[3]
    val year = yearText.toIntOrNull()?.let { if (yearText.length == 2) 2000 + it else it } ?: return null
    val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
    return date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT))
}
