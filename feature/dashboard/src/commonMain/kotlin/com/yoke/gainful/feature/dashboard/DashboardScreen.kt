package com.yoke.gainful.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.bottomBarPadding
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.feature.dashboard.components.DashboardEmptyState
import com.yoke.gainful.feature.dashboard.components.DashboardHoldingsSection
import com.yoke.gainful.feature.dashboard.components.DashboardSummaryCard
import com.yoke.gainful.feature.dashboard.components.DashboardTopBar
import com.yoke.gainful.feature.dashboard.components.DashboardTrendCard
import com.yoke.gainful.feature.dashboard.components.DashboardTrendCardMinHeight
import com.yoke.gainful.feature.dashboard.components.PnlOverviewCard
import com.yoke.gainful.feature.dashboard.components.dashboardHoldingsSectionHeight
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.ObserveSnackbarEvents
import gainful.core.ui.generated.resources.month_day_format
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.load_failed
import gainful.feature.dashboard.generated.resources.pnl_detail_date_range
import gainful.feature.dashboard.generated.resources.pnl_detail_day_format
import gainful.feature.dashboard.generated.resources.pnl_year_label
import gainful.feature.dashboard.generated.resources.pnl_year_month_label
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import gainful.core.ui.generated.resources.Res as UiRes

private val CompactContentMaxWidth = 720.dp
private val ExpandedContentMaxWidth = 1200.dp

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
    val contentMaxWidth = if (isExpanded) ExpandedContentMaxWidth else CompactContentMaxWidth

    GainfulScaffold(
        modifier = Modifier.fillMaxSize(),
        appTopBar = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                DashboardTopBar(
                    countdown = countdown,
                    isRefreshing = isRefreshing,
                    refreshEnabled = uiState.hasPortfolioData,
                    onRefresh = { onIntent(DashboardIntent.Refresh) },
                    modifier =
                        Modifier
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                )
            }
        },
    ) {
        ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = TextUnit.Unspecified)) {
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingDots()
                    }
                }

                !uiState.hasPortfolioData -> {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        DashboardEmptyState(
                            onAddTransaction = onAddTransaction,
                            modifier = Modifier.widthIn(max = 480.dp),
                        )
                    }
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DashboardContentContainer(maxWidth = contentMaxWidth) {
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
                                    modifier = Modifier.padding(bottom = 24.dp),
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
                                        when {
                                            isExpanded -> Modifier.padding(bottom = 24.dp)
                                            uiState.holdings.isEmpty() -> Modifier.bottomBarPadding().padding(bottom = 14.dp)
                                            else -> Modifier
                                        },
                                )
                                if (uiState.holdings.isNotEmpty()) {
                                    DashboardHoldingsSection(
                                        holdings = uiState.holdings,
                                        dailyPnl = uiState.holdingDailyPnl,
                                        onViewAll = onViewAllHoldings,
                                        modifier = Modifier.bottomBarPadding().padding(bottom = 14.dp),
                                    )
                                }
                            }
                        }

                        if (!isExpanded) {
                            BottomFade()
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
    maxWidth: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
private fun BoxScope.BottomFade() {
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(108.dp)
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                Color.Transparent,
                                Background.copy(alpha = 0.82f),
                                Background,
                            ),
                    ),
                ),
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
            val startLabel = stringResource(UiRes.string.month_day_format, start.month.number, start.day)
            val endLabel = stringResource(UiRes.string.month_day_format, end.month.number, end.day)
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
