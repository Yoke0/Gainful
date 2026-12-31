package com.yoke.gainful.common.extensions

import kotlin.js.ExperimentalWasmJsInterop

actual fun Double.formatLocalized(decimals: Int): String =
    formatWithIntl(value = this, decimals = decimals, compact = false)

actual fun Double.formatCompact(decimals: Int): String =
    formatWithIntl(value = this, decimals = decimals, compact = true)

@OptIn(ExperimentalWasmJsInterop::class)
private fun formatWithIntl(value: Double, decimals: Int, compact: Boolean): String =
    js(
        "new Intl.NumberFormat(undefined, { minimumFractionDigits: decimals, " +
            "maximumFractionDigits: decimals, notation: compact ? 'compact' : 'standard' " +
            "}).format(value)",
    )
