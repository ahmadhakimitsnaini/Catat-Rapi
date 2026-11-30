package com.example.catatrapi.data.repository

import com.example.catatrapi.data.local.dao.CategoryBudgetDao
import com.example.catatrapi.data.local.entity.CategoryBudgetEntity
import com.example.catatrapi.data.mapper.toDomainOrNull
import com.example.catatrapi.domain.model.CategoryBudget
import com.example.catatrapi.domain.model.DomainException
import com.example.catatrapi.domain.model.TransactionCategory
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.domain.repository.CategoryBudgetRepository
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryBudgetRepositoryTest {

    @Test
    fun `upsertBudget menolak kategori pemasukan nominal nol dan format bulan tidak valid`() = runTest {
        val repo = InMemoryCategoryBudgetRepository()

        val incomeCategoryErr = runCatching {
            repo.upsertBudget(TransactionCategory.SALARY, "2026-11", BigDecimal("1000000"))
        }.exceptionOrNull()
        assertTrue(incomeCategoryErr is DomainException.InvalidCategoryBudgetException)

        val zeroLimitErr = runCatching {
            repo.upsertBudget(TransactionCategory.FOOD_BEVERAGE, "2026-11", BigDecimal.ZERO)
        }.exceptionOrNull()
        assertTrue(zeroLimitErr is DomainException.InvalidCategoryBudgetException)

        val invalidMonthErr = runCatching {
            repo.upsertBudget(TransactionCategory.FOOD_BEVERAGE, "2026/11", BigDecimal("500000"))
        }.exceptionOrNull()
        assertTrue(invalidMonthErr is DomainException.InvalidCategoryBudgetException)
    }

    @Test
    fun `upsertBudget mempertahankan flag notifikasi saat limit diturunkan dan mereset flag saat limit dinaikkan`() = runTest {
        val repo = InMemoryCategoryBudgetRepository()

        val id = repo.upsertBudget(
            category = TransactionCategory.FOOD_BEVERAGE,
            yearMonth = "2026-11",
            limitAmount = BigDecimal("1000000"),
            now = 1_000L,
        )
        repo.markNotificationSent(budgetId = id, notified80 = true, notified100 = false, now = 2_000L)

        // Turunkan limit ke 800.000 -> flag notified80 = true tetap dipertahankan
        repo.upsertBudget(
            category = TransactionCategory.FOOD_BEVERAGE,
            yearMonth = "2026-11",
            limitAmount = BigDecimal("800000"),
            now = 3_000L,
        )
        val lowered = repo.getBudget(TransactionCategory.FOOD_BEVERAGE, "2026-11")!!
        assertTrue(lowered.notified80)
        assertFalse(lowered.notified100)

        // Naikkan limit ke 1.500.000 -> flag notifikasi di-reset ke false agar dievaluasi terhadap batas baru
        repo.upsertBudget(
            category = TransactionCategory.FOOD_BEVERAGE,
            yearMonth = "2026-11",
            limitAmount = BigDecimal("1500000"),
            now = 4_000L,
        )
        val raised = repo.getBudget(TransactionCategory.FOOD_BEVERAGE, "2026-11")!!
        assertFalse(raised.notified80)
        assertFalse(raised.notified100)

        repo.deleteBudget(id)
        assertNull(repo.getBudget(TransactionCategory.FOOD_BEVERAGE, "2026-11"))
    }

    private class InMemoryCategoryBudgetRepository : CategoryBudgetRepository {
        private val dao = object : CategoryBudgetDao {
            private val items = MutableStateFlow<List<CategoryBudgetEntity>>(emptyList())

            override suspend fun upsert(budget: CategoryBudgetEntity): Long {
                val resolvedId = if (budget.id > 0L) {
                    budget.id
                } else {
                    (items.value.maxOfOrNull { it.id } ?: 0L) + 1L
                }
                val entity = budget.copy(id = resolvedId)
                items.value = items.value
                    .filterNot { it.id == resolvedId || (it.category == entity.category && it.yearMonth == entity.yearMonth) } +
                        entity
                return resolvedId
            }

            override fun observeByYearMonth(yearMonth: String): Flow<List<CategoryBudgetEntity>> =
                items.map { list -> list.filter { it.yearMonth == yearMonth } }

            override suspend fun getByYearMonth(yearMonth: String): List<CategoryBudgetEntity> =
                items.value.filter { it.yearMonth == yearMonth }

            override suspend fun getByCategoryAndMonth(category: String, yearMonth: String): CategoryBudgetEntity? =
                items.value.firstOrNull { it.category == category && it.yearMonth == yearMonth }

            override suspend fun updateNotificationFlags(
                id: Long,
                notified80: Boolean,
                notified100: Boolean,
                updatedAt: Long,
            ) {
                items.value = items.value.map {
                    if (it.id == id) it.copy(notified80 = notified80, notified100 = notified100, updatedAt = updatedAt) else it
                }
            }

            override suspend fun deleteById(id: Long) {
                items.value = items.value.filterNot { it.id == id }
            }

            override suspend fun deleteByCategoryAndMonth(category: String, yearMonth: String) {
                items.value = items.value.filterNot { it.category == category && it.yearMonth == yearMonth }
            }
        }

        override fun observeBudgetsByMonth(yearMonth: String): Flow<List<CategoryBudget>> =
            dao.observeByYearMonth(yearMonth).map { list -> list.mapNotNull { it.toDomainOrNull() } }

        override suspend fun getBudgetsByMonth(yearMonth: String): List<CategoryBudget> =
            dao.getByYearMonth(yearMonth).mapNotNull { it.toDomainOrNull() }

        override suspend fun getBudget(category: TransactionCategory, yearMonth: String): CategoryBudget? =
            dao.getByCategoryAndMonth(category.name, yearMonth)?.toDomainOrNull()

        override suspend fun upsertBudget(
            category: TransactionCategory,
            yearMonth: String,
            limitAmount: BigDecimal,
            now: Long,
        ): Long {
            if (category.applicableType != TransactionType.EXPENSE) {
                throw DomainException.InvalidCategoryBudgetException("Hanya untuk kategori pengeluaran")
            }
            if (limitAmount.signum() <= 0) {
                throw DomainException.InvalidCategoryBudgetException("Batas harus > 0")
            }
            val cleanMonth = yearMonth.trim()
            if (!Regex("^\\d{4}-\\d{2}$").matches(cleanMonth)) {
                throw DomainException.InvalidCategoryBudgetException("Format harus YYYY-MM")
            }
            val existing = dao.getByCategoryAndMonth(category.name, cleanMonth)
            val keepFlags = existing != null && limitAmount <= existing.limitAmount
            return dao.upsert(
                CategoryBudgetEntity(
                    id = existing?.id ?: 0L,
                    category = category.name,
                    yearMonth = cleanMonth,
                    limitAmount = limitAmount,
                    notified80 = if (keepFlags) existing.notified80 else false,
                    notified100 = if (keepFlags) existing.notified100 else false,
                    updatedAt = now,
                )
            )
        }

        override suspend fun markNotificationSent(
            budgetId: Long,
            notified80: Boolean,
            notified100: Boolean,
            now: Long,
        ) {
            dao.updateNotificationFlags(budgetId, notified80, notified100, now)
        }

        override suspend fun deleteBudget(budgetId: Long) {
            dao.deleteById(budgetId)
        }
    }
}
