package com.yoke.gainful.feature.transactions.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.components.BackNavigationIcon
import com.yoke.gainful.designsystem.components.FormContentMaxWidth
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulScaffold
import com.yoke.gainful.designsystem.components.GainfulSectionHeading
import com.yoke.gainful.designsystem.components.GainfulTextField
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.platformImePadding
import com.yoke.gainful.designsystem.components.rememberTextFieldStateWithCallback
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.interaction.gainfulSelectable
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.DateTimePickerField
import com.yoke.gainful.ui.DateTimePickerSheet
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.ObserveSnackbarEvents
import com.yoke.gainful.ui.displayColor
import com.yoke.gainful.ui.displayDimColor
import com.yoke.gainful.ui.formatShares
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_coin_dollar
import gainful.core.designsystem.generated.resources.ic_info
import gainful.core.designsystem.generated.resources.ic_search
import gainful.core.designsystem.generated.resources.ic_trending_down
import gainful.core.designsystem.generated.resources.ic_trending_up
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.add_transaction_title
import gainful.feature.transactions.generated.resources.amount_placeholder
import gainful.feature.transactions.generated.resources.amount_unit
import gainful.feature.transactions.generated.resources.asset_section
import gainful.feature.transactions.generated.resources.badge_actual
import gainful.feature.transactions.generated.resources.badge_auto
import gainful.feature.transactions.generated.resources.buy
import gainful.feature.transactions.generated.resources.change_asset
import gainful.feature.transactions.generated.resources.clear_search
import gainful.feature.transactions.generated.resources.dividend
import gainful.feature.transactions.generated.resources.dividend_amount
import gainful.feature.transactions.generated.resources.dividend_credit
import gainful.feature.transactions.generated.resources.dividend_date
import gainful.feature.transactions.generated.resources.dividend_details_section
import gainful.feature.transactions.generated.resources.estimated_expense
import gainful.feature.transactions.generated.resources.estimated_income
import gainful.feature.transactions.generated.resources.existing_holdings
import gainful.feature.transactions.generated.resources.fee_label
import gainful.feature.transactions.generated.resources.formula_buy
import gainful.feature.transactions.generated.resources.formula_dividend
import gainful.feature.transactions.generated.resources.formula_sell
import gainful.feature.transactions.generated.resources.gross_price_qty
import gainful.feature.transactions.generated.resources.hint_amount
import gainful.feature.transactions.generated.resources.hint_dividend_amount
import gainful.feature.transactions.generated.resources.hint_fee_buy
import gainful.feature.transactions.generated.resources.hint_fee_sell
import gainful.feature.transactions.generated.resources.hint_over_sell
import gainful.feature.transactions.generated.resources.hint_price
import gainful.feature.transactions.generated.resources.hint_quantity
import gainful.feature.transactions.generated.resources.hint_select_asset
import gainful.feature.transactions.generated.resources.hint_select_holding
import gainful.feature.transactions.generated.resources.holding_quantity_format
import gainful.feature.transactions.generated.resources.holdings_count_format
import gainful.feature.transactions.generated.resources.no_holdings_hint
import gainful.feature.transactions.generated.resources.no_match_stock
import gainful.feature.transactions.generated.resources.quantity_unit
import gainful.feature.transactions.generated.resources.save_failed
import gainful.feature.transactions.generated.resources.save_transaction
import gainful.feature.transactions.generated.resources.search_asset_subtitle
import gainful.feature.transactions.generated.resources.search_asset_title
import gainful.feature.transactions.generated.resources.search_holding_placeholder
import gainful.feature.transactions.generated.resources.search_holding_subtitle
import gainful.feature.transactions.generated.resources.search_holding_title
import gainful.feature.transactions.generated.resources.search_no_result_hint
import gainful.feature.transactions.generated.resources.search_no_result_holding_hint
import gainful.feature.transactions.generated.resources.search_prompt
import gainful.feature.transactions.generated.resources.search_stock_placeholder
import gainful.feature.transactions.generated.resources.select_asset_dividend_hint
import gainful.feature.transactions.generated.resources.select_asset_first
import gainful.feature.transactions.generated.resources.select_asset_trade_hint
import gainful.feature.transactions.generated.resources.select_trade_time_subtitle
import gainful.feature.transactions.generated.resources.select_trade_time_title
import gainful.feature.transactions.generated.resources.sell
import gainful.feature.transactions.generated.resources.trade_amount
import gainful.feature.transactions.generated.resources.trade_date
import gainful.feature.transactions.generated.resources.trade_details_section
import gainful.feature.transactions.generated.resources.trade_price
import gainful.feature.transactions.generated.resources.trade_quantity
import gainful.feature.transactions.generated.resources.type_label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun AddTransactionScreen(
    viewModel: AddTransactionViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = LocalSnackbarHostState.current

    val saveFailedMessage = stringResource(Res.string.save_failed)
    ObserveSnackbarEvents(
        events = viewModel.events,
        snackbarHostState = snackbarHostState,
        fallbackMessage = saveFailedMessage,
    )

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            onBack()
        }
    }

    AddTransactionScreen(
        uiState = uiState,
        onBack = onBack,
        onIntent = viewModel::onIntent,
    )

    if (uiState.showCalendar) {
        DateTimePickerSheet(
            initialSelectedDateTimeMillis = uiState.dateTimeMillis,
            selectableToTodayOnly = true,
            title = stringResource(Res.string.select_trade_time_title),
            subtitle = stringResource(Res.string.select_trade_time_subtitle),
            onDateTimeSelected = {
                viewModel.onIntent(AddTransactionIntent.DateTimeChanged(it))
                viewModel.onIntent(AddTransactionIntent.HideCalendar)
            },
            onDismiss = { viewModel.onIntent(AddTransactionIntent.HideCalendar) },
        )
    }
}

