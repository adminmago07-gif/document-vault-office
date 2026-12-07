package com.example.documentvault.ui.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import com.example.documentvault.data.mapping.FieldMatcher
import com.example.documentvault.data.model.ExtractedField
import com.example.documentvault.data.model.ImportedFormField
import com.example.documentvault.data.ocr.DocumentScanner
import com.example.documentvault.data.repository.DocxFormFiller
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class FormImportViewModel @Inject constructor(
    private val scanner: DocumentScanner,
    private val matcher: FieldMatcher
) : ViewModel() {
    suspend fun analyzePage(
        bitmap: Bitmap,
        candidates: List<ExtractedField>,
        pageIndex: Int
    ): List<ImportedFormField> {
        val valuesByKey = candidates.associateBy { it.key }
        if (valuesByKey.isEmpty()) return emptyList()
        return scanner.scan(bitmap).lines.mapNotNull { line ->
            val sourceKey = matcher.match(line.text, valuesByKey.keys) ?: return@mapNotNull null
            val source = valuesByKey[sourceKey] ?: return@mapNotNull null
            ImportedFormField(
                formLabel = line.text,
                sourceKey = sourceKey,
                sourceLabel = source.label,
                suggestedValue = source.value,
                confidence = line.confidence,
                pageIndex = pageIndex,
                left = line.left,
                top = line.top,
                right = line.right,
                bottom = line.bottom
            )
        }.distinctBy { listOf(it.pageIndex, it.sourceKey, it.left, it.top) }
    }

    fun inspectDocx(bytes: ByteArray, candidates: List<ExtractedField>): List<ImportedFormField> =
        DocxFormFiller.inspect(bytes, candidates, matcher)

    fun fillDocx(bytes: ByteArray, valuesByKey: Map<String, String>): ByteArray =
        DocxFormFiller.fill(bytes, valuesByKey, matcher)
}
