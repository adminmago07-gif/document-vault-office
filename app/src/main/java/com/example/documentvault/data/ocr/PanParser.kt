package com.example.documentvault.data.ocr

import com.example.documentvault.data.model.DocumentType
import com.example.documentvault.data.model.ExtractedField
import java.util.Locale
import javax.inject.Inject

/**
 * PAN card parser (purana aur naya dono layout).
 * Naya PAN: "Name" / "Father's Name" label ke neeche value.
 * Purana PAN: "INCOME TAX DEPARTMENT" ke baad pehli do naam lines (naam, pita ka naam), phir DOB.
 */
class PanParser @Inject constructor() {
    fun parse(scan: ScanResult): List<ExtractedField> = applyOcrConfidence(parse(scan.rawText), scan)

    fun parse(text: String): List<ExtractedField> {
        val now = System.currentTimeMillis()
        val out = mutableListOf<ExtractedField>()
        val lines = text.lines().map { it.replace(Regex("\\s+"), " ").trim() }.filter(String::isNotBlank)

        findPan(text)?.let { out += field("panNumber", "PAN Number", it, .96, now) }

        val nameByLabel = valueAfterLabel(lines, Regex("(?i)(^|/|\\s)name\\b"), excludeFather = true)
        val fatherByLabel = valueAfterLabel(lines, Regex("(?i)father'?s?\\s*name"), excludeFather = false)

        var name = nameByLabel
        var father = fatherByLabel
        if (name == null || father == null) {
            val candidates = oldLayoutNames(lines)
            if (name == null) name = candidates.getOrNull(0)
            if (father == null) father = candidates.firstOrNull { it != name }
        }
        name?.let { out += field("fullName", "Full Name", it, if (nameByLabel != null) .90 else .82, now) }
        father?.let { out += field("fatherName", "Father's Name", it, if (fatherByLabel != null) .88 else .78, now) }

        Regex("(?<!\\d)(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4})(?!\\d)").find(text)?.groupValues?.get(1)
            ?.let(::normalizeIndianDate)
            ?.let { out += field("dob", "Date of Birth", it, .93, now) }

        return out.groupBy { it.key }.values.mapNotNull { it.maxByOrNull(ExtractedField::confidence) }
    }

    private fun field(k: String, l: String, v: String, c: Double, t: Long) =
        ExtractedField(k, l, v.trim(), c, DocumentType.PAN, t)

    /** PAN format AAAAA9999A; OCR ki aam galtiyan (O/0, I/1, S/5, B/8, Z/2) theek karta hai. */
    private fun findPan(text: String): String? {
        val tokens = text.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9\\s]"), " ").split(Regex("\\s+")).filter(String::isNotBlank)
        tokens.forEach { fixPan(it)?.let { pan -> return pan } }
        for (i in tokens.indices) {
            if (tokens[i].length >= 10) continue
            val two = tokens[i] + tokens.getOrElse(i + 1) { "" }
            val three = two + tokens.getOrElse(i + 2) { "" }
            listOf(two, three).forEach { candidate -> if (candidate.length == 10) fixPan(candidate)?.let { return it } }
        }
        return null
    }

    private fun fixPan(token: String): String? {
        if (token.length != 10 || !token[9].isLetter()) return null
        if (token.substring(5, 9).count(Char::isDigit) < 2) return null
        val toDigit = mapOf('O' to '0', 'D' to '0', 'Q' to '0', 'I' to '1', 'L' to '1', 'Z' to '2', 'S' to '5', 'B' to '8', 'G' to '6', 'T' to '7')
        val toLetter = mapOf('0' to 'O', '1' to 'I', '2' to 'Z', '5' to 'S', '8' to 'B', '6' to 'G', '7' to 'T', '4' to 'A')
        val fixed = token.mapIndexed { i, c -> if (i < 5 || i == 9) toLetter[c] ?: c else toDigit[c] ?: c }.joinToString("")
        return fixed.takeIf { Regex("^[A-Z]{3}[ABCFGHLJPT][A-Z]\\d{4}[A-Z]$").matches(it) }
    }

    private val skipWords = Regex("(?i)(income|tax|department|govt|government|india|permanent|account|number|card|signature|father|name|date|birth|e-?pan)")

    /** Asli naam jaisa: 1-5 shabd, sirf letters, Title Case ya CAPS. */
    private fun looksLikeName(value: String): Boolean {
        if (value.any(Char::isDigit) || skipWords.containsMatchIn(value)) return false
        val words = value.replace(Regex("[.']"), " ").trim().split(Regex("\\s+")).filter(String::isNotBlank)
        if (words.isEmpty() || words.size > 5) return false
        if (!words.all { w -> w.all(Char::isLetter) && (w == w.uppercase(Locale.ROOT) || (w[0].isUpperCase() && w.drop(1) == w.drop(1).lowercase(Locale.ROOT))) }) return false
        val long = words.filter { it.length >= 3 }
        return long.isNotEmpty() && long.sumOf { it.length } >= 4 && words.count { it.length <= 2 } <= 1
    }

    private fun tidy(value: String) = value.replace(Regex("[^A-Za-z .']"), " ").replace(Regex("\\s+"), " ").trim().uppercase(Locale.ROOT)

    private fun valueAfterLabel(lines: List<String>, label: Regex, excludeFather: Boolean): String? {
        lines.forEachIndexed { i, line ->
            val m = label.find(line) ?: return@forEachIndexed
            if (excludeFather && line.contains("father", ignoreCase = true)) return@forEachIndexed
            val rest = line.substring(m.range.last + 1).trim().trimStart(':', '-', '/', ' ')
            if (looksLikeName(rest)) return tidy(rest)
            val next = lines.getOrNull(i + 1) ?: return@forEachIndexed
            if (looksLikeName(next)) return tidy(next)
        }
        return null
    }

    private fun oldLayoutNames(lines: List<String>): List<String> {
        var from = 0
        for (i in lines.indices) {
            if (Regex("(?i)(income|department|govt|india)").containsMatchIn(lines[i])) from = i + 1 else if (from > 0) break
        }
        var to = lines.size
        for (i in from until lines.size) {
            if (Regex("\\d{1,2}[/-]\\d{1,2}[/-]\\d{4}").containsMatchIn(lines[i]) || lines[i].contains("permanent", true) || lines[i].contains("account", true)) { to = i; break }
        }
        return lines.subList(from, maxOf(from, to))
            .filter { looksLikeName(it) && it == it.uppercase(Locale.ROOT) }
            .map(::tidy)
            .distinct()
    }
}