@Composable
private fun AddTransactionScreen(
    uiState: AddTransactionUiState,
    onBack: () -> Unit,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    GainfulScaffold(
        contentMaxWidth = FormContentMaxWidth,
        appTopBar = {
            GainfulTopAppBar(
                title = stringResource(Res.string.add_transaction_title),
                navigationIcon = { BackNavigationIcon(onClick = onBack) },
            )
        },
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .platformImePadding(),
        ) {
            val compactFooter = maxHeight < 360.dp
            val scrollFooter = maxHeight < 120.dp
            Column {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    TypeSection(
                        selectedType = uiState.type,
                        onIntent = onIntent,
                    )
                    AssetSection(
                        uiState = uiState,
                        onIntent = onIntent,
                    )
                    DetailSection(
                        uiState = uiState,
                        onIntent = onIntent,
                    )
                    if (compactFooter) {
                        TransactionAmountSummary(uiState = uiState)
                    }
                    if (scrollFooter) {
                        // An unusually tall IME must not leave a zero-height form viewport.
                        AddTransactionFooter(
                            uiState = uiState,
                            compact = true,
                            onSave = { onIntent(AddTransactionIntent.SaveTransaction) },
                        )
                    }
                }

                if (!scrollFooter) {
                    AddTransactionFooter(
                        uiState = uiState,
                        compact = compactFooter,
                        onSave = { onIntent(AddTransactionIntent.SaveTransaction) },
                    )
                }
            }
        }
    }

    if (uiState.showSearch) {
        AssetPickerSheet(
            uiState = uiState,
            onDismiss = { onIntent(AddTransactionIntent.CloseSearch) },
            onIntent = onIntent,
        )
    }
}

