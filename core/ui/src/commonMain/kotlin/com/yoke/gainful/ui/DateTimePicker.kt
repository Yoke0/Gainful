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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalizedDateTime
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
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
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
fun DateTimePickerField(
    label: String,
    dateTimeMillis: Long?,
    onClick: () -> Unit,
) {
    val zone = TimeZone.currentSystemDefault()
    val today = Clock.System.now().toLocalDateTime(zone).date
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

    Column {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Surface)
                    .border(1.dp, Border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_calendar),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = TextMuted,
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (dateTime != null) {
                Text(
                    text =
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = TextPrimary, fontFamily = FontFamily.Monospace)) {
                                append(
                                    stringResource(
                                        Res.string.date_format,
                                        dateTime.date.year,
                                        dateTime.date.month.number,
                                        dateTime.date.day,
                                    ),
                                )
                            }
                            withStyle(SpanStyle(color = TextMuted)) {
                                append(" · ")
                            }
                            withStyle(SpanStyle(color = Gold, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)) {
                                append("${dateTime.hour.pad2()}:${dateTime.minute.pad2()}")
                            }
                        },
                    fontSize = 15.sp,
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
                    fontSize = 15.sp,
                    color = TextMuted,
                    modifier = Modifier.weight(1f),
                )
            }
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_down),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = TextMuted,
            )
        }
    }
}

@Composable
fun DateTimePickerDialog(
    initialSelectedDateTimeMillis: Long? = null,
    onDateTimeSelected: (dateTimeMillis: Long) -> Unit,
    onDismiss: () -> Unit,
    selectableToTodayOnly: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    confirmLabel: String? = null,
) {
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now().toLocalDateTime(zone)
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
    var dateTimeMillis by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(20.dp),
        ) {
            DateTimePickerField(
                label = "Date & Time",
                dateTimeMillis = dateTimeMillis,
                onClick = { showDialog = true },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Selected: ${dateTimeMillis.formatLocalizedDateTime()}",
                fontSize = 15.sp,
                color = TextSecondary,
            )
        }

        if (showDialog) {
            DateTimePickerDialog(
                initialSelectedDateTimeMillis = dateTimeMillis,
                onDateTimeSelected = {
                    dateTimeMillis = it
                    showDialog = false
                },
                onDismiss = { showDialog = false },
            )
        }
    }
}
