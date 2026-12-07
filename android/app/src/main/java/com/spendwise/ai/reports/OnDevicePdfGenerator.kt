package com.spendwise.ai.reports

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.math.RoundingMode

data class ReportData(
    val month: String, // e.g. "2025-06"
    val income: BigDecimal,
    val fixedExpenses: BigDecimal,
    val savingsTarget: BigDecimal,
    val totalSpent: BigDecimal,
    val categoryTotals: Map<String, BigDecimal>,
    val projectedTotal: BigDecimal? = null
)

/**
 * Generates monthly PDF reports 100% ON-DEVICE using Android's native PdfDocument.
 *
 * PRIVACY GUARANTEES:
 * 1. Operates solely on aggregated figures already verified on device.
 * 2. Zero data is sent off the phone.
 * 3. Uses "Rs" instead of rupee glyph to avoid font-missing boxes.
 */
object OnDevicePdfGenerator {

    private const val PAGE_WIDTH = 595  // A4 standard points
    private const val PAGE_HEIGHT = 842

    private fun formatRs(amount: BigDecimal): String {
        val scaled = amount.setScale(2, RoundingMode.HALF_UP)
        return "Rs %,.2f".format(scaled.toDouble())
    }

    fun generateMonthlyPdf(data: ReportData, outputFile: File): File {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val available = data.income.subtract(data.fixedExpenses).subtract(data.savingsTarget).max(BigDecimal.ZERO)
        val remaining = available.subtract(data.totalSpent)

        // Paints
        val paintTitle = Paint().apply {
            color = Color.parseColor("#0A0F1F")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val paintSubtitle = Paint().apply {
            color = Color.parseColor("#555555")
            textSize = 10f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }

        val paintHeader = Paint().apply {
            color = Color.parseColor("#0A0F1F")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }

        val paintText = Paint().apply {
            color = Color.parseColor("#222222")
            textSize = 10f
            typeface = Typeface.DEFAULT
            isAntiAlias = true
        }

        val paintTextRight = Paint().apply {
            color = Color.parseColor("#222222")
            textSize = 10f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isAntiAlias = true
        }

        val paintLine = Paint().apply {
            color = Color.parseColor("#DDDDDD")
            strokeWidth = 1f
        }

        val paintBar = Paint().apply {
            color = Color.parseColor("#7C4DFF")
            isAntiAlias = true
        }

        var y = 50f
        val margin = 40f
        val contentWidth = PAGE_WIDTH - 2 * margin

        // 1. Header
        canvas.drawText("SpendWise AI - Monthly Report ${data.month}", margin, y, paintTitle)
        y += 18f
        canvas.drawText("Generated 100% on-device from your figures. Zero data left your phone.", margin, y, paintSubtitle)
        y += 24f

        canvas.drawLine(margin, y, margin + contentWidth, y, paintLine)
        y += 24f

        // 2. Budget Performance Section
        canvas.drawText("Budget Performance", margin, y, paintHeader)
        y += 18f

        val rows = listOf(
            "Monthly income" to formatRs(data.income),
            "Fixed expenses" to formatRs(data.fixedExpenses),
            "Savings target" to formatRs(data.savingsTarget),
            "Available spending budget" to formatRs(available),
            "Total spending" to formatRs(data.totalSpent),
            "Remaining budget" to formatRs(remaining)
        )

        val rowHeight = 20f
        for ((label, value) in rows) {
            canvas.drawText(label, margin + 8f, y + 14f, paintText)
            canvas.drawText(value, margin + contentWidth - 8f, y + 14f, paintTextRight)
            canvas.drawLine(margin, y + rowHeight, margin + contentWidth, y + rowHeight, paintLine)
            y += rowHeight
        }
        y += 25f

        // 3. Category Breakdown Section
        canvas.drawText("Category Spending Breakdown", margin, y, paintHeader)
        y += 18f

        val sortedCats = data.categoryTotals.toList().sortedByDescending { it.second }
        val maxCat = sortedCats.maxOfOrNull { it.second } ?: BigDecimal.ONE

        for ((cat, amt) in sortedCats) {
            canvas.drawText(cat, margin + 8f, y + 12f, paintText)

            // Draw progress bar
            val barMaxWidth = 180f
            val ratio = if (maxCat > BigDecimal.ZERO) amt.divide(maxCat, 4, RoundingMode.HALF_UP).toFloat() else 0f
            val barWidth = (ratio * barMaxWidth).coerceAtLeast(2f)

            val barRect = RectF(margin + 170f, y + 3f, margin + 170f + barWidth, y + 13f)
            canvas.drawRoundRect(barRect, 3f, 3f, paintBar)

            canvas.drawText(formatRs(amt), margin + contentWidth - 8f, y + 12f, paintTextRight)
            canvas.drawLine(margin, y + 18f, margin + contentWidth, y + 18f, paintLine)
            y += 22f
        }

        // 4. Projection note if present
        if (data.projectedTotal != null) {
            y += 15f
            canvas.drawText(
                "Estimated Month-End Forecast: ${formatRs(data.projectedTotal)} (statistical projection)",
                margin,
                y,
                paintSubtitle
            )
        }

        // 5. Disclaimer at page footer
        val footerY = PAGE_HEIGHT - 40f
        val paintDisclaimer = Paint().apply {
            color = Color.parseColor("#888888")
            textSize = 8f
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(
            "Calculated from detected notifications and manual entries. SpendWise is not a bank and never knows your account balance.",
            PAGE_WIDTH / 2f,
            footerY,
            paintDisclaimer
        )

        document.finishPage(page)

        FileOutputStream(outputFile).use { out ->
            document.writeTo(out)
            out.flush()
        }
        document.close()
        return outputFile
    }
}