@Composable
private fun TypeSection(
    selectedType: TransactionType,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    GainfulSectionHeading(stringResource(Res.string.type_label)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TransactionTypeTab(
                type = TransactionType.BUY,
                label = stringResource(Res.string.buy),
                icon = painterResource(DsRes.drawable.ic_trending_up),
                isSelected = selectedType == TransactionType.BUY,
                modifier = Modifier.weight(1f),
                onClick = { onIntent(AddTransactionIntent.SelectType(TransactionType.BUY)) },
            )
            TransactionTypeTab(
                type = TransactionType.SELL,
                label = stringResource(Res.string.sell),
                icon = painterResource(DsRes.drawable.ic_trending_down),
                isSelected = selectedType == TransactionType.SELL,
                modifier = Modifier.weight(1f),
                onClick = { onIntent(AddTransactionIntent.SelectType(TransactionType.SELL)) },
            )
            TransactionTypeTab(
                type = TransactionType.DIVIDEND,
                label = stringResource(Res.string.dividend),
                icon = painterResource(DsRes.drawable.ic_coin_dollar),
                isSelected = selectedType == TransactionType.DIVIDEND,
                modifier = Modifier.weight(1f),
                onClick = { onIntent(AddTransactionIntent.SelectType(TransactionType.DIVIDEND)) },
            )
        }
    }
}

