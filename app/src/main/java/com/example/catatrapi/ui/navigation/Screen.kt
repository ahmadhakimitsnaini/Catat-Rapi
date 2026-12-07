package com.example.catatrapi.ui.navigation

import androidx.annotation.DrawableRes
import com.example.catatrapi.R

enum class MainTab(
    val route: String,
    val title: String,
    @param:DrawableRes val iconRes: Int,
    val showQuickTransactionFab: Boolean,
) {
    DASHBOARD(
        route = "dashboard",
        title = "Beranda",
        iconRes = R.drawable.ic_lucide_home,
        showQuickTransactionFab = true,
    ),
    CASHFLOW(
        route = "cashflow",
        title = "Arus Kas",
        iconRes = R.drawable.ic_lucide_arrow_up_down,
        showQuickTransactionFab = true,
    ),
    GOALS_WEALTH(
        route = "goals_wealth",
        title = "Target & Aset",
        iconRes = R.drawable.ic_lucide_piggy_bank,
        showQuickTransactionFab = false,
    ),
    ANALYTICS(
        route = "analytics",
        title = "Analitik",
        iconRes = R.drawable.ic_lucide_chart_no_axes_column,
        showQuickTransactionFab = false,
    ),
}
