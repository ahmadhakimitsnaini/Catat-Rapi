package com.example.catatrapi.data.export

import android.content.Context
import android.net.Uri
import com.example.catatrapi.di.IoDispatcher
import com.example.catatrapi.domain.model.ExportFormat
import com.example.catatrapi.domain.usecase.MonthlyReportCsvFormatter
import com.example.catatrapi.domain.usecase.PrepareMonthlyExportReportUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

data class MonthlyExportOutcome(
    val format: ExportFormat,
    val yearMonth: YearMonth,
    val transactionCount: Int,
)

/**
 * DB-05: Menyimpan laporan keuangan bulanan ke berkas tujuan pengguna yang dipilih lewat
 * Android Storage Access Framework (SAF).
 */
@Singleton
class MonthlyReportFileExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val prepareMonthlyExportReportUseCase: PrepareMonthlyExportReportUseCase,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun exportToUri(
        yearMonth: YearMonth,
        format: ExportFormat,
        destinationUri: Uri,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MonthlyExportOutcome {
        val report = prepareMonthlyExportReportUseCase(
            yearMonth = yearMonth,
            zoneId = zoneId,
        )

        withContext(ioDispatcher) {
            val outputStream = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IOException("Tidak dapat membuka berkas tujuan untuk ekspor.")
            outputStream.use { stream ->
                when (format) {
                    ExportFormat.CSV -> {
                        val csvText = MonthlyReportCsvFormatter.format(
                            report = report,
                            zoneId = zoneId,
                            includeUtf8Bom = true,
                        )
                        stream.write(csvText.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    }
                    ExportFormat.PDF -> {
                        MonthlyReportPdfWriter.write(
                            report = report,
                            outputStream = stream,
                            zoneId = zoneId,
                        )
                    }
                }
            }
        }

        return MonthlyExportOutcome(
            format = format,
            yearMonth = yearMonth,
            transactionCount = report.transactions.size,
        )
    }
}
