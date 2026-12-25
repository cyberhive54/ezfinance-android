package com.ezfinance.app.ui.feature.reports

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

/**
 * Minimal, dependency-free PDF renderer using Android's built-in [PdfDocument].
 * Pure report content is built by [buildPdfReport] so layout/data stay
 * JVM-testable while this class handles only drawing and pagination.
 */
object PdfReportWriter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_BOTTOM = PAGE_HEIGHT - MARGIN - 20f

    fun write(report: PdfReportData): ByteArray {
        val document = PdfDocument()
        val out = ByteArrayOutputStream()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 31)
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(70, 78, 90)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 128, 140)
            textSize = 9.5f
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 31)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 36, 46)
            textSize = 10.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 24, 31)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(105, 113, 126)
            textSize = 9f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 128, 140)
            textSize = 8.5f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(190, 197, 207)
            strokeWidth = 1f
        }
        val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 230, 236)
            strokeWidth = 0.7f
        }

        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = MARGIN

        fun finishPage() {
            currentPage?.let {
                document.finishPage(it)
                currentPage = null
                canvas = null
            }
        }

        fun startPage() {
            finishPage()
            pageNumber += 1
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = document.startPage(info)
            currentPage = page
            canvas = page.canvas
            y = MARGIN
            page.canvas.drawText("Page $pageNumber · ${report.title}", MARGIN, PAGE_HEIGHT - 22f, footerPaint)
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > CONTENT_BOTTOM) startPage()
        }

        fun wrappedLines(text: String, paint: Paint, maxWidth: Float): List<String> {
            if (text.isBlank()) return listOf("")
            val lines = mutableListOf<String>()
            var current = ""
            for (word in text.trim().split(Regex("\\s+"))) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    if (paint.measureText(word) <= maxWidth) {
                        current = word
                    } else {
                        var chunk = ""
                        for (ch in word) {
                            val next = chunk + ch
                            if (paint.measureText(next) > maxWidth && chunk.isNotEmpty()) {
                                lines.add(chunk)
                                chunk = ch.toString()
                            } else {
                                chunk = next
                            }
                        }
                        current = chunk
                    }
                }
            }
            if (current.isNotEmpty() || lines.isEmpty()) lines.add(current)
            return lines
        }

        try {
            startPage()
            val first = canvas ?: error("PDF page could not be created")
            first.drawText(report.title, MARGIN, y + 24f, titlePaint)
            y += 36f
            wrappedLines(report.subtitle, subtitlePaint, PAGE_WIDTH - 2 * MARGIN).forEach { line ->
                canvas?.drawText(line, MARGIN, y, subtitlePaint)
                y += 15f
            }
            canvas?.drawText("Generated ${report.generatedAt}", MARGIN, y, metaPaint)
            y += 10f
            canvas?.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
            y += 18f

            for (section in report.sections) {
                ensureSpace(34f)
                canvas?.drawText(section.heading, MARGIN, y, headingPaint)
                y += 7f
                canvas?.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, hairlinePaint)
                y += 15f
                for (line in section.lines) {
                    val labelMaxWidth = PAGE_WIDTH - 2 * MARGIN - 120f
                    val labelLines = wrappedLines(line.label, labelPaint, labelMaxWidth)
                    val detailLines = if (line.detail.isBlank()) emptyList()
                    else wrappedLines(line.detail, detailPaint, labelMaxWidth)
                    val blockHeight = labelLines.size * 14f + detailLines.size * 12f + 7f
                    ensureSpace(blockHeight)
                    val c = canvas ?: continue
                    val firstLineY = y + 11f
                    var lineY = firstLineY
                    labelLines.forEach { text ->
                        c.drawText(text, MARGIN, lineY, labelPaint)
                        lineY += 14f
                    }
                    val valueX = (PAGE_WIDTH - MARGIN - valuePaint.measureText(line.value)).coerceAtLeast(MARGIN + 130f)
                    c.drawText(line.value, valueX, firstLineY, valuePaint)
                    lineY = firstLineY + labelLines.size * 12f + 2f
                    detailLines.forEach { text ->
                        c.drawText(text, MARGIN, lineY, detailPaint)
                        lineY += 12f
                    }
                    y = maxOf(y + blockHeight, lineY + 2f)
                }
                y += 6f
            }

            if (report.footerNote.isNotBlank()) {
                val noteLines = wrappedLines(report.footerNote, footerPaint, PAGE_WIDTH - 2 * MARGIN)
                ensureSpace(noteLines.size * 11f + 12f)
                var footerY = y + 8f
                noteLines.forEach { line ->
                    canvas?.drawText(line, MARGIN, footerY, footerPaint)
                    footerY += 11f
                }
            }

            finishPage()
            document.writeTo(out)
        } finally {
            document.close()
        }
        return out.toByteArray()
    }
}
