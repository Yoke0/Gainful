package com.yoke.gainful.feature.holdings.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.feature.holdings.detail.components.PositionCard
import com.yoke.gainful.feature.holdings.detail.components.PriceHeroCard
import com.yoke.gainful.feature.holdings.detail.components.QuoteDataCard
import com.yoke.gainful.feature.holdings.detail.components.StockChartCard
import com.yoke.gainful.feature.holdings.detail.components.TradesCard
import com.yoke.gainful.model.StockPositionStatus
import com.yoke.gainful.ui.GainfulErrorPage
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.back_to_holdings
import gainful.feature.holdings.generated.resources.error_desc
import gainful.feature.holdings.generated.resources.error_title
import gainful.feature.holdings.generated.resources.loading_quote
import gainful.feature.holdings.generated.resources.retry
import org.jetbrains.compose.resources.stringResource

@Composable
fun StockDetailScreen(
    viewModel: StockDetailViewModel,
    onBack: () -> Unit,
) {
    val uiState = viewModel.uiState.collectAsState().value

    StockDetailScreen(
        uiState = uiState,
        onBack = onBack,
        onIntent = viewModel::onIntent,
    )
}

@Composable
private fun StockDetailScreen(
    uiState: StockDetailUiState,
    onBack: () -> Unit,
    onIntent: (StockDetailIntent) -> Unit,
) {
    when (uiState) {
        is StockDetailUiState.Loading -> {
            LoadingCenterArea(uiState.pinYin, uiState.name)
        }

        is StockDetailUiState.Error -> {
            GainfulErrorPage(
                title = stringResource(Res.string.error_title),
                description = stringResource(Res.string.error_desc),
                onRetry = { onIntent(StockDetailIntent.Retry) },
                retryLabel = stringResource(Res.string.retry),
                onBack = onBack,
                backLabel = stringResource(Res.string.back_to_holdings),
            )
        }

        is StockDetailUiState.Success -> {
            GainfulScaffold(
                contentMaxWidth = PageContentMaxWidth,
                appTopBar = {
                    GainfulTopAppBar(
                        title = uiState.name,
                        subtitle =
                            listOf(uiState.pinYin, uiState.code)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                        navigationIcon = { BackNavigationIcon(onClick = onBack) },
                    )
                },
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .pageBottomPadding(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PriceHeroCard(uiState)
                    StockChartCard(
                        state = uiState,
                        onPeriodSelected = { onIntent(StockDetailIntent.SelectPeriod(it)) },
                        onDailyChartSelected = { onIntent(StockDetailIntent.SelectDailyChart(it)) },
                        onTradeClick = { onIntent(StockDetailIntent.HighlightTrade(it)) },
                    )
                    QuoteDataCard(uiState)
                    if (uiState.position.status != StockPositionStatus.NONE) {
                        PositionCard(uiState)
                        TradesCard(state = uiState, onIntent = onIntent)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingCenterArea(
    pinYin: String,
    name: String,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = pinYin,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LoadingSpinner()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.loading_quote),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LoadingDots()
            }
        }
    }
}
