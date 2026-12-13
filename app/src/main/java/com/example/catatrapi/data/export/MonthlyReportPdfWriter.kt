package com.example.catatrapi.data.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.catatrapi.domain.model.MonthlyExportReport
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.ui.components.CurrencyFormatter
import java.io.OutputStream
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * DB-05: Menghasilkan laporan keuangan bulanan dalam format PDF (ukuran A4 multi-halaman)
 * menggunakan [PdfDocument] bawaan Android tanpa dependensi eksternal.
 */
object MonthlyReportPdfWriter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val MARGIN_TOP = 40f
    private const val MARGIN_BOTTOM = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    private val ID_LOCALE = Locale.forLanguageTag("id-ID")
    private val MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", ID_LOCALE)
    private val DATE_SHORT_FMT = DateTimeFormatter.ofPattern("dd/MM/yy", ID_LOCALE)
    private val GENERATED_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ID_LOCALE)

    fun write(
        report: MonthlyExportReport,
        outputStream: OutputStream,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) {
        val document = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111318")
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#525866")
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111318")
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val headerCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F242D")
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F242D")
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val bodyRightPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                textSize = 8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val positivePaint = Paint(bodyRightPaint).apply {
                color = Color.parseColor("#166534")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val negativePaint = Paint(bodyRightPaint).apply {
                color = Color.parseColor("#991B1B")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F3F4F6")
                style = Paint.Style.FILL
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D1D5DB")
                strokeWidth = 0.8f
            }

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            fun drawFooter() {
                canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 28f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 28f, dividerPaint)
                canvas.drawText(
                    "CatatRapi — Laporan Keuangan Bulanan (${report.yearMonth}) · Halaman $pageNumber",
                    MARGIN_X,
                    PAGE_HEIGHT - 16f,
                    mutedPaint,
                )
            }

            fun startNewPage(sectionContinuationTitle: String? = null) {
                drawFooter()
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN_TOP
                if (sectionContinuationTitle != null) {
                    canvas.drawText(sectionContinuationTitle, MARGIN_X, y, sectionPaint)
                    y += 18f
                }
            }

            fun ensureSpace(neededHeight: Float, continuationTitle: String? = null) {
                if (y + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    startNewPage(continuationTitle)
                }
            }

            val monthTitle = report.yearMonth.format(MONTH_FMT).replaceFirstChar { it.titlecase(ID_LOCALE) }
            val generatedText = GENERATED_FMT.format(Instant.ofEpochMilli(report.generatedAtMillis).atZone(zoneId))

            // Header dokumen
            canvas.drawText("CatatRapi — Laporan Bulanan", MARGIN_X, y, titlePaint)
            y += 16f
            canvas.drawText("Periode: $monthTitle   ·   Dibuat: $generatedText", MARGIN_X, y, subtitlePaint)
            y += 12f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
            y += 16f

            // Kotak Ringkasan KPI (4 kolom)
            val boxHeight = 52f
            canvas.drawRoundRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + boxHeight, 8f, 8f, cardBgPaint)
            val colWidth = CONTENT_WIDTH / 4f
            val kpiLabels = listOf("Pemasukan", "Pengeluaran", "Arus Kas Bersih", "Savings Rate")
            val savingsRateText = report.savingsRatePercent
                ?.setScale(1, RoundingMode.HALF_UP)
                ?.toPlainString()
                ?.let { "$it%" }
                ?: "-"
            val kpiValues = listOf(
                CurrencyFormatter.format(report.totalIncome),
                CurrencyFormatter.format(report.totalExpense),
                CurrencyFormatter.format(report.netCashflow),
                savingsRateText,
            )
            for (idx in kpiLabels.indices) {
                val x = MARGIN_X + 10f + idx * colWidth
                canvas.drawText(kpiLabels[idx], x, y + 18f, mutedPaint)
                canvas.drawText(truncateText(kpiValues[idx], headerCellPaint, colWidth - 14f), x, y + 36f, headerCellPaint)
            }
            y += boxHeight + 20f

            // Bagian 1: Pengeluaran per Kategori
            canvas.drawText("Pengeluaran per Kategori", MARGIN_X, y, sectionPaint)
            y += 14f
            if (report.categoryBreakdown.isEmpty()) {
                canvas.drawText("Belum ada pengeluaran pada periode ini.", MARGIN_X, y, subtitlePaint)
                y += 18f
            } else {
                canvas.drawText("#", MARGIN_X, y, headerCellPaint)
                canvas.drawText("Kategori", MARGIN_X + 24f, y, headerCellPaint)
                canvas.drawText("Nominal", PAGE_WIDTH - MARGIN_X - 65f, y, bodyRightPaint)
                canvas.drawText("Porsi", PAGE_WIDTH - MARGIN_X, y, bodyRightPaint)
                y += 6f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                y += 13f

                for (item in report.categoryBreakdown) {
                    ensureSpace(16f, "Pengeluaran per Kategori (Lanjutan)")
                    canvas.drawText("${item.rank}", MARGIN_X, y, bodyPaint)
                    canvas.drawText(truncateText(item.category.labelId, bodyPaint, 260f), MARGIN_X + 24f, y, bodyPaint)
                    canvas.drawText(CurrencyFormatter.format(item.amount), PAGE_WIDTH - MARGIN_X - 65f, y, bodyRightPaint)
                    val pctText = "${item.percentage.setScale(1, RoundingMode.HALF_UP)}%"
                    canvas.drawText(pctText, PAGE_WIDTH - MARGIN_X, y, bodyRightPaint)
                    y += 15f
                }
                y += 8f
            }

            // Bagian 2: Daftar Transaksi
            ensureSpace(44f)
            canvas.drawText("Daftar Transaksi (${report.transactions.size})", MARGIN_X, y, sectionPaint)
            y += 14f

            fun drawTransactionTableHeader() {
                canvas.drawText("Tanggal", MARGIN_X, y, headerCellPaint)
                canvas.drawText("Tipe", MARGIN_X + 54f, y, headerCellPaint)
                canvas.drawText("Kategori & Catatan", MARGIN_X + 124f, y, headerCellPaint)
                canvas.drawText("Dompet", MARGIN_X + 324f, y, headerCellPaint)
                canvas.drawText("Nominal", PAGE_WIDTH - MARGIN_X, y, bodyRightPaint)
                y += 6f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                y += 13f
            }

            if (report.transactions.isEmpty()) {
                canvas.drawText("Tidak ada transaksi tercatat pada periode ini.", MARGIN_X, y, subtitlePaint)
                y += 16f
            } else {
                drawTransactionTableHeader()
                for (row in report.transactions) {
                    if (y + 16f > PAGE_HEIGHT - MARGIN_BOTTOM) {
                        startNewPage("Daftar Transaksi (Lanjutan)")
                        drawTransactionTableHeader()
                    }
                    val dateText = DATE_SHORT_FMT.format(Instant.ofEpochMilli(row.occurredAt).atZone(zoneId))
                    val typeLabel = when (row.type) {
                        TransactionType.INCOME -> "Masuk"
                        TransactionType.EXPENSE -> "Keluar"
                        TransactionType.TRANSFER -> "Transfer"
                        TransactionType.INVESTMENT_BUY -> "Beli Aset"
                        TransactionType.INVESTMENT_SELL -> "Jual Aset"
                    }
                    val detailText = if (row.note.isNotBlank()) {
                        "${row.categoryLabel} · ${row.note}"
                    } else {
                        row.categoryLabel
                    }
                    val walletLabel = if (row.toWalletName != null) {
                        "${row.walletName} → ${row.toWalletName}"
                    } else {
                        row.walletName
                    }
                    val amountText = when (row.type) {
                        TransactionType.INCOME, TransactionType.INVESTMENT_SELL ->
                            "+${CurrencyFormatter.format(row.amount)}"
                        TransactionType.EXPENSE, TransactionType.INVESTMENT_BUY ->
                            "-${CurrencyFormatter.format(row.amount)}"
                        TransactionType.TRANSFER -> CurrencyFormatter.format(row.amount)
                    }
                    val amountPaint = when (row.type) {
                        TransactionType.INCOME, TransactionType.INVESTMENT_SELL -> positivePaint
                        TransactionType.EXPENSE, TransactionType.INVESTMENT_BUY -> negativePaint
                        TransactionType.TRANSFER -> bodyRightPaint
                    }

                    canvas.drawText(dateText, MARGIN_X, y, bodyPaint)
                    canvas.drawText(truncateText(typeLabel, bodyPaint, 64f), MARGIN_X + 54f, y, bodyPaint)
                    canvas.drawText(truncateText(detailText, bodyPaint, 192f), MARGIN_X + 124f, y, bodyPaint)
                    canvas.drawText(truncateText(walletLabel, bodyPaint, 102f), MARGIN_X + 324f, y, bodyPaint)
                    canvas.drawText(amountText, PAGE_WIDTH - MARGIN_X, y, amountPaint)
                    y += 15f
                }
            }

            drawFooter()
            document.finishPage(page)
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellipsisWidth = paint.measureText(ellipsis)
        var end = text.length
        while (end > 0 && paint.measureText(text, 0, end) + ellipsisWidth > maxWidth) {
            end--
        }
        return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
    }
}
