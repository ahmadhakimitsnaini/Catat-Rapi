package com.example.catatrapi.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.catatrapi.domain.model.Transaction
import com.example.catatrapi.domain.model.TransactionType
import com.example.catatrapi.ui.analytics.AnalyticsScreen
import com.example.catatrapi.ui.analytics.AnalyticsViewModel
import com.example.catatrapi.ui.auth.AuthScreen
import com.example.catatrapi.ui.cashflow.CashflowScreen
import com.example.catatrapi.ui.cashflow.CashflowViewModel
import com.example.catatrapi.ui.cashflow.TransactionFormSheet
import com.example.catatrapi.ui.components.CatatRapiBottomBar
import com.example.catatrapi.ui.components.CatatRapiNavItem
import com.example.catatrapi.ui.components.CatatRapiSnackbar
import com.example.catatrapi.ui.dashboard.DashboardScreen
import com.example.catatrapi.ui.dashboard.DashboardViewModel
import com.example.catatrapi.ui.goals.GoalDetailScreen
import com.example.catatrapi.ui.goals.GoalDetailViewModel
import com.example.catatrapi.ui.goals.GoalRoutes
import com.example.catatrapi.ui.goals.GoalsScreen
import com.example.catatrapi.ui.goals.GoalsViewModel
import com.example.catatrapi.ui.onboarding.OnboardingScreen
import com.example.catatrapi.ui.portfolio.PortfolioDetailScreen
import com.example.catatrapi.ui.portfolio.PortfolioDetailViewModel
import com.example.catatrapi.ui.portfolio.PortfolioRoutes
import com.example.catatrapi.ui.portfolio.PortfolioViewModel
import com.example.catatrapi.ui.settings.SettingsRoutes
import com.example.catatrapi.ui.settings.SettingsScreen
import com.example.catatrapi.ui.settings.SettingsViewModel
import com.example.catatrapi.ui.theme.catatColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val AUTO_SWEEP_UNDO_TIMEOUT_MS = 10_000L

@Composable
fun CatatRapiAppRoot(
    mainViewModel: MainViewModel = hiltViewModel(),
) {
    val entryState by mainViewModel.entryState.collectAsStateWithLifecycle()
    var isOnboardingInProgress by rememberSaveable { mutableStateOf(false) }
    var onboardingCompletedManually by rememberSaveable { mutableStateOf(false) }

    if (entryState == AppEntryState.NeedsAuth) {
        isOnboardingInProgress = false
        onboardingCompletedManually = false
    } else if (entryState == AppEntryState.NeedsOnboarding && !onboardingCompletedManually) {
        isOnboardingInProgress = true
    }

    when {
        entryState == AppEntryState.Loading && !isOnboardingInProgress -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.catatColors.lime)
            }
        }
        entryState == AppEntryState.NeedsAuth -> {
            AuthScreen()
        }
        (entryState == AppEntryState.NeedsOnboarding || isOnboardingInProgress) && !onboardingCompletedManually -> {
            OnboardingScreen(
                onOnboardingCompleted = {
                    onboardingCompletedManually = true
                    isOnboardingInProgress = false
                },
            )
        }
        else -> {
            MainScaffold()
        }
    }
}

