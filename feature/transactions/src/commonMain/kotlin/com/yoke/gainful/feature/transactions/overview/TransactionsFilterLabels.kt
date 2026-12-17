package com.yoke.gainful.feature.transactions.overview

import androidx.compose.runtime.Composable
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.displayLabel
import gainful.feature.transactions.generated.resources.Res
import gainful.feature.transactions.generated.resources.all
import gainful.feature.transactions.generated.resources.filter_custom
import gainful.feature.transactions.generated.resources.filter_custom_range
import gainful.feature.transactions.generated.resources.filter_last_month
import gainful.feature.transactions.generated.resources.filter_last_three_months
import gainful.feature.transactions.generated.resources.filter_last_year
import gainful.feature.transactions.generated.resources.filter_range_between
import gainful.feature.transactions.generated.resources.filter_range_from
import gainful.feature.transactions.generated.resources.filter_range_until
import gainful.feature.transactions.generated.resources.filter_unlimited
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionType?.filterLabel(): String = this?.displayLabel() ?: stringResource(Res.string.all)

@Composable
internal fun TransactionDatePreset.displayLabel(): String =
    when (this) {
        TransactionDatePreset.ALL -> stringResource(Res.string.filter_unlimited)
        TransactionDatePreset.LAST_MONTH -> stringResource(Res.string.filter_last_month)
        TransactionDatePreset.LAST_THREE_MONTHS -> stringResource(Res.string.filter_last_three_months)
        TransactionDatePreset.LAST_YEAR -> stringResource(Res.string.filter_last_year)
        TransactionDatePreset.CUSTOM -> stringResource(Res.string.filter_custom)
    }

@Composable
internal fun TransactionFilter.dateFilterLabel(): String {
    if (datePreset != TransactionDatePreset.CUSTOM) return datePreset.displayLabel()
    val start = customStartDate
    val end = customEndDate
    return when {
        start != null && end != null -> {
            stringResource(Res.string.filter_range_between, start.toString(), end.toString())
        }

        start != null -> {
            stringResource(Res.string.filter_range_from, start.toString())
        }

        end != null -> {
            stringResource(Res.string.filter_range_until, end.toString())
        }

        else -> {
            stringResource(Res.string.filter_custom_range)
        }
    }
}
