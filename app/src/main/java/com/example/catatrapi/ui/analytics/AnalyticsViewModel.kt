package com.example.catatrapi.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.catatrapi.domain.model.AnalyticsReport
import com.example.catatrapi.domain.model.CashflowChartGranularity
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val report: AnalyticsReport = AnalyticsReport(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val buildAnalyticsReportUseCase: BuildAnalyticsReportUseCase,
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonth.now())
    private val granularityFlow = MutableStateFlow(CashflowChartGranularity.WEEKLY)
    private val netWorthRangeFlow = MutableStateFlow(NetWorthRange.ONE_MONTH)

    val uiState: StateFlow<AnalyticsUiState> = combine(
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
        ).map { report ->
            AnalyticsUiState(
                isLoading = false,
                report = report,
            )
        }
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
}
