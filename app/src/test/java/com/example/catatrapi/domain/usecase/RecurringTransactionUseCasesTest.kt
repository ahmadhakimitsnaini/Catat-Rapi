package com.example.catatrapi.domain.usecase

import com.example.catatrapi.domain.model.CategoryBudgetEvaluation
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.ExecutedRecurringTransaction
import com.example.catatrapi.domain.model.GoalImpactWarning
import com.example.catatrapi.domain.model.RecurringExecutionSummary
import com.example.catatrapi.domain.model.RecurringFrequency
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.SkippedRecurringTransaction
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.AlertNotificationSink
import com.example.catatrapi.domain.repository.RecurringTransactionRepository
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurringTransactionUseCasesTest {

    @Test
    fun `RecurringScheduleCalculator advances DAILY, WEEKLY, and MONTHLY cleanly including end-of-month`() {
        val zone = ZoneOffset.UTC
        val jan31 = LocalDate.of(2026, 1, 31).atTime(8, 0).atZone(zone).toInstant().toEpochMilli()

        val nextDaily = RecurringScheduleCalculator.computeNextRunAt(jan31, RecurringFrequency.DAILY, jan31, zone)
        assertEquals(
            LocalDate.of(2026, 2, 1).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
            nextDaily,
        )

        val nextWeekly = RecurringScheduleCalculator.computeNextRunAt(jan31, RecurringFrequency.WEEKLY, jan31, zone)
        assertEquals(
            LocalDate.of(2026, 2, 7).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
            nextWeekly,
        )

        // Jan 31 + 1 month -> Feb 28 (2026 non-leap year)
        val nextMonthly = RecurringScheduleCalculator.computeNextRunAt(jan31, RecurringFrequency.MONTHLY, jan31, zone)
        assertEquals(
            LocalDate.of(2026, 2, 28).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
            nextMonthly,
        )

        // Overdue by 3 days -> advances until strictly after now
        val feb3 = LocalDate.of(2026, 2, 3).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val caughtUpDaily = RecurringScheduleCalculator.computeNextRunAt(jan31, RecurringFrequency.DAILY, feb3, zone)
        assertEquals(
            LocalDate.of(2026, 2, 4).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(),
            caughtUpDaily,
        )
    }

    @Test
    fun `ManageRecurringTransactionUseCase validates input and manages lifecycle`() = runTest {
        val repo = InMemoryRecurringTransactionRepository()
        val useCase = ManageRecurringTransactionUseCase(repo)

        val id = useCase.create(
            walletId = 1L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("55000"),
            category = TransactionCategory.BILLS_UTILITIES,
            note = "Spotify",
            frequency = RecurringFrequency.MONTHLY,
            nextRunAt = 1_760_000_000_000L,
        )
        assertEquals(1, useCase.observeAll().first().size)

        useCase.setActive(id, false)
        assertFalse(useCase.observeAll().first().first().isActive)

        useCase.setActive(id, true)
        assertTrue(useCase.observeAll().first().first().isActive)

        useCase.delete(id)
        assertTrue(useCase.observeAll().first().isEmpty())
    }

    @Test(expected = DomainException.InvalidRecurringTransactionException::class)
    fun `ManageRecurringTransactionUseCase rejects TRANSFER type`() = runTest {
        val useCase = ManageRecurringTransactionUseCase(InMemoryRecurringTransactionRepository())
        useCase.create(
            walletId = 1L,
            type = TransactionType.TRANSFER,
            amount = BigDecimal("100000"),
            category = TransactionCategory.OTHER_EXPENSE,
            note = "Invalid",
            frequency = RecurringFrequency.MONTHLY,
            nextRunAt = 1_760_000_000_000L,
        )
    }

    @Test(expected = DomainException.InvalidRecurringTransactionException::class)
    fun `ManageRecurringTransactionUseCase rejects zero or negative amount`() = runTest {
        val useCase = ManageRecurringTransactionUseCase(InMemoryRecurringTransactionRepository())
        useCase.create(
            walletId = 1L,
            type = TransactionType.INCOME,
            amount = BigDecimal.ZERO,
            category = TransactionCategory.SALARY,
            note = "Gaji",
            frequency = RecurringFrequency.MONTHLY,
            nextRunAt = 1_760_000_000_000L,
        )
    }

    @Test
    fun `ExecuteDueRecurringTransactionsUseCase notifies both executed and skipped schedules`() = runTest {
        val executedSchedule = RecurringTransaction(
            id = 1L,
            walletId = 10L,
            type = TransactionType.INCOME,
            amount = BigDecimal("8000000"),
            category = TransactionCategory.SALARY,
            note = "Gaji Bulanan",
            frequency = RecurringFrequency.MONTHLY,
            nextRunAt = 1_760_000_000_000L,
        )
        val skippedSchedule = RecurringTransaction(
            id = 2L,
            walletId = 11L,
            type = TransactionType.EXPENSE,
            amount = BigDecimal("500000"),
            category = TransactionCategory.BILLS_UTILITIES,
            note = "Listrik",
            frequency = RecurringFrequency.MONTHLY,
            nextRunAt = 1_760_000_000_000L,
        )

        val repo = InMemoryRecurringTransactionRepository(
            nextExecutionSummary = RecurringExecutionSummary(
                executedItems = listOf(
                    ExecutedRecurringTransaction(
                        schedule = executedSchedule,
                        createdTransactionId = 101L,
                        walletName = "BCA",
                        executedAt = 1_760_000_000_000L,
                        nextRunAt = 1_762_592_000_000L,
                    ),
                ),
                skippedItems = listOf(
                    SkippedRecurringTransaction(
                        schedule = skippedSchedule,
                        walletName = "Dompet Kas",
                        reason = "Saldo tidak mencukupi.",
                    ),
                ),
            ),
        )

        val executedNotifs = mutableListOf<ExecutedRecurringTransaction>()
        val skippedNotifs = mutableListOf<SkippedRecurringTransaction>()
        val sink = object : AlertNotificationSink {
            override fun notifyBudgetThreshold(evaluation: CategoryBudgetEvaluation) = Unit
            override fun notifyHighPriorityImpactWarning(warning: GoalImpactWarning) = Unit
            override fun notifyRecurringTransactionExecuted(item: ExecutedRecurringTransaction) {
                executedNotifs.add(item)
            }
            override fun notifyRecurringTransactionSkipped(item: SkippedRecurringTransaction) {
                skippedNotifs.add(item)
            }
        }

        val useCase = ExecuteDueRecurringTransactionsUseCase(repo, sink)
        val summary = useCase(now = 1_760_000_000_000L)

        assertEquals(1, summary.executedItems.size)
        assertEquals(1, summary.skippedItems.size)
        assertEquals(1, executedNotifs.size)
        assertEquals(1, skippedNotifs.size)
        assertEquals("Gaji Bulanan", executedNotifs.first().schedule.note)
        assertEquals("Listrik", skippedNotifs.first().schedule.note)
    }

    private class InMemoryRecurringTransactionRepository(
        private val nextExecutionSummary: RecurringExecutionSummary = RecurringExecutionSummary(),
    ) : RecurringTransactionRepository {
        private val items = MutableStateFlow<List<RecurringTransaction>>(emptyList())
        private var seq = 1L

        override fun observeAll(): Flow<List<RecurringTransaction>> = items
        override fun observeActive(): Flow<List<RecurringTransaction>> = items
        override suspend fun getById(id: Long): RecurringTransaction? = items.value.firstOrNull { it.id == id }

        override suspend fun createAtomically(schedule: RecurringTransaction): Long {
            val id = seq++
            items.value = items.value + schedule.copy(id = id)
            return id
        }

        override suspend fun setActiveAtomically(id: Long, active: Boolean) {
            items.value = items.value.map { if (it.id == id) it.copy(isActive = active) else it }
        }

        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun executeDueSchedulesAtomically(
            now: Long,
            zoneId: java.time.ZoneId,
        ): RecurringExecutionSummary = nextExecutionSummary
    }
}
