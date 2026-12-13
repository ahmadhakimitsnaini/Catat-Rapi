package com.example.catatrapi.ui.analytics

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.data.export.MonthlyReportFileExporter
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.CashflowChartGranularity
import com.example.catatrapi.domain.model.ExportFormat
import com.example.catatrapi.domain.model.NetWorthRange
import com.example.catatrapi.domain.usecase.BuildAnalyticsReportUseCase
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
    val report: AnalyticsReport = AnalyticsReport(),
    val isExporting: Boolean = false,
    val userMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val buildAnalyticsReportUseCase: BuildAnalyticsReportUseCase,
    private val monthlyReportFileExporter: MonthlyReportFileExporter,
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
    ) { report, isExporting, userMessage ->
        AnalyticsUiState(
            isLoading = false,
            report = report,
            isExporting = isExporting,
            userMessage = userMessage,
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

    fun exportMonthlyReport(format: ExportFormat, destinationUri: Uri) {
        if (isExportingFlow.value) return
        val month = selectedMonthFlow.value
        viewModelScope.launch {
            isExportingFlow.value = true
            runCatching {
                monthlyReportFileExporter.exportToUri(
                    yearMonth = month,
                    format = format,
                    destinationUri = destinationUri,
                )
            }.onSuccess { outcome ->
                userMessageFlow.value =
                    "Laporan ${outcome.format.label} periode ${outcome.yearMonth} berhasil disimpan (${outcome.transactionCount} transaksi)."
            }.onFailure { err ->
                userMessageFlow.value = err.message ?: "Gagal mengekspor laporan ${format.label}."
            }
            isExportingFlow.value = false
        }
    }

    fun consumeUserMessage() {
        userMessageFlow.value = null
    }
}
