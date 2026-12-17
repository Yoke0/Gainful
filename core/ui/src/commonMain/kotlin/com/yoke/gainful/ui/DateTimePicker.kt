package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalizedDateTime
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.ic_calendar
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.date_format
import gainful.core.ui.generated.resources.day_before_yesterday
import gainful.core.ui.generated.resources.picker_confirm
import gainful.core.ui.generated.resources.select_datetime
import gainful.core.ui.generated.resources.today
import gainful.core.ui.generated.resources.yesterday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun DateTimePickerField(
    label: String,
    dateTimeMillis: Long?,
    time: TimeSnapshot,
    onClick: () -> Unit,
) {
    val zone = time.timeZone
    val today = time.today
    val dateTime =
        dateTimeMillis?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(zone)
        }
    val hasValue = dateTime != null
    val relativeLabel =
        when (dateTime?.date) {
            today -> stringResource(Res.string.today)
            today.plus(-1, DateTimeUnit.DAY) -> stringResource(Res.string.yesterday)
            today.plus(-2, DateTimeUnit.DAY) -> stringResource(Res.string.day_before_yesterday)
            else -> null
        }
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_calendar),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (dateTime != null) {
                Text(
                    text =
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = onSurface, fontFamily = FontFamily.Monospace)) {
                                append(
                                    stringResource(
                                        Res.string.date_format,
                                        dateTime.date.year,
                                        dateTime.date.month.number,
                                        dateTime.date.day,
                                    ),
                                )
                            }
                            withStyle(SpanStyle(color = onSurfaceVariant)) {
                                append(" · ")
                            }
                            withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)) {
                                append("${dateTime.hour.pad2()}:${dateTime.minute.pad2()}")
                            }
                        },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (relativeLabel != null) {
                    RelativeDatePill(relativeLabel)
                    Spacer(modifier = Modifier.width(6.dp))
                }
            } else {
                Text(
                    text = stringResource(Res.string.select_datetime),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_down),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DateTimePickerDialog(
    initialSelectedDateTimeMillis: Long? = null,
    time: TimeSnapshot,
    nowMillis: Long,
    onDateTimeSelected: (dateTimeMillis: Long) -> Unit,
    onDismiss: () -> Unit,
    selectableToTodayOnly: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    confirmLabel: String? = null,
) {
    val zone = time.timeZone
    val now = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone)
    val initialDateTime =
        initialSelectedDateTimeMillis?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(zone)
        } ?: now

    PickerSheet(
        mode = PickerMode.DateTime,
        title = title ?: stringResource(Res.string.select_datetime),
        subtitle = subtitle,
        initialDate = initialDateTime.date,
        initialHour = initialDateTime.hour,
        initialMinute = initialDateTime.minute,
        selectableToTodayOnly = selectableToTodayOnly,
        confirmLabel = confirmLabel ?: stringResource(Res.string.picker_confirm),
        time = time,
        nowMillis = nowMillis,
        onDismiss = onDismiss,
        onConfirmDateTime = { date, hour, minute ->
            onDateTimeSelected(
                LocalDateTime(date, LocalTime(hour, minute)).toInstant(zone).toEpochMilliseconds(),
            )
        },
    )
}

@Preview
@Composable
fun DateTimePickerPreview() {
    var showDialog by remember { mutableStateOf(false) }
    val time = TimeSnapshot(today = LocalDate(2026, 12, 17), timeZone = TimeZone.of("Asia/Shanghai"))
    val nowMillis = LocalDateTime(2026, 12, 17, 10, 0).toInstant(time.timeZone).toEpochMilliseconds()
    var dateTimeMillis by remember { mutableLongStateOf(nowMillis) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(20.dp),
        ) {
            DateTimePickerField(
                label = "Date & Time",
                dateTimeMillis = dateTimeMillis,
                time = time,
                onClick = { showDialog = true },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Selected: ${dateTimeMillis.formatLocalizedDateTime(time.timeZone)}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (showDialog) {
            DateTimePickerDialog(
                initialSelectedDateTimeMillis = dateTimeMillis,
                time = time,
                nowMillis = nowMillis,
                onDateTimeSelected = {
                    dateTimeMillis = it
                    showDialog = false
                },
                onDismiss = { showDialog = false },
            )
        }
    }
}