@Composable
fun MainScaffold(
    cashflowViewModel: CashflowViewModel = hiltViewModel(),
    dashboardViewModel: DashboardViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val colors = MaterialTheme.catatColors
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: MainTab.DASHBOARD.route

    val cashflowUiState by cashflowViewModel.uiState.collectAsStateWithLifecycle()
    val dashboardUiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val pagedTransactions = cashflowViewModel.pagedTransactions.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showTransactionSheet by remember { mutableStateOf(false) }
    var initialTransactionType by remember { mutableStateOf<TransactionType?>(null) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    var goalsSegment by rememberSaveable { mutableIntStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Dievaluasi oleh LocalAlertNotifier saat notifikasi dipicu */ },
    )

    LaunchedEffect(Unit) {
        if (!notificationPermissionRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionRequested = true
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                runCatching {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    // Konsumsi pesan CashflowViewModel di level MainScaffold agar input cepat dari FAB Dashboard tetap menampilkan Snackbar
    LaunchedEffect(cashflowUiState.userMessage) {
        cashflowUiState.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            cashflowViewModel.consumeUserMessage()
        }
    }

    // GS-05: Mekanisme Snackbar Undo selama 10 detik pada scope MainScaffold agar tidak putus saat berpindah tab
    fun showAutoSweepUndoSnackbar(
        message: String,
        contributionIds: List<Long>,
        onUndo: (List<Long>) -> Unit,
    ) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(AUTO_SWEEP_UNDO_TIMEOUT_MS) {
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "UNDO",
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                onUndo(contributionIds)
            } else {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }
    }

    fun navigateToTopLevelTab(tab: MainTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSettings() {
        navController.navigate(SettingsRoutes.ROUTE) {
            launchSingleTop = true
        }
    }

    val topLevelRoutes = remember { MainTab.entries.map { it.route }.toSet() }
    val showBottomBar = currentRoute in topLevelRoutes
    val activeTab = MainTab.entries.firstOrNull {
        currentRoute == it.route || currentRoute.startsWith(it.route + "/")
    } ?: MainTab.DASHBOARD

    val navItems = remember {
        MainTab.entries.map { tab ->
            CatatRapiNavItem(
                route = tab.route,
                title = tab.title,
                iconRes = tab.iconRes,
            )
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                CatatRapiSnackbar(snackbarData = data)
            }
        },
        bottomBar = {
            if (showBottomBar) {
                CatatRapiBottomBar(
                    items = navItems,
                    selectedRoute = activeTab.route,
                    onSelect = { item ->
                        val targetTab = MainTab.entries.first { it.route == item.route }
                        if (activeTab != targetTab) {
                            navigateToTopLevelTab(targetTab)
                        } else if (currentRoute != targetTab.route) {
                            navController.popBackStack(targetTab.route, inclusive = false)
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (showBottomBar && activeTab.showQuickTransactionFab) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.lime,
                    contentColor = colors.onAccent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) {
                            editingTransaction = null
                            initialTransactionType = null
                            showTransactionSheet = true
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "+ Transaksi",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onAccent,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MainTab.DASHBOARD.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(MainTab.DASHBOARD.route) {
                DashboardScreen(
                    uiState = dashboardUiState,
                    snackbarHostState = snackbarHostState,
                    onOpenGoalDetail = { goalId ->
                        navController.navigate(GoalRoutes.detail(goalId))
                    },
                    onOpenGoalsTab = {
                        goalsSegment = 0
                        navigateToTopLevelTab(MainTab.GOALS_WEALTH)
                    },
                    onOpenPortfolioTab = {
                        goalsSegment = 1
                        navigateToTopLevelTab(MainTab.GOALS_WEALTH)
                    },
                    onOpenCashflowTab = { navigateToTopLevelTab(MainTab.CASHFLOW) },
                    onOpenAnalyticsTab = { navigateToTopLevelTab(MainTab.ANALYTICS) },
                    onOpenSettings = ::openSettings,
                    onQuickTransferClick = {
                        editingTransaction = null
                        initialTransactionType = TransactionType.TRANSFER
                        showTransactionSheet = true
                    },
                    onEditTransactionClick = { tx ->
                        if (tx.isInvestmentTransaction) {
                            cashflowViewModel.deleteTransaction(tx)
                        } else {
                            editingTransaction = tx
                            initialTransactionType = null
                            showTransactionSheet = true
                        }
                    },
                    onExecuteAutoSweep = {
                        dashboardViewModel.executeAutoSweep { msg, ids ->
                            showAutoSweepUndoSnackbar(
                                message = msg,
                                contributionIds = ids,
                                onUndo = dashboardViewModel::undoAutoSweep,
                            )
                        }
                    },
                    onDismissImpactBanner = dashboardViewModel::dismissImpactBanner,
                    onSaveFinancialSettings = dashboardViewModel::saveFinancialSettings,
                    onConsumeMessage = dashboardViewModel::consumeUserMessage,
                )
            }

            composable(MainTab.CASHFLOW.route) {
                CashflowScreen(
                    uiState = cashflowUiState,
                    pagedItems = pagedTransactions,
                    snackbarHostState = snackbarHostState,
                    onOpenSettings = ::openSettings,
                    onPreviousMonth = cashflowViewModel::onPreviousMonth,
                    onNextMonth = cashflowViewModel::onNextMonth,
                    onSearchQueryChange = cashflowViewModel::onSearchQueryChange,
                    onSelectWalletFilter = cashflowViewModel::onSelectWalletFilter,
                    onSelectTypeFilter = cashflowViewModel::onSelectTypeFilter,
                    onSelectCategoryFilter = cashflowViewModel::onSelectCategoryFilter,
                    onClearFilters = cashflowViewModel::clearFilters,
                    onCreateWallet = cashflowViewModel::createWallet,
                    onUpdateWallet = cashflowViewModel::updateWallet,
                    onArchiveWallet = cashflowViewModel::archiveWallet,
                    onEditTransactionRequest = { tx ->
                        if (tx.isInvestmentTransaction) {
                            cashflowViewModel.deleteTransaction(tx)
                        } else {
                            editingTransaction = tx
                            initialTransactionType = null
                            showTransactionSheet = true
                        }
                    },
                    onDeleteTransaction = cashflowViewModel::deleteTransaction,
                    onUpsertCategoryBudget = cashflowViewModel::upsertCategoryBudget,
                    onDeleteCategoryBudget = cashflowViewModel::deleteCategoryBudget,
                    onCreateRecurringTransaction = cashflowViewModel::createRecurringTransaction,
                    onToggleRecurringTransaction = cashflowViewModel::toggleRecurringTransaction,
                    onDeleteRecurringTransaction = cashflowViewModel::deleteRecurringTransaction,
                    onRunDueRecurringNow = cashflowViewModel::runDueRecurringTransactionsNow,
                    onConsumeMessage = cashflowViewModel::consumeUserMessage,
                )
            }

            composable(MainTab.GOALS_WEALTH.route) {
                val goalsViewModel: GoalsViewModel = hiltViewModel()
                val goalsUiState by goalsViewModel.uiState.collectAsStateWithLifecycle()
                val portfolioViewModel: PortfolioViewModel = hiltViewModel()
                val portfolioUiState by portfolioViewModel.uiState.collectAsStateWithLifecycle()
                GoalsScreen(
                    uiState = goalsUiState,
                    snackbarHostState = snackbarHostState,
                    selectedSegment = goalsSegment,
                    onSelectSegment = { goalsSegment = it },
                    onOpenSettings = ::openSettings,
                    onCreateGoal = goalsViewModel::createGoal,
                    onOpenGoal = { goalId -> navController.navigate(GoalRoutes.detail(goalId)) },
                    onConsumeMessage = goalsViewModel::consumeUserMessage,
                    onMoveGoalPriority = goalsViewModel::moveGoalPriority,
                    portfolioUiState = portfolioUiState,
                    onAddPortfolioAsset = portfolioViewModel::addAsset,
                    onUpdateManualAssetPrice = portfolioViewModel::updateManualPrice,
                    onBuyPortfolioAsset = portfolioViewModel::buyAsset,
                    onSellPortfolioAsset = portfolioViewModel::sellAsset,
                    onOpenPortfolioAsset = { portfolioId ->
                        navController.navigate(PortfolioRoutes.detail(portfolioId))
                    },
                    onSyncPortfolioMarketPrices = portfolioViewModel::syncMarketPrices,
                    onConsumePortfolioMessage = portfolioViewModel::consumeUserMessage,
                )
            }

            composable(
                route = PortfolioRoutes.DETAIL_PATTERN,
                arguments = listOf(
                    navArgument(PortfolioRoutes.PORTFOLIO_ID_ARG) { type = NavType.LongType },
                ),
            ) {
                val detailViewModel: PortfolioDetailViewModel = hiltViewModel()
                val detailUiState by detailViewModel.uiState.collectAsStateWithLifecycle()
                PortfolioDetailScreen(
                    uiState = detailUiState,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() },
                    onBuy = detailViewModel::buyAsset,
                    onSell = detailViewModel::sellAsset,
                    onUpdateManualPrice = detailViewModel::updateManualPrice,
                    onSyncMarketPrice = detailViewModel::syncMarketPrice,
                    onConsumeMessage = detailViewModel::consumeUserMessage,
                )
            }

            composable(
                route = GoalRoutes.DETAIL_PATTERN,
                arguments = listOf(
                    navArgument(GoalRoutes.GOAL_ID_ARG) { type = NavType.LongType },
                ),
            ) {
                val detailViewModel: GoalDetailViewModel = hiltViewModel()
                val detailUiState by detailViewModel.uiState.collectAsStateWithLifecycle()
                GoalDetailScreen(
                    uiState = detailUiState,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() },
                    onContribute = detailViewModel::contribute,
                    onWithdraw = detailViewModel::withdraw,
                    onAutoSweep = {
                        detailViewModel.executeAutoSweep { msg, ids ->
                            showAutoSweepUndoSnackbar(
                                message = msg,
                                contributionIds = ids,
                                onUndo = detailViewModel::undoAutoSweep,
                            )
                        }
                    },
                    onConsumeMessage = detailViewModel::consumeUserMessage,
                )
            }

            composable(MainTab.ANALYTICS.route) {
                val analyticsViewModel: AnalyticsViewModel = hiltViewModel()
                val analyticsUiState by analyticsViewModel.uiState.collectAsStateWithLifecycle()
                AnalyticsScreen(
                    uiState = analyticsUiState,
                    snackbarHostState = snackbarHostState,
                    onOpenSettings = ::openSettings,
                    onPreviousMonth = analyticsViewModel::onPreviousMonth,
                    onNextMonth = analyticsViewModel::onNextMonth,
                    onSelectGranularity = analyticsViewModel::onSelectGranularity,
                    onSelectNetWorthRange = analyticsViewModel::onSelectNetWorthRange,
                    onExportReport = analyticsViewModel::exportMonthlyReport,
                    onConsumeMessage = analyticsViewModel::consumeUserMessage,
                )
            }

            composable(SettingsRoutes.ROUTE) {
                val settingsViewModel: SettingsViewModel = hiltViewModel()
                val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = settingsUiState,
                    snackbarHostState = snackbarHostState,
                    onBack = { navController.popBackStack() },
                    onSaveBiometric = settingsViewModel::saveBiometricSettings,
                    onSaveBuffers = settingsViewModel::saveBufferSettings,
                    onCreateWallet = settingsViewModel::createWallet,
                    onUpdateWallet = settingsViewModel::updateWallet,
                    onArchiveWallet = settingsViewModel::archiveWallet,
                    onExportEncryptedBackup = settingsViewModel::exportEncryptedBackup,
                    onImportEncryptedBackup = settingsViewModel::importEncryptedBackup,
                    onUpdateAccountProfile = settingsViewModel::updateAccountProfile,
                    onChangeAccountPassword = settingsViewModel::changeAccountPassword,
                    onConsumePasswordUpdated = settingsViewModel::consumePasswordUpdated,
                    onLogout = settingsViewModel::logout,
                    onConsumeMessage = settingsViewModel::consumeUserMessage,
                )
            }
        }
    }

    if (showTransactionSheet) {
        TransactionFormSheet(
            wallets = cashflowUiState.wallets,
            currentSpendable = cashflowUiState.spendableBalance,
            initialWalletId = cashflowUiState.filter.walletId,
            initialType = initialTransactionType,
            editingTransaction = editingTransaction,
            onDismiss = {
                showTransactionSheet = false
                editingTransaction = null
                initialTransactionType = null
            },
            onSaveIncomeOrExpense = { walletId, type, amount, category, note ->
                showTransactionSheet = false
                initialTransactionType = null
                cashflowViewModel.recordIncomeOrExpense(
                    walletId = walletId,
                    type = type,
                    amount = amount,
                    category = category,
                    note = note,
                )
            },
            onSaveTransfer = { fromId, toId, amount, fee, note ->
                showTransactionSheet = false
                initialTransactionType = null
                cashflowViewModel.transferBetweenWallets(
                    fromWalletId = fromId,
                    toWalletId = toId,
                    amount = amount,
                    fee = fee,
                    note = note,
                )
            },
            onSaveEdit = { updated ->
                showTransactionSheet = false
                editingTransaction = null
                initialTransactionType = null
                cashflowViewModel.editTransaction(updated)
            },
        )
    }
}