@Composable
private fun TransactionTypeTab(
    type: TransactionType,
    label: String,
    icon: Painter,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = type.displayColor()
    val background =
        if (isSelected) {
            type.displayDimColor()
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    val borderColor =
        when {
            !isSelected -> MaterialTheme.colorScheme.outlineVariant
            type == TransactionType.DIVIDEND -> accent.copy(alpha = 0.22f)
            else -> accent.copy(alpha = 0.45f)
        }
    val contentColor =
        if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier =
            modifier
                .height(44.dp)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, borderColor, CircleShape)
                .gainfulSelectable(
                    shape = CircleShape,
                    selected = isSelected,
                    role = Role.Tab,
                    onClick = onClick,
                ).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = contentColor,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AssetSection(
    uiState: AddTransactionUiState,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    GainfulSectionHeading(stringResource(Res.string.asset_section)) {
        val selectedAsset = uiState.selectedAsset
        if (selectedAsset != null) {
            SelectedAssetCard(
                asset = selectedAsset,
                holding = uiState.selectedHolding,
                onChange = { onIntent(AddTransactionIntent.OpenSearch) },
            )
        } else {
            AssetSelectCard(
                placeholder =
                    stringResource(
                        if (uiState.type == TransactionType.BUY) {
                            Res.string.search_stock_placeholder
                        } else {
                            Res.string.search_holding_placeholder
                        },
                    ),
                onClick = { onIntent(AddTransactionIntent.OpenSearch) },
            )
        }
    }
}

@Composable
private fun SelectedAssetCard(
    asset: Asset,
    holding: HoldingDisplay?,
    onChange: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    MaterialTheme.shapes.medium,
                ).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (holding != null) {
                    HoldingPill(quantity = holding.quantity)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (asset.pinYin.isBlank()) asset.code else "${asset.code} · ${asset.pinYin}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier =
                Modifier
                    .height(44.dp)
                    .clip(MaterialTheme.shapes.small)
                    .gainfulClickable(shape = MaterialTheme.shapes.small, onClick = onChange)
                    .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.change_asset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun HoldingPill(quantity: Double) {
    Text(
        text = stringResource(Res.string.holding_quantity_format, quantity.formatShares()),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun AssetSelectCard(
    placeholder: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .gainfulClickable(shape = MaterialTheme.shapes.medium, onClick = onClick)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(DsRes.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DetailSection(
    uiState: AddTransactionUiState,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    val isDividend = uiState.type == TransactionType.DIVIDEND
    GainfulSectionHeading(
        title =
            stringResource(
                if (isDividend) Res.string.dividend_details_section else Res.string.trade_details_section,
            ),
    ) {
        when {
            uiState.selectedAsset == null -> EmptyDetailCard(isDividend = isDividend)
            isDividend -> DividendFields(uiState = uiState, onIntent = onIntent)
            else -> TradeFields(uiState = uiState, onIntent = onIntent)
        }
    }
}

@Composable
private fun EmptyDetailCard(isDividend: Boolean) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter =
                    painterResource(
                        if (isDividend) DsRes.drawable.ic_coin_dollar else DsRes.drawable.ic_trending_up,
                    ),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.select_asset_first),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text =
                stringResource(
                    if (isDividend) {
                        Res.string.select_asset_dividend_hint
                    } else {
                        Res.string.select_asset_trade_hint
                    },
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TradeFields(
    uiState: AddTransactionUiState,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    val decimalKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val integerKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
    val quantityFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }

    Column {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FormField(
                    label = stringResource(Res.string.trade_price),
                    value = uiState.price,
                    onValueChange = { onIntent(AddTransactionIntent.PriceChanged(it)) },
                    suffix = stringResource(Res.string.amount_unit),
                    placeholder = stringResource(Res.string.amount_placeholder),
                    isError = uiState.priceError,
                    keyboardOptions = decimalKeyboard,
                    imeAction = ImeAction.Next,
                    onKeyboardAction = KeyboardActionHandler { quantityFocus.requestFocus() },
                    modifier = Modifier.weight(1f),
                )
                FormField(
                    label = stringResource(Res.string.trade_quantity),
                    value = uiState.quantity,
                    onValueChange = { onIntent(AddTransactionIntent.QuantityChanged(it)) },
                    suffix = stringResource(Res.string.quantity_unit),
                    placeholder = "0",
                    isError = uiState.quantityError,
                    keyboardOptions = integerKeyboard,
                    imeAction = ImeAction.Next,
                    focusRequester = quantityFocus,
                    onKeyboardAction = KeyboardActionHandler { amountFocus.requestFocus() },
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FormField(
                    label = stringResource(Res.string.trade_amount),
                    value = uiState.amount,
                    onValueChange = { onIntent(AddTransactionIntent.AmountChanged(it)) },
                    badge = stringResource(Res.string.badge_actual),
                    placeholder = stringResource(Res.string.amount_placeholder),
                    isError = uiState.amountError,
                    keyboardOptions = decimalKeyboard,
                    imeAction = ImeAction.Done,
                    focusRequester = amountFocus,
                    onKeyboardAction =
                        KeyboardActionHandler { performDefaultAction ->
                            performDefaultAction()
                            onIntent(AddTransactionIntent.SaveTransaction)
                        },
                    modifier = Modifier.weight(1f),
                )
                FormField(
                    label = stringResource(Res.string.fee_label),
                    value = uiState.feeValue?.formatLocalized() ?: "",
                    onValueChange = {},
                    badge = stringResource(Res.string.badge_auto),
                    readOnly = true,
                    modifier = Modifier.weight(1f),
                )
            }

            DateTimePickerField(
                label = stringResource(Res.string.trade_date),
                dateTimeMillis = uiState.dateTimeMillis,
                onClick = { onIntent(AddTransactionIntent.ShowCalendar) },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        FormulaNote(
            text =
                stringResource(
                    if (uiState.type == TransactionType.BUY) {
                        Res.string.formula_buy
                    } else {
                        Res.string.formula_sell
                    },
                ),
        )
    }
}

@Composable
private fun DividendFields(
    uiState: AddTransactionUiState,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    val decimalKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    Column {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                label = stringResource(Res.string.dividend_amount),
                value = uiState.amount,
                onValueChange = { onIntent(AddTransactionIntent.AmountChanged(it)) },
                badge = stringResource(Res.string.badge_actual),
                placeholder = stringResource(Res.string.amount_placeholder),
                isError = uiState.amountError,
                keyboardOptions = decimalKeyboard,
                imeAction = ImeAction.Done,
                onKeyboardAction =
                    KeyboardActionHandler { performDefaultAction ->
                        performDefaultAction()
                        onIntent(AddTransactionIntent.SaveTransaction)
                    },
                modifier = Modifier.fillMaxWidth(),
            )

            DateTimePickerField(
                label = stringResource(Res.string.dividend_date),
                dateTimeMillis = uiState.dateTimeMillis,
                onClick = { onIntent(AddTransactionIntent.ShowCalendar) },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        FormulaNote(text = stringResource(Res.string.formula_dividend))
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    badge: String? = null,
    placeholder: String = "",
    readOnly: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    imeAction: ImeAction = ImeAction.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    val borderColor =
        when {
            isError -> MaterialTheme.colorScheme.error
            focused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.outlineVariant
        }

    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (badge != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.extraSmall,
                            ).padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(shape)
                    .background(
                        if (readOnly) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                    )
                    .border(1.dp, borderColor, shape)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (readOnly) {
                Text(
                    text = value.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                EditableFieldValue(
                    label = label,
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = placeholder,
                    keyboardOptions = keyboardOptions,
                    imeAction = imeAction,
                    onKeyboardAction = onKeyboardAction,
                    focusRequester = focusRequester,
                    onFocusChanged = { focused = it },
                    modifier = Modifier.weight(1f),
                )
            }

            if (suffix != null) {
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EditableFieldValue(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardOptions: KeyboardOptions,
    imeAction: ImeAction,
    onKeyboardAction: KeyboardActionHandler?,
    focusRequester: FocusRequester?,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberTextFieldStateWithCallback(initialText = value, onTextChanged = onValueChange)

    GainfulTextField(
        state = state,
        modifier =
            modifier
                .semantics { contentDescription = label }
                .onFocusChanged {
                    onFocusChanged(it.isFocused)
                }
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
        placeholder = placeholder,
        textStyle =
            MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
            ),
        keyboardOptions = keyboardOptions.copy(imeAction = imeAction),
        onKeyboardAction = onKeyboardAction,
    )
}

@Composable
private fun FormulaNote(text: String) {
    val separatorIndex = text.indexOfFirst { it == '：' || it == ':' }
    val annotatedText =
        buildAnnotatedString {
            if (separatorIndex >= 0) {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                    append(text.substring(0, separatorIndex + 1))
                }
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(text.substring(separatorIndex + 1))
                }
            } else {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(text)
                }
            }
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_info),
            contentDescription = null,
            modifier =
                Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = annotatedText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AddTransactionFooter(
    uiState: AddTransactionUiState,
    compact: Boolean,
    onSave: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(
                    top = if (compact) 4.dp else 12.dp,
                    bottom = if (compact) 4.dp else 16.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
    ) {
        if (!compact) {
            TransactionAmountSummary(uiState = uiState)
        }

        PrimaryButton(
            label = stringResource(Res.string.save_transaction),
            modifier = Modifier.fillMaxWidth(),
            enabled = uiState.canSave,
            height = 48.dp,
            onClick = onSave,
        )

        val hint = uiState.hint
        Text(
            text = hint.toHintText(uiState),
            style = MaterialTheme.typography.labelSmall,
            color =
                if (hint?.isError == true) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 16.dp),
        )
    }
}

@Composable
private fun TransactionAmountSummary(uiState: AddTransactionUiState) {
    val isDividend = uiState.type == TransactionType.DIVIDEND
    val totalColor =
        if (uiState.totalValue != null) {
            uiState.type.displayColor()
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FooterSummaryItem(
            label =
                stringResource(
                    if (isDividend) Res.string.dividend_amount else Res.string.gross_price_qty,
                ),
            value = uiState.grossValue?.formatAmount() ?: "—",
            modifier = Modifier.weight(1f),
        )
        FooterSummaryItem(
            label = stringResource(Res.string.fee_label),
            value = uiState.feeValue?.formatAmount() ?: "—",
            modifier = Modifier.weight(0.8f),
        )
        FooterSummaryItem(
            label =
                stringResource(
                    when {
                        isDividend -> Res.string.dividend_credit
                        uiState.type == TransactionType.BUY -> Res.string.estimated_expense
                        else -> Res.string.estimated_income
                    },
                ),
            value = uiState.totalValue?.formatAmount() ?: "—",
            valueColor = totalColor,
            isTotal = true,
            modifier = Modifier.weight(1.15f),
        )
    }
}

@Composable
private fun FooterSummaryItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isTotal: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (isTotal) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style =
                if (isTotal) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodySmall
                },
            fontFamily = FontFamily.Monospace,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddTransactionHint?.toHintText(uiState: AddTransactionUiState): String =
    when (this) {
        null -> {
            ""
        }

        AddTransactionHint.SELECT_ASSET -> {
            stringResource(Res.string.hint_select_asset)
        }

        AddTransactionHint.SELECT_HOLDING -> {
            stringResource(Res.string.hint_select_holding)
        }

        AddTransactionHint.DIVIDEND_AMOUNT -> {
            stringResource(Res.string.hint_dividend_amount)
        }

        AddTransactionHint.PRICE -> {
            stringResource(Res.string.hint_price)
        }

        AddTransactionHint.QUANTITY -> {
            stringResource(Res.string.hint_quantity)
        }

        AddTransactionHint.AMOUNT -> {
            stringResource(Res.string.hint_amount)
        }

        AddTransactionHint.OVER_SELL -> {
            stringResource(
                Res.string.hint_over_sell,
                uiState.selectedHolding?.quantity?.formatShares() ?: "0",
            )
        }

        AddTransactionHint.FEE_NEGATIVE_BUY -> {
            stringResource(Res.string.hint_fee_buy)
        }

        AddTransactionHint.FEE_NEGATIVE_SELL -> {
            stringResource(Res.string.hint_fee_sell)
        }
    }

@Composable
private fun AssetPickerSheet(
    uiState: AddTransactionUiState,
    onDismiss: () -> Unit,
    onIntent: (AddTransactionIntent) -> Unit,
) {
    var pendingSelection by remember { mutableStateOf<AssetPickerSelection?>(null) }
    val searchState =
        rememberTextFieldStateWithCallback(
            initialText = "",
            onTextChanged = { onIntent(AddTransactionIntent.SearchQueryChanged(it)) },
        )
    val isBuy = uiState.type == TransactionType.BUY

    GainfulAdaptiveSheet(
        onDismissRequest = {
            val selection = pendingSelection
            if (selection != null) {
                pendingSelection = null
                when (selection) {
                    is AssetPickerSelection.AssetSelection -> {
                        onIntent(AddTransactionIntent.SelectAsset(selection.asset))
                    }

                    is AssetPickerSelection.HoldingSelection -> {
                        onIntent(AddTransactionIntent.SelectAssetFromHolding(selection.holding))
                    }
                }
            } else {
                onDismiss()
            }
        },
        dismissRequested = pendingSelection != null,
        header = {
            Column {
                Text(
                    text =
                        stringResource(
                            if (isBuy) Res.string.search_asset_title else Res.string.search_holding_title,
                        ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        stringResource(
                            if (isBuy) Res.string.search_asset_subtitle else Res.string.search_holding_subtitle,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        AssetSearchField(
            state = searchState,
            placeholder =
                stringResource(
                    if (isBuy) Res.string.search_stock_placeholder else Res.string.search_holding_placeholder,
                ),
            onClear = { searchState.clearText() },
        )
        Spacer(modifier = Modifier.height(12.dp))
        AssetPickerResults(
            uiState = uiState,
            onSelect = { pendingSelection = it },
        )
    }
}

@Composable
private fun AssetSearchField(
    state: TextFieldState,
    placeholder: String,
    onClear: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    1.dp,
                    if (focused) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    MaterialTheme.shapes.medium,
                ).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GainfulTextField(
            state = state,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = placeholder }
                    .onFocusChanged { focused = it.isFocused },
            placeholder = placeholder,
            textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = KeyboardActionHandler { focusManager.clearFocus() },
        )
        if (state.text.isNotBlank()) {
            GainfulPlainTooltip(text = stringResource(Res.string.clear_search)) {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .gainfulClickable(shape = CircleShape, onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(DsRes.drawable.ic_close),
                            contentDescription = stringResource(Res.string.clear_search),
                            modifier = Modifier.size(11.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetPickerResults(
    uiState: AddTransactionUiState,
    onSelect: (AssetPickerSelection) -> Unit,
) {
    val query = uiState.searchQuery
    val isBuy = uiState.type == TransactionType.BUY
    val rows =
        remember(uiState.holdings, uiState.suggestions, query, isBuy) {
            when {
                isBuy && query.isBlank() -> {
                    uiState.holdings
                        .sortedByDescending { it.quantity }
                        .map { it.toPickerRow() }
                }

                isBuy -> {
                    uiState.suggestions.map { asset ->
                        AssetPickerRow(
                            name = asset.name,
                            code = asset.code,
                            pinYin = asset.pinYin,
                            typeName = asset.typeName.takeIf { it.isNotBlank() },
                            holdingQuantity =
                                uiState.holdings
                                    .firstOrNull { asset.matchesHolding(it) }?.quantity,
                            selection = AssetPickerSelection.AssetSelection(asset),
                        )
                    }
                }

                else -> {
                    uiState.holdings
                        .filter { it.matchesQuery(query) }
                        .sortedByDescending { it.quantity }
                        .map { it.toPickerRow() }
                }
            }
        }

    if (rows.isEmpty()) {
        AssetPickerEmpty(uiState = uiState)
        return
    }

    Column {
        if (isBuy && query.isBlank()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.existing_holdings),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(Res.string.holdings_count_format, rows.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        rows.forEachIndexed { index, row ->
            AssetPickerRowItem(
                row = row,
                showDivider = index != rows.lastIndex,
                onClick = { onSelect(row.selection) },
            )
        }
    }
}

@Composable
private fun AssetPickerEmpty(uiState: AddTransactionUiState) {
    val isBuy = uiState.type == TransactionType.BUY
    val query = uiState.searchQuery

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            query.isBlank() && isBuy -> {
                Text(
                    text = stringResource(Res.string.search_prompt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            query.isBlank() -> {
                Text(
                    text = stringResource(Res.string.no_holdings_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            else -> {
                Text(
                    text = stringResource(Res.string.no_match_stock),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text =
                        stringResource(
                            if (isBuy) Res.string.search_no_result_hint else Res.string.search_no_result_holding_hint,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AssetPickerRowItem(
    row: AssetPickerRow,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .gainfulClickable(shape = RectangleShape, onClick = onClick)
                    .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val holdingQuantity = row.holdingQuantity
                    if (holdingQuantity != null && holdingQuantity > 0) {
                        HoldingPill(quantity = holdingQuantity)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (row.typeName != null) "${row.typeName} · ${row.code}" else row.code,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = row.pinYin.ifBlank { row.code },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        if (showDivider) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }
    }
}

private fun HoldingDisplay.toPickerRow(): AssetPickerRow =
    AssetPickerRow(
        name = name,
        code = code,
        pinYin = pinYin,
        typeName = null,
        holdingQuantity = quantity,
        selection = AssetPickerSelection.HoldingSelection(this),
    )

private fun HoldingDisplay.matchesQuery(query: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return true
    return name.contains(trimmed, ignoreCase = true) ||
        code.contains(trimmed, ignoreCase = true) ||
        pinYin.contains(trimmed, ignoreCase = true)
}

private fun Double.formatAmount(): String = (if (this < 0) "-" else "") + abs(this).formatLocalized()

private sealed interface AssetPickerSelection {
    data class AssetSelection(val asset: Asset) : AssetPickerSelection

    data class HoldingSelection(val holding: HoldingDisplay) : AssetPickerSelection
}

private data class AssetPickerRow(
    val name: String,
    val code: String,
    val pinYin: String,
    val typeName: String?,
    val holdingQuantity: Double?,
    val selection: AssetPickerSelection,
)
