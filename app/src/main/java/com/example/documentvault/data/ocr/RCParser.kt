package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.model.ExtractedField
import java.util.Locale
import javax.inject.Inject

class RCParser @Inject constructor() {
    fun parse(scan: ScanResult): List<ExtractedField> = applyOcrConfidence(parse(scan.rawText), scan)

    fun parse(text: String): List<ExtractedField> {
        val now = System.currentTimeMillis()
        val out = mutableListOf<ExtractedField>()
        reg(text)?.let { out += field("registrationNumber", "Registration Number", it, .96, now) }
        label(text, listOf("Owner Name", "Registered Owner", "Owner"))?.let { out += field("ownerName", "Owner Name", it, .88, now) }
        label(text, listOf("Father Name", "Father/Husband Name", "S/W", "D/W", "C/O"))?.let { out += field("fatherName", "Father/Husband Name", it, .82, now) }
        label(text, listOf("Vehicle Class", "Class of Vehicle"))?.let { out += field("vehicleClass", "Vehicle Class", it, .87, now) }
        label(text, listOf("Manufacturer", "Maker"))?.let { out += field("manufacturer", "Manufacturer", it, .86, now) }
        label(text, listOf("Model", "Maker's Model", "Model Name"))?.let { out += field("model", "Model", it, .86, now) }
        label(text, listOf("Fuel", "Fuel Type"))?.let { out += field("fuelType", "Fuel Type", it, .86, now) }
        label(text, listOf("Colour", "Color"))?.let { out += field("color", "Colour", it, .82, now) }
        label(text, listOf("Chassis", "Chassis No", "Chassis Number"))?.let { out += field("chassisNumber", "Chassis Number", upper(it), .90, now) }
        label(text, listOf("Engine", "Engine No", "Engine Number"))?.let { out += field("engineNumber", "Engine Number", upper(it), .90, now) }
        dateLabel(text, listOf("Registration Date", "Regn. Date", "Date of Registration"))?.let { out += field("registrationDate", "Registration Date", it, .92, now) }
        dateLabel(text, listOf("Date of Manufacture", "Mfg Date"))?.let { out += field("manufactureDate", "Date of Manufacture", it, .90, now) }
        dateLabel(text, listOf("Validity", "Valid Upto", "Registration Validity"))?.let { out += field("validity", "Vehicle / RC Validity", it, .84, now) }
        dateLabel(text, listOf("Insurance"))?.let { out += field("insuranceValidity", "Insurance Validity", it, .80, now) }
        dateLabel(text, listOf("PUC"))?.let { out += field("pucValidity", "PUC Validity", it, .80, now) }
        label(text, listOf("Financier", "Hypothecation", "Hire Purchase"))?.let { out += field("hypothecation", "Financing / Hypothecation", it, .80, now) }
        label(text, listOf("Address", "Registered Address"))?.let { out += field("address", "Address", it, .78, now) }
        return out.groupBy { it.key }.values.mapNotNull { it.maxByOrNull(ExtractedField::confidence) }
    }

    private fun reg(text: String): String? = Regex("(?i)\\b([A-Z]{2})[ -]?(\\d{1,2})[ -]?([A-Z]{1,3})[ -]?(\\d{4})\\b")
        .find(text)?.let { it.groupValues.drop(1).joinToString("").uppercase(Locale.ROOT) }

    private fun dateLabel(text: String, labels: List<String>): String? {
        labels.forEach { label ->
                Regex("(?i)${Regex.escape(label)}[^0-9]*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})")
                .find(text)?.groupValues?.get(1)?.let { normalizeIndianDate(it)?.let { normalized -> return normalized } }
        }
        return null
    }

    private fun label(text: String, labels: List<String>): String? {
        val lines = text.lines().map(String::trim).filter(String::isNotBlank)
        // Prefer the most specific label (for example, "Chassis Number"
        // before "Chassis") so its suffix does not leak into the value.
        for (label in labels.sortedByDescending { it.length }) {
            val rx = Regex("(?i)${Regex.escape(label)}\\s*[:\\-]?\\s*(.+)")
            lines.firstNotNullOfOrNull { rx.find(it)?.groupValues?.get(1)?.trim()?.takeIf(String::isNotBlank) }
                ?.let { return clean(it) }
            val index = lines.indexOfFirst { it.contains(label, true) }
            if (index >= 0 && index + 1 < lines.size) return clean(lines[index + 1])
        }
        return null
    }

    private fun clean(value: String) = value.replace(Regex("\\s+"), " ").trim().trim(':', '-')
    private fun upper(value: String) = clean(value).replace(Regex("\\s+"), "").uppercase(Locale.ROOT)
    private fun field(k: String, l: String, v: String, c: Double, t: Long) = ExtractedField(k, l, v, c, DocumentType.RC, t)
}
