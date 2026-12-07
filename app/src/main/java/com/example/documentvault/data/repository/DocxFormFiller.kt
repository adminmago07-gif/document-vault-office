package com.example.documentvault.data.repository

import com.example.documentvault.data.mapping.FieldMatcher
import com.example.documentvault.data.model.ExtractedField
import com.example.documentvault.data.model.ImportedFormField
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object DocxFormFiller {
    private const val documentXml = "word/document.xml"
    private val textRun = Regex("(<w:t\\b[^>]*>)(.*?)(</w:t>)", RegexOption.DOT_MATCHES_ALL)
    private val placeholders = Regex("\\{\\{\\s*([^{}]+?)\\s*}}|\\$\\{\\s*([^{}]+?)\\s*}|\\[\\[\\s*([^\\[\\]]+?)\\s*]]")
    private val labeledBlanks = Regex("([\\p{L}][\\p{L}0-9 /()_.-]{0,48}:\\s*)(_{3,}|-{3,}|\\.{3,})")

    fun inspect(bytes: ByteArray, candidates: List<ExtractedField>, matcher: FieldMatcher): List<ImportedFormField> {
        val xml = readDocumentXml(bytes)
        val byKey = candidates.associateBy { it.key }
        val slots = mutableListOf<ImportedFormField>()
        textRun.findAll(xml).forEach runLoop@{ run ->
            val content = decodeXml(run.groupValues[2])
            placeholders.findAll(content).forEach tokenLoop@{ token ->
                val label = token.groups.drop(1).firstNotNullOfOrNull { it?.value } ?: return@tokenLoop
                addSlot(slots, label, byKey, matcher)
            }
            labeledBlanks.findAll(content).forEach blankLoop@{ blank ->
                val label = blank.groupValues[1].substringBefore(':').trim()
                addSlot(slots, label, byKey, matcher)
            }
        }
        return slots
    }

    fun fill(bytes: ByteArray, valuesByKey: Map<String, String>, matcher: FieldMatcher): ByteArray {
        require(valuesByKey.isNotEmpty()) { "Choose at least one field to fill." }
        val output = ByteArrayOutputStream(bytes.size)
        ZipInputStream(ByteArrayInputStream(bytes)).use { source ->
            ZipOutputStream(output).use { target ->
                var entry = source.nextEntry
                while (entry != null) {
                    val entryBytes = source.readBytes()
                    val newEntry = ZipEntry(entry.name).apply {
                        if (entry.time >= 0L) time = entry.time
                        comment = entry.comment
                    }
                    target.putNextEntry(newEntry)
                    if (entry.name == documentXml) {
                        val xml = entryBytes.toString(StandardCharsets.UTF_8)
                        val filled = textRun.replace(xml) { run ->
                            val original = decodeXml(run.groupValues[2])
                            val withTokens = placeholders.replace(original) tokenLoop@{ token ->
                                val label = token.groups.drop(1).firstNotNullOfOrNull { it?.value }
                                    ?: return@tokenLoop token.value
                                val key = matcher.match(label, valuesByKey.keys) ?: return@tokenLoop token.value
                                valuesByKey[key]?.takeIf(String::isNotBlank) ?: token.value
                            }
                            val withLabeledBlanks = labeledBlanks.replace(withTokens) blankLoop@{ blank ->
                                val label = blank.groupValues[1].substringBefore(':').trim()
                                val key = matcher.match(label, valuesByKey.keys) ?: return@blankLoop blank.value
                                val value = valuesByKey[key]?.takeIf(String::isNotBlank) ?: return@blankLoop blank.value
                                blank.groupValues[1] + value
                            }
                            if (withLabeledBlanks == original) run.value
                            else run.groupValues[1] + escapeXml(withLabeledBlanks) + run.groupValues[3]
                        }
                        target.write(filled.toByteArray(StandardCharsets.UTF_8))
                    } else {
                        target.write(entryBytes)
                    }
                    target.closeEntry()
                    source.closeEntry()
                    entry = source.nextEntry
                }
            }
        }
        return output.toByteArray()
    }

    private fun addSlot(
        slots: MutableList<ImportedFormField>,
        label: String,
        candidates: Map<String, ExtractedField>,
        matcher: FieldMatcher
    ) {
        val key = matcher.match(label, candidates.keys) ?: return
        val field = candidates[key] ?: return
        slots += ImportedFormField(
            formLabel = label,
            sourceKey = key,
            sourceLabel = field.label,
            suggestedValue = field.value,
            confidence = field.confidence
        )
    }

    private fun readDocumentXml(bytes: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == documentXml) return zip.readBytes().toString(StandardCharsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        error("This file is not a supported DOCX document.")
    }

    private fun decodeXml(value: String): String = value
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
