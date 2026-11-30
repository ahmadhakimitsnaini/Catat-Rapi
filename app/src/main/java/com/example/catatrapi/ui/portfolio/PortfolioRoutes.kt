package com.example.catatrapi.ui.portfolio

/**
 * Prefiks "goals_wealth" HARUS sama dengan MainTab.GOALS_WEALTH.route
 * agar tab Goals & Wealth tetap tersorot di layar detail aset portofolio.
 */
object PortfolioRoutes {
    const val PORTFOLIO_ID_ARG = "portfolioId"
    const val DETAIL_PATTERN = "goals_wealth/portfolio/{$PORTFOLIO_ID_ARG}"

    fun detail(portfolioId: Long): String = "goals_wealth/portfolio/$portfolioId"
}
