package com.example.catatrapi.di

import android.content.Context
import com.example.catatrapi.data.local.dao.CategoryBudgetDao
import com.example.catatrapi.data.local.dao.NetWorthSnapshotDao
import com.example.catatrapi.data.local.dao.PortfolioDao
import com.example.catatrapi.data.local.dao.RecurringTransactionDao
import com.example.catatrapi.data.local.dao.SavingGoalDao
import com.example.catatrapi.data.local.dao.TransactionDao
import com.example.catatrapi.data.local.dao.WalletDao
import com.example.catatrapi.data.local.db.CatatRapiDatabase
import com.example.catatrapi.data.local.db.DatabaseProvider
import com.example.catatrapi.data.local.security.DatabasePassphraseManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        passphraseManager: DatabasePassphraseManager,
    ): CatatRapiDatabase = DatabaseProvider.getDatabase(context, passphraseManager)
    @Provides fun provideWalletDao(db: CatatRapiDatabase): WalletDao = db.walletDao()
    @Provides fun provideTransactionDao(db: CatatRapiDatabase): TransactionDao = db.transactionDao()
    @Provides fun provideSavingGoalDao(db: CatatRapiDatabase): SavingGoalDao = db.savingGoalDao()
    @Provides fun provideCategoryBudgetDao(db: CatatRapiDatabase): CategoryBudgetDao = db.categoryBudgetDao()
    @Provides fun providePortfolioDao(db: CatatRapiDatabase): PortfolioDao = db.portfolioDao()
    @Provides fun provideNetWorthSnapshotDao(db: CatatRapiDatabase): NetWorthSnapshotDao = db.netWorthSnapshotDao()
    @Provides fun provideRecurringTransactionDao(db: CatatRapiDatabase): RecurringTransactionDao = db.recurringTransactionDao()
}