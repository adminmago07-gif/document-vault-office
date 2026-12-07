package com.example.documentvault.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.example.documentvault.data.model.ImportedFormField
import java.io.ByteArrayOutputStream

internal object FormFileFiller {
    fun readDocx(context: Context, uri: Uri): ByteArray {
        val input = context.contentResolver.openInputStream(uri) ?: error("This DOCX file could not be opened.")
        val output = ByteArrayOutputStream()
        input.use { stream ->
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 32 * 1024 * 1024) { "Choose a DOCX file smaller than 32 MB." }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    fun decodeImage(context: Context, uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image could not be opened." }
        val sample = kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / 3200.0).toInt().coerceAtLeast(1)
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("This image could not be opened.")
    }

    suspend fun renderPdfPages(context: Context, uri: Uri, consume: suspend (Int, Bitmap) -> Unit) {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("This PDF could not be opened. Choose a local PDF copy and try again.")
        descriptor.use { fileDescriptor ->
            PdfRenderer(fileDescriptor).use { renderer ->
                require(renderer.pageCount in 1..20) { "Choose a PDF with 1 to 20 pages." }
                for (index in 0 until renderer.pageCount) {
                    renderer.openPage(index).use { page ->
                        val scale = minOf(2f, 3200f / maxOf(page.width, page.height))
                        val bitmap = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        val matrix = Matrix().apply { setScale(scale, scale) }
                        page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        try {
                            consume(index, bitmap)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
    }

    fun fillImage(
        context: Context,
        uri: Uri,
        mimeType: String,
        fields: List<ImportedFormField>,
        valuesByFieldId: Map<String, String>
    ): ByteArray {
        val decoded = decodeImage(context, uri)
        val bitmap = decoded.copy(Bitmap.Config.ARGB_8888, true) ?: error("This image format cannot be edited.")
        decoded.recycle()
        try {
            val canvas = Canvas(bitmap)
            fields.forEach { field ->
                val value = valuesByFieldId[field.id]?.takeIf(String::isNotBlank) ?: return@forEach
                drawField(canvas, bitmap.width, bitmap.height, field, value)
            }
            val output = ByteArrayOutputStream()
            val format = if (mimeType.equals("image/png", true)) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            check(bitmap.compress(format, 95, output)) { "The filled image could not be written." }
            return output.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    fun fillPdf(
        context: Context,
        uri: Uri,
        fields: List<ImportedFormField>,
        valuesByFieldId: Map<String, String>
    ): ByteArray {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("This PDF could not be opened. Choose a local PDF copy and try again.")
        val result = ByteArrayOutputStream()
        val outputDocument = PdfDocument()
        try {
            descriptor.use { fileDescriptor ->
                PdfRenderer(fileDescriptor).use { renderer ->
                    require(renderer.pageCount in 1..20) { "Choose a PDF with 1 to 20 pages." }
                    for (index in 0 until renderer.pageCount) {
                        renderer.openPage(index).use { sourcePage ->
                            val scale = minOf(2f, 3200f / maxOf(sourcePage.width, sourcePage.height))
                            val bitmap = Bitmap.createBitmap(
                                (sourcePage.width * scale).toInt().coerceAtLeast(1),
                                (sourcePage.height * scale).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            try {
                                sourcePage.render(bitmap, null, Matrix().apply { setScale(scale, scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val outputPage = outputDocument.startPage(
                                    PdfDocument.PageInfo.Builder(sourcePage.width, sourcePage.height, index + 1).create()
                                )
                                outputPage.canvas.drawBitmap(
                                    bitmap,
                                    null,
                                    Rect(0, 0, sourcePage.width, sourcePage.height),
                                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                                )
                                fields.filter { it.pageIndex == index }.forEach { field ->
                                    val value = valuesByFieldId[field.id]?.takeIf(String::isNotBlank) ?: return@forEach
                                    drawField(outputPage.canvas, sourcePage.width, sourcePage.height, field, value)
                                }
                                outputDocument.finishPage(outputPage)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            outputDocument.writeTo(result)
            return result.toByteArray()
        } finally {
            outputDocument.close()
        }
    }

    private fun drawField(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        field: ImportedFormField,
        value: String
    ) {
        val textSize = (pageHeight * .014f).coerceIn(12f, 32f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(22, 51, 86)
            this.textSize = textSize
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        val width = paint.measureText(value).coerceAtMost(pageWidth * .72f)
        var x = field.right * pageWidth + textSize * .35f
        var baseline = field.bottom * pageHeight + textSize * .95f
        if (x + width > pageWidth - textSize * .4f) {
            x = field.left * pageWidth
            baseline = field.bottom * pageHeight + textSize * 1.2f
        }
        x = x.coerceIn(textSize * .4f, (pageWidth - width - textSize * .4f).coerceAtLeast(textSize * .4f))
        baseline = baseline.coerceIn(textSize, (pageHeight - textSize * .35f).toFloat())
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 230 }
        canvas.drawRoundRect(
            RectF(x - textSize * .2f, baseline - textSize * 1.05f, x + width + textSize * .2f, baseline + textSize * .2f),
            textSize * .12f,
            textSize * .12f,
            background
        )
        canvas.drawText(value, x, baseline, paint)
    }
}
