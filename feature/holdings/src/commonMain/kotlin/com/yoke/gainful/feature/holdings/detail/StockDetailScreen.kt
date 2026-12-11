package com.yoke.gainful.feature.holdings.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.designsystem.components.bottomBarPadding
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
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
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PriceHeroCard(uiState)
                    StockChartCard(
                        state = uiState,
                        onPeriodSelected = { onIntent(StockDetailIntent.SelectPeriod(it)) },
                        onTradeClick = { onIntent(StockDetailIntent.HighlightTrade(it)) },
                    )
                    QuoteDataCard(uiState)
                    if (uiState.position.status != StockPositionStatus.NONE) {
                        PositionCard(uiState)
                        TradesCard(state = uiState, onIntent = onIntent)
                    }

                    Spacer(modifier = Modifier.bottomBarPadding())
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
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = pinYin,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimary,
                    letterSpacing = 0.4.sp,
                )
                Text(
                    text = name,
                    fontSize = 13.sp,
                    color = TextMuted,
                )
            }

            LoadingSpinner()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(Res.string.loading_quote),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                )
                LoadingDots()
            }
        }
    }
}
