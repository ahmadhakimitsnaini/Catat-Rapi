package com.example.catatrapi.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.catatrapi.data.local.converter.BigDecimalTypeConverter
import com.example.catatrapi.data.local.dao.CategoryBudgetDao
import com.example.catatrapi.data.local.dao.NetWorthSnapshotDao
import com.example.catatrapi.data.local.dao.PortfolioDao
import com.example.catatrapi.data.local.dao.RecurringTransactionDao
import com.example.catatrapi.data.local.dao.SavingGoalDao
import com.example.catatrapi.data.local.dao.TransactionDao
import com.example.catatrapi.data.local.dao.WalletDao
import com.example.catatrapi.data.local.entity.CategoryBudgetEntity
import com.example.catatrapi.data.local.entity.GoalContributionEntity
import com.example.catatrapi.data.local.entity.InvestmentLogEntity
import com.example.catatrapi.data.local.entity.NetWorthSnapshotEntity
import com.example.catatrapi.data.local.entity.PortfolioEntity
import com.example.catatrapi.data.local.entity.RecurringTransactionEntity
import com.example.catatrapi.data.local.entity.SavingGoalEntity
import com.example.catatrapi.data.local.entity.TransactionEntity
import com.example.catatrapi.data.local.entity.WalletEntity

@Database(
    entities = [
        WalletEntity::class,
        TransactionEntity::class,
        SavingGoalEntity::class,
        GoalContributionEntity::class,
        CategoryBudgetEntity::class,
        PortfolioEntity::class,
        InvestmentLogEntity::class,
        NetWorthSnapshotEntity::class,
        RecurringTransactionEntity::class,
    ],
    version = CatatRapiDatabase.VERSION,
    exportSchema = true
)
@TypeConverters(BigDecimalTypeConverter::class)
abstract class CatatRapiDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun transactionDao(): TransactionDao
    abstract fun savingGoalDao(): SavingGoalDao
    abstract fun categoryBudgetDao(): CategoryBudgetDao
    abstract fun portfolioDao(): PortfolioDao
    abstract fun netWorthSnapshotDao(): NetWorthSnapshotDao
    abstract fun recurringTransactionDao(): RecurringTransactionDao

    companion object {
        const val NAME = "catatrapi.db"
        const val VERSION = 6
    }
}