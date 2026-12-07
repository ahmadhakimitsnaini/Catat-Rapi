package com.example.catatrapi.domain.model

sealed class DomainException(override val message: String) : IllegalArgumentException(message) {
    class InsufficientBalanceException(message: String = "Saldo dompet tidak mencukupi untuk transaksi ini.") : DomainException(message)
    class WalletArchiveBlockedByGoalException(message: String = "Dompet tidak dapat diarsipkan karena sisa Total Saldo aktif akan lebih kecil dari total dana yang dialokasikan ke Target Tabungan.") : DomainException(message)
    class ImmutableInvestmentTransactionException(message: String = "Transaksi konversi aset investasi tidak dapat diedit atau dihapus langsung dari Cashflow. Silakan kelola melalui modul Portofolio.") : DomainException(message)
    class InvalidTransactionException(message: String) : DomainException(message)

    // Sprint 3: Goal-Based Saving Engine
    class InvalidSavingGoalException(message: String) : DomainException(message)
    class SavingGoalNotFoundException(message: String = "Target Tabungan tidak ditemukan.") : DomainException(message)
    class InvalidGoalContributionException(message: String) : DomainException(message)
    class GoalContributionExceedsSpendableException(message: String = "Nominal setoran melebihi Saldo Spendable yang tersedia.") : DomainException(message)
    class GoalWithdrawExceedsSavedAmountException(message: String = "Nominal penarikan melebihi dana yang terkumpul pada Target Tabungan ini.") : DomainException(message)

    // Sprint 4: Auto-Sweep & Category Budgets
    class NoAutoSweepSurplusException(message: String = "Tidak ada surplus Spendable di atas buffer yang dapat dialokasikan ke Target Tabungan.") : DomainException(message)
    class InvalidCategoryBudgetException(message: String) : DomainException(message)

    // Sprint 5: Portfolio Structure & Manual Asset Price
    class InvalidPortfolioAssetException(message: String) : DomainException(message)
    class DuplicatePortfolioAssetException(message: String = "Aset dengan tipe dan simbol yang sama sudah terdaftar di portofolio.") : DomainException(message)
    class PortfolioAssetNotFoundException(message: String = "Aset portofolio tidak ditemukan.") : DomainException(message)
    class InvalidAssetPriceException(message: String = "Harga aset harus lebih besar dari nol.") : DomainException(message)

    // Sprint 6: Asset Conversion (Buy/Sell), DCA & Floating P/L
    class InvalidInvestmentTransactionException(message: String) : DomainException(message)
    class InvestmentExceedsSpendableException(message: String = "Total biaya pembelian melebihi Saldo Spendable yang tersedia.") : DomainException(message)
    class InsufficientPortfolioQuantityException(message: String = "Kuantitas penjualan melebihi jumlah aset yang dimiliki.") : DomainException(message)

    // Sprint 9: Recurring Transactions (FT-07)
    class InvalidRecurringTransactionException(message: String) : DomainException(message)
    class RecurringTransactionNotFoundException(message: String = "Jadwal transaksi berulang tidak ditemukan.") : DomainException(message)
}