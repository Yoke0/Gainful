package com.yoke.gainful.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.designsystem.platform.platformNavigationBarsPadding
import com.yoke.gainful.feature.dashboard.components.DashboardEmptyState
import com.yoke.gainful.feature.dashboard.components.DashboardHoldingsSection
import com.yoke.gainful.feature.dashboard.components.DashboardSummaryCard
import com.yoke.gainful.feature.dashboard.components.DashboardTopBar
import com.yoke.gainful.feature.dashboard.components.DashboardTrendCard
import com.yoke.gainful.feature.dashboard.components.DashboardTrendCardMinHeight
import com.yoke.gainful.feature.dashboard.components.PnlOverviewCard
import com.yoke.gainful.feature.dashboard.components.dashboardHoldingsSectionHeight
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.ui.GainfulErrorPage
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.ObserveSnackbarEvents
import com.yoke.gainful.ui.formatMonthDayText
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.load_failed
import gainful.feature.dashboard.generated.resources.load_failed_desc
import gainful.feature.dashboard.generated.resources.pnl_detail_date_range
import gainful.feature.dashboard.generated.resources.pnl_detail_day_format
import gainful.feature.dashboard.generated.resources.pnl_year_label
import gainful.feature.dashboard.generated.resources.pnl_year_month_label
import gainful.feature.dashboard.generated.resources.retry
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onViewAllHoldings: () -> Unit = {},
    onAddTransaction: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current

    val loadFailedMessage = stringResource(Res.string.load_failed)
    ObserveSnackbarEvents(
        events = viewModel.events,
        snackbarHostState = snackbarHostState,
        fallbackMessage = loadFailedMessage,
    )

    DashboardScreen(
        uiState = uiState,
        countdown = viewModel.countdown,
        isRefreshing = viewModel.isRefreshing,
        onIntent = viewModel::onIntent,
        onViewAllHoldings = onViewAllHoldings,
        onAddTransaction = onAddTransaction,
    )
}

@Composable
private fun DashboardScreen(
    uiState: DashboardUiState,
    countdown: StateFlow<Int>,
    isRefreshing: StateFlow<Boolean>,
    onIntent: (DashboardIntent) -> Unit,
    onViewAllHoldings: () -> Unit,
    onAddTransaction: () -> Unit,
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isExpanded = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    GainfulScaffold(
        contentMaxWidth = PageContentMaxWidth,
        appTopBar = {
            DashboardTopBar(
                countdown = countdown,
                isRefreshing = isRefreshing,
                refreshEnabled = uiState.hasPortfolioData,
                onRefresh = { onIntent(DashboardIntent.Refresh) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().platformNavigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingDots()
                }
            }

            uiState.loadError != null && !uiState.hasPortfolioData -> {
                GainfulErrorPage(
                    title = stringResource(Res.string.load_failed),
                    description = stringResource(Res.string.load_failed_desc),
                    onRetry = { onIntent(DashboardIntent.RetryLoad) },
                    retryLabel = stringResource(Res.string.retry),
                    backLabel = "",
                )
            }

            !uiState.hasPortfolioData -> {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .platformNavigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    DashboardEmptyState(
                        onAddTransaction = onAddTransaction,
                        modifier = Modifier.widthIn(max = 480.dp),
                    )
                }
            }

            else -> {
                DashboardContentContainer {
                    DashboardSummaryCard(
                        totalValue = uiState.totalMarketValue,
                        dayPnl = uiState.dayPnl,
                        dayPnlPercent = uiState.dayPnlPercent,
                        historicalPnl = uiState.totalGain,
                        historicalPnlPercent = uiState.totalGainPercent,
                    )

                    if (isExpanded && uiState.holdings.isNotEmpty()) {
                        // Both cards share a deterministic height: the holdings card is
                        // built from fixed-height rows, so intrinsic measurement (which
                        // would measure the chart and every row twice) is unnecessary.
                        val holdingsHeight = dashboardHoldingsSectionHeight(uiState.holdings.size)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(maxOf(holdingsHeight, DashboardTrendCardMinHeight)),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            DashboardTrendCard(
                                holdings = uiState.holdings,
                                expanded = true,
                                modifier =
                                    Modifier
                                        .weight(1.4f)
                                        .fillMaxHeight(),
                            )
                            DashboardHoldingsSection(
                                holdings = uiState.holdings,
                                dailyPnl = uiState.holdingDailyPnl,
                                onViewAll = onViewAllHoldings,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        PnlOverviewCard(
                            uiState = uiState,
                            expanded = true,
                            onIntent = onIntent,
                            modifier = Modifier.pageBottomPadding(),
                        )
                    } else {
                        if (uiState.holdings.isNotEmpty()) {
                            DashboardTrendCard(
                                holdings = uiState.holdings,
                                expanded = false,
                            )
                        }
                        PnlOverviewCard(
                            uiState = uiState,
                            expanded = isExpanded,
                            onIntent = onIntent,
                            modifier =
                                if (uiState.holdings.isEmpty()) {
                                    Modifier.pageBottomPadding()
                                } else {
                                    Modifier
                                },
                        )
                        if (uiState.holdings.isNotEmpty()) {
                            DashboardHoldingsSection(
                                holdings = uiState.holdings,
                                dailyPnl = uiState.holdingDailyPnl,
                                onViewAll = onViewAllHoldings,
                                modifier = Modifier.pageBottomPadding(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.selectedPnlDate != null) {
        StockPnlDetailDialog(
            details = uiState.stockPnlDetails,
            isNonTradingDay = uiState.isNonTradingDay,
            dateLabel = pnlDetailDateLabel(uiState),
            onDismiss = { onIntent(DashboardIntent.DismissPnlDetail) },
        )
    }
}

@Composable
private fun DashboardContentContainer(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun pnlDetailDateLabel(uiState: DashboardUiState): String? {
    val start = uiState.selectedPnlDate ?: return null

    return when (uiState.selectedPnlPeriod) {
        PnlPeriodType.DAY -> {
            stringResource(Res.string.pnl_detail_day_format, start.year, start.month.number, start.day)
        }

        PnlPeriodType.WEEK -> {
            val end = uiState.selectedPnlEndDate ?: start
            val startLabel = start.formatMonthDayText()
            val endLabel = end.formatMonthDayText()
            stringResource(Res.string.pnl_detail_date_range, startLabel, endLabel)
        }

        PnlPeriodType.MONTH -> {
            stringResource(Res.string.pnl_year_month_label, start.year, start.month.number)
        }

        PnlPeriodType.YEAR -> {
            stringResource(Res.string.pnl_year_label, start.year)
        }
    }
}
