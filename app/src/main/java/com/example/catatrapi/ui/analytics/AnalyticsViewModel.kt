package com.example.catatrapi.ui.analytics

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.data.local.export.MonthlyReportExporter
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.usecase.BuildAnalyticsReportUseCase
import com.example.catatrapi.domain.usecase.PrepareMonthlyReportExportUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val report: AnalyticsReport = AnalyticsReport(),
    val userMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val buildAnalyticsReportUseCase: BuildAnalyticsReportUseCase,
    private val prepareMonthlyReportExportUseCase: PrepareMonthlyReportExportUseCase,
    private val monthlyReportExporter: MonthlyReportExporter,
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val granularityFlow = MutableStateFlow(CashflowChartGranularity.WEEKLY)
    private val netWorthRangeFlow = MutableStateFlow(NetWorthRange.ONE_MONTH)
    private val isExportingFlow = MutableStateFlow(false)
    private val userMessageFlow = MutableStateFlow<String?>(null)

    private val reportFlow = combine(
        selectedMonthFlow,
        granularityFlow,
        netWorthRangeFlow,
    ) { month, granularity, range ->
        Triple(month, granularity, range)
    }.flatMapLatest { (month, granularity, range) ->
        buildAnalyticsReportUseCase.observe(
            selectedMonth = month,
            granularity = granularity,
            netWorthRange = range,
        )
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        reportFlow,
        isExportingFlow,
        userMessageFlow,
    ) { report, isExporting, message ->
        AnalyticsUiState(
            isLoading = false,
            isExporting = isExporting,
            report = report,
            userMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(),
    )

    fun onPreviousMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.minusMonths(1)
    }

    fun onNextMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.plusMonths(1)
    }

    fun onSelectGranularity(granularity: CashflowChartGranularity) {
        granularityFlow.value = granularity
    }

    fun onSelectNetWorthRange(range: NetWorthRange) {
        netWorthRangeFlow.value = range
    }

    fun exportMonthlyReportCsv(uri: Uri) {
        exportReport(uri = uri, isPdf = false)
    }

    fun exportMonthlyReportPdf(uri: Uri) {
        exportReport(uri = uri, isPdf = true)
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }

    private fun exportReport(uri: Uri, isPdf: Boolean) {
        if (isExportingFlow.value) return
        val currentReport = uiState.value.report
        viewModelScope.launch {
            isExportingFlow.value = true
            runCatching {
                val exportData = prepareMonthlyReportExportUseCase(currentReport)
                if (isPdf) {
                    monthlyReportExporter.exportPdf(uri = uri, data = exportData)
                } else {
                    monthlyReportExporter.exportCsv(uri = uri, data = exportData)
                }
            }.onSuccess {
                val formatLabel = if (isPdf) "PDF" else "CSV"
                userMessageFlow.value = "Laporan ${currentReport.selectedMonth} berhasil diekspor ke $formatLabel."
            }.onFailure { err ->
                val formatLabel = if (isPdf) "PDF" else "CSV"
                userMessageFlow.value = err.message ?: "Gagal mengekspor laporan $formatLabel."
            }
            isExportingFlow.value = false
        }
    }
}
