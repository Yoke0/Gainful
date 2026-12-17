@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.runtime.Composable
import com.yoke.gainful.common.extensions.formatLocalizedDateTime
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.feature.settings.model.DuplicateSource
import com.yoke.gainful.ui.LocalCurrentTimeZone
import gainful.core.ui.generated.resources.month_day_format
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_dup_existing
import gainful.feature.settings.generated.resources.import_dup_in_file
import gainful.feature.settings.generated.resources.import_reason_bad_amount
import gainful.feature.settings.generated.resources.import_reason_bad_date
import gainful.feature.settings.generated.resources.import_reason_bad_price
import gainful.feature.settings.generated.resources.import_reason_bad_quantity
import gainful.feature.settings.generated.resources.import_reason_blank_code
import gainful.feature.settings.generated.resources.import_reason_column_count
import gainful.feature.settings.generated.resources.import_reason_unknown_type
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Instant
import gainful.core.ui.generated.resources.Res as UiRes

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) {
        "${(kb * 10).roundToInt() / 10.0} KB"
    } else {
        val mb = kb / 1024.0
        "${(mb * 10).roundToInt() / 10.0} MB"
    }
}

fun formatTradeDate(
    epochMillis: Long,
    timeZone: TimeZone,
): String =
    if (epochMillis <= 0L) {
        "—"
    } else {
        // The prototype keeps minute precision: "2026-12-05 09:30".
        epochMillis.formatLocalizedDateTime(timeZone).take(16)
    }

@Composable
fun lastImportTime(epochMillis: Long): String {
    val dateTime =
        Instant
            .fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(LocalCurrentTimeZone.current)
    val monthDay = stringResource(UiRes.string.month_day_format, dateTime.month.number, dateTime.day)
    return "$monthDay ${dateTime.hour.pad2()}:${dateTime.minute.pad2()}"
}

@Composable
fun importReasonText(reason: String?): String =
    when (reason) {
        "bad_date" -> stringResource(Res.string.import_reason_bad_date)
        "bad_quantity" -> stringResource(Res.string.import_reason_bad_quantity)
        "bad_price" -> stringResource(Res.string.import_reason_bad_price)
        "bad_amount" -> stringResource(Res.string.import_reason_bad_amount)
        "blank_code" -> stringResource(Res.string.import_reason_blank_code)
        "unknown_type" -> stringResource(Res.string.import_reason_unknown_type)
        "column_count" -> stringResource(Res.string.import_reason_column_count)
        else -> reason.orEmpty()
    }

@Composable
fun importDuplicateSourceText(source: DuplicateSource): String =
    when (source) {
        DuplicateSource.Existing -> stringResource(Res.string.import_dup_existing)
        is DuplicateSource.InFile -> stringResource(Res.string.import_dup_in_file, source.rowIndex + 2)
    }
