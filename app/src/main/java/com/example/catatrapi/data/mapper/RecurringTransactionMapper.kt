package com.example.catatrapi.data.mapper

import com.example.catatrapi.data.local.entity.RecurringTransactionEntity
import com.example.catatrapi.domain.model.RecurringTransaction
import com.example.catatrapi.domain.model.TransactionCategory

fun RecurringTransactionEntity.toDomain(): RecurringTransaction = RecurringTransaction(
    id = id,
    walletId = walletId,
    type = type,
    amount = amount,
    category = TransactionCategory.fromKeyOrNull(category) ?: TransactionCategory.OTHER_EXPENSE,
    note = note,
    frequency = frequency,
    nextRunAt = nextRunAt,
    lastRunAt = lastRunAt,
    isActive = isActive,
    createdAt = createdAt,
)

fun RecurringTransaction.toEntity(): RecurringTransactionEntity = RecurringTransactionEntity(
    id = id,
    walletId = walletId,
    type = type,
    amount = amount,
    category = category.name,
    note = note?.trim()?.takeIf { it.isNotEmpty() },
    frequency = frequency,
    nextRunAt = nextRunAt,
    lastRunAt = lastRunAt,
    isActive = isActive,
    createdAt = createdAt,
)
