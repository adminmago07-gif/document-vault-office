package com.example.documentvault.data.ocr

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

interface DocumentScanner {
    suspend fun scan(image: Bitmap): ScanResult
}

class MlKitOcrEngine @Inject constructor() : DocumentScanner {
    override suspend fun scan(image: Bitmap): ScanResult = withContext(Dispatchers.Default) {
        val input = InputImage.fromBitmap(image, 0)
        val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        try {
            val latinTask = latin.process(input)
            val devanagariTask = devanagari.process(input)
            val latinText = runCatching { Tasks.await(latinTask) }.getOrNull()
            val devanagariText = runCatching { Tasks.await(devanagariTask) }.getOrNull()
            val combinedText = listOfNotNull(latinText?.text, devanagariText?.text)
                .filter(String::isNotBlank)
                .joinToString("\n")
            if (combinedText.isBlank()) error("No OCR text")

            val lines = listOfNotNull(latinText, devanagariText)
                .flatMap { it.textBlocks }
                .flatMap { it.lines }
                .map { line ->
                    val bounds = line.boundingBox
                    OcrLine(
                        text = line.text,
                        confidence = line.confidence.toDouble().coerceIn(0.0, 1.0),
                        left = (bounds?.left?.toFloat() ?: 0f) / image.width,
                        top = (bounds?.top?.toFloat() ?: 0f) / image.height,
                        right = (bounds?.right?.toFloat() ?: 0f) / image.width,
                        bottom = (bounds?.bottom?.toFloat() ?: 0f) / image.height
                    )
                }
                .filter { it.text.isNotBlank() }
            val availableConfidence = lines.map { it.confidence }.filter { it > 0.0 }
            val confidence = if (availableConfidence.isEmpty()) 0.5 else availableConfidence.average()
            ScanResult(combinedText, confidence, lines)
        } finally {
            latin.close()
            devanagari.close()
        }
    }
}
