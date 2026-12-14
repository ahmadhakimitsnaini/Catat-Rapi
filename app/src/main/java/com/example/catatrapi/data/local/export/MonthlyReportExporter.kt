package com.example.catatrapi.data.local.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.usecase.MonthlyReportCsvFormatter
import com.example.catatrapi.domain.usecase.MonthlyReportExportData
import com.example.catatrapi.ui.components.CurrencyFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.OutputStream
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * DB-05: Mengekspor laporan bulanan CatatRapi ke format CSV dan PDF melalui Storage Access Framework (SAF).
 */
@Singleton
class MonthlyReportExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun exportCsv(
        uri: Uri,
        data: MonthlyReportExportData,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) = withContext(ioDispatcher) {
        val csvContent = MonthlyReportCsvFormatter.format(data = data, zoneId = zoneId)
        openOutputStreamOrThrow(uri).use { output ->
            output.write(csvContent.toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    suspend fun exportPdf(
        uri: Uri,
        data: MonthlyReportExportData,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ) = withContext(ioDispatcher) {
        val document = PdfDocument()
        try {
            renderPdf(document = document, data = data, zoneId = zoneId)
            openOutputStreamOrThrow(uri).use { output ->
                document.writeTo(output)
                output.flush()
            }
        } finally {
            document.close()
        }
    }

    private fun openOutputStreamOrThrow(uri: Uri): OutputStream =
        context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Tidak dapat membuka lokasi tujuan untuk menulis berkas laporan.")

    private fun renderPdf(
        document: PdfDocument,
        data: MonthlyReportExportData,
        zoneId: ZoneId,
    ) {
        val idLocale = Locale.forLanguageTag("id-ID")
        val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", idLocale)
        val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", idLocale)
        val shortDateFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm", idLocale)

        val monthLabel = data.selectedMonth.format(monthFormatter)
            .replaceFirstChar { it.titlecase(idLocale) }
        val generatedLabel = Instant.ofEpochMilli(data.generatedAtMillis)
            .atZone(zoneId)
            .format(dateTimeFormatter)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111113")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111113")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#222226")
            textSize = 9.5f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#66666E")
            textSize = 8.5f
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#D8D8DE")
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#F1F4EC")
        }

        var pageNumber = 1
        var currentPage = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create(),
        )
        var canvas: Canvas = currentPage.canvas
        var y = MARGIN_TOP

        fun startNextPage() {
            drawPageFooter(canvas, pageNumber, mutedPaint)
            document.finishPage(currentPage)
            pageNumber++
            currentPage = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create(),
            )
            canvas = currentPage.canvas
            y = MARGIN_TOP
        }

        fun ensureSpace(requiredHeight: Float) {
            if (y + requiredHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                startNextPage()
            }
        }

        // Header Dokumen
        canvas.drawText("CatatRapi — Laporan Keuangan Bulanan", MARGIN_X, y, titlePaint)
        y += 18f
        canvas.drawText("Periode: $monthLabel  •  Dibuat: $generatedLabel", MARGIN_X, y, mutedPaint)
        y += 14f
        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
        y += 18f

        // 1. Ringkasan Bulanan
        val comp = data.report.monthlyComparison
        val netCashflow = comp.currentIncome.subtract(comp.currentExpense)
        val savingsRate = comp.currentSavingsRatePercent
            ?.setScale(1, RoundingMode.HALF_UP)
            ?.let { "${it.toPlainString()}%" }
            ?: "N/A"

        canvas.drawText("1. Ringkasan Arus Kas & Investasi", MARGIN_X, y, sectionPaint)
        y += 14f

        val summaryRows = listOf(
            "Total Pemasukan" to CurrencyFormatter.format(comp.currentIncome),
            "Total Pengeluaran" to CurrencyFormatter.format(comp.currentExpense),
            "Arus Kas Bersih" to CurrencyFormatter.format(netCashflow),
            "Tingkat Tabungan (Savings Rate)" to savingsRate,
            "Nilai Pasar Investasi" to CurrencyFormatter.format(data.report.totalInvestmentMarketValue),
            "Floating P/L Investasi" to CurrencyFormatter.format(data.report.totalInvestmentFloatingPl),
        )
        for ((label, value) in summaryRows) {
            ensureSpace(16f)
            canvas.drawText(label, MARGIN_X, y, bodyPaint)
            val valueWidth = bodyPaint.measureText(value)
            canvas.drawText(value, PAGE_WIDTH - MARGIN_X - valueWidth, y, bodyPaint)
            y += 15f
        }
        y += 10f

        // 2. Pengeluaran per Kategori
        ensureSpace(44f)
        canvas.drawText("2. Pengeluaran per Kategori", MARGIN_X, y, sectionPaint)
        y += 14f
        if (data.report.categoryExpenseBreakdown.isEmpty()) {
            canvas.drawText("Belum ada pengeluaran kategori pada periode ini.", MARGIN_X, y, mutedPaint)
            y += 16f
        } else {
            canvas.drawRect(MARGIN_X, y - 10f, PAGE_WIDTH - MARGIN_X, y + 5f, headerBgPaint)
            canvas.drawText("Kategori", MARGIN_X + 4f, y, sectionPaint.apply { textSize = 9.5f })
            canvas.drawText("Nominal", MARGIN_X + 280f, y, sectionPaint)
            canvas.drawText("Porsi", MARGIN_X + 430f, y, sectionPaint)
            sectionPaint.textSize = 12f
            y += 16f

            for (item in data.report.categoryExpenseBreakdown) {
                ensureSpace(16f)
                canvas.drawText("${item.rank}. ${item.category.labelId}", MARGIN_X + 4f, y, bodyPaint)
                canvas.drawText(CurrencyFormatter.format(item.amount), MARGIN_X + 280f, y, bodyPaint)
                val pct = "${item.percentage.setScale(1, RoundingMode.HALF_UP).toPlainString()}%"
                canvas.drawText(pct, MARGIN_X + 430f, y, bodyPaint)
                y += 15f
            }
        }
        y += 12f

        // 3. Rincian Transaksi
        ensureSpace(44f)
        canvas.drawText("3. Rincian Transaksi (${data.transactions.size} catatan)", MARGIN_X, y, sectionPaint)
        y += 14f

        fun drawTransactionTableHeader() {
            canvas.drawRect(MARGIN_X, y - 10f, PAGE_WIDTH - MARGIN_X, y + 5f, headerBgPaint)
            sectionPaint.textSize = 9f
            canvas.drawText("Tanggal", MARGIN_X + 4f, y, sectionPaint)
            canvas.drawText("Tipe", MARGIN_X + 76f, y, sectionPaint)
            canvas.drawText("Dompet / Kategori", MARGIN_X + 150f, y, sectionPaint)
            canvas.drawText("Nominal", MARGIN_X + 390f, y, sectionPaint)
            sectionPaint.textSize = 12f
            y += 15f
        }

        if (data.transactions.isEmpty()) {
            canvas.drawText("Tidak ada transaksi tercatat pada periode ini.", MARGIN_X, y, mutedPaint)
            y += 15f
        } else {
            drawTransactionTableHeader()
            for (tx in data.transactions) {
                if (y + 18f > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    startNextPage()
                    drawTransactionTableHeader()
                }
                val dateText = Instant.ofEpochMilli(tx.occurredAt)
                    .atZone(zoneId)
                    .format(shortDateFormatter)
                val typeLabel = when (tx.type) {
                    TransactionType.INCOME -> "Masuk"
                    TransactionType.EXPENSE -> "Keluar"
                    TransactionType.TRANSFER -> "Transfer"
                    TransactionType.INVESTMENT_BUY -> "Beli Aset"
                    TransactionType.INVESTMENT_SELL -> "Jual Aset"
                }
                val walletName = data.walletNamesById[tx.walletId] ?: "Dompet #${tx.walletId}"
                val categoryText = tx.category?.labelId ?: "-"
                val detail = truncate("$walletName · $categoryText", 38)
                val amountText = CurrencyFormatter.format(tx.amount)

                canvas.drawText(dateText, MARGIN_X + 4f, y, bodyPaint)
                canvas.drawText(typeLabel, MARGIN_X + 76f, y, bodyPaint)
                canvas.drawText(detail, MARGIN_X + 150f, y, bodyPaint)
                canvas.drawText(amountText, MARGIN_X + 390f, y, bodyPaint)
                y += 14f
            }
        }

        drawPageFooter(canvas, pageNumber, mutedPaint)
        document.finishPage(currentPage)
    }

    private fun drawPageFooter(canvas: Canvas, pageNumber: Int, paint: Paint) {
        val footer = "CatatRapi (Offline-First) — Halaman $pageNumber"
        canvas.drawText(footer, MARGIN_X, PAGE_HEIGHT - 24f, paint)
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

    companion object {
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN_X = 36f
        private const val MARGIN_TOP = 44f
        private const val MARGIN_BOTTOM = 48f
    }
}
