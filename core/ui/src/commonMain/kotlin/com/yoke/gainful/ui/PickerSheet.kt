package com.yoke.gainful.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import gainful.core.designsystem.generated.resources.ic_calendar
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.cancel
import gainful.core.ui.generated.resources.date_label
import gainful.core.ui.generated.resources.day_before_yesterday
import gainful.core.ui.generated.resources.month_1
import gainful.core.ui.generated.resources.month_10
import gainful.core.ui.generated.resources.month_11
import gainful.core.ui.generated.resources.month_12
import gainful.core.ui.generated.resources.month_2
import gainful.core.ui.generated.resources.month_3
import gainful.core.ui.generated.resources.month_4
import gainful.core.ui.generated.resources.month_5
import gainful.core.ui.generated.resources.month_6
import gainful.core.ui.generated.resources.month_7
import gainful.core.ui.generated.resources.month_8
import gainful.core.ui.generated.resources.month_9
import gainful.core.ui.generated.resources.month_day_format
import gainful.core.ui.generated.resources.time_label
import gainful.core.ui.generated.resources.today
import gainful.core.ui.generated.resources.weekday_friday
import gainful.core.ui.generated.resources.weekday_monday
import gainful.core.ui.generated.resources.weekday_saturday
import gainful.core.ui.generated.resources.weekday_short_format
import gainful.core.ui.generated.resources.weekday_sunday
import gainful.core.ui.generated.resources.weekday_thursday
import gainful.core.ui.generated.resources.weekday_tuesday
import gainful.core.ui.generated.resources.weekday_wednesday
import gainful.core.ui.generated.resources.yesterday
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes

internal enum class PickerMode {
    DateTime,
    DateOnly,
    TimeOnly,
}

internal enum class PickerPanel {
    Date,
    Time,
    Month,
}

private val PickerResizeEasing = CubicBezierEasing(0.22f, 0.85f, 0.24f, 1f)

/**
 * Shared bottom-sheet shell for the date + time, date-only and time-only pickers.
 *
 * The selected value is always visible above the editable panel. The sheet owns the draft state so
 * cancelling discards changes, while confirming reports the value through the callback that matches
 * [mode].
 */
@Composable
internal fun PickerSheet(
    mode: PickerMode,
    title: String,
    subtitle: String?,
    initialDate: LocalDate,
    initialHour: Int,
    initialMinute: Int,
    selectableToTodayOnly: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirmDate: (LocalDate) -> Unit = {},
    onConfirmTime: (Int, Int) -> Unit = { _, _ -> },
    onConfirmDateTime: (LocalDate, Int, Int) -> Unit = { _, _, _ -> },
) {
    val zone = TimeZone.currentSystemDefault()
    val today = Clock.System.now().toLocalDateTime(zone).date
    val safeInitialDate = if (selectableToTodayOnly && initialDate > today) today else initialDate

    var selectedDate by remember { mutableStateOf(safeInitialDate) }
    var selectedHour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var selectedMinute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var panel by remember { mutableStateOf(if (mode == PickerMode.TimeOnly) PickerPanel.Time else PickerPanel.Date) }
    var calendarYear by remember { mutableIntStateOf(safeInitialDate.year) }
    var calendarMonth by remember { mutableIntStateOf(safeInitialDate.month.number - 1) }

    val monthNames =
        listOf(
            stringResource(Res.string.month_1),
            stringResource(Res.string.month_2),
            stringResource(Res.string.month_3),
            stringResource(Res.string.month_4),
            stringResource(Res.string.month_5),
            stringResource(Res.string.month_6),
            stringResource(Res.string.month_7),
            stringResource(Res.string.month_8),
            stringResource(Res.string.month_9),
            stringResource(Res.string.month_10),
            stringResource(Res.string.month_11),
            stringResource(Res.string.month_12),
        )
    val weekdays =
        listOf(
            stringResource(Res.string.weekday_monday),
            stringResource(Res.string.weekday_tuesday),
            stringResource(Res.string.weekday_wednesday),
            stringResource(Res.string.weekday_thursday),
            stringResource(Res.string.weekday_friday),
            stringResource(Res.string.weekday_saturday),
            stringResource(Res.string.weekday_sunday),
        )

    fun canOpenMonth(year: Int, month: Int): Boolean =
        !selectableToTodayOnly ||
            year < today.year ||
            (year == today.year && month <= today.month.number - 1)

    fun changeMonth(delta: Int): Boolean {
        val nextMonth = calendarMonth + delta
        val nextYear =
            calendarYear +
                if (nextMonth < 0) {
                    -1
                } else if (nextMonth > 11) {
                    1
                } else {
                    0
                }
        val normalizedMonth = (nextMonth + 12) % 12
        if (nextYear < 1 || !canOpenMonth(nextYear, normalizedMonth)) return false
        calendarYear = nextYear
        calendarMonth = normalizedMonth
        return true
    }

    fun setCalendarYear(year: Int) {
        calendarYear = year
        if (selectableToTodayOnly && year == today.year && calendarMonth > today.month.number - 1) {
            calendarMonth = today.month.number - 1
        }
    }

    fun selectDate(date: LocalDate) {
        val next = if (selectableToTodayOnly && date > today) today else date
        selectedDate = next
        calendarYear = next.year
        calendarMonth = next.month.number - 1
    }

    var pendingConfirm by remember { mutableStateOf(false) }
    var dismissRequested by remember { mutableStateOf(false) }
    // Snapshot the draft when confirm is pressed: the sheet keeps sliding out for ~300ms and the
    // panel stays on screen, so stray touches during that window must not change the reported value.
    var confirmedDate by remember { mutableStateOf(safeInitialDate) }
    var confirmedHour by remember { mutableIntStateOf(selectedHour) }
    var confirmedMinute by remember { mutableIntStateOf(selectedMinute) }

    fun confirmSelection() {
        when (mode) {
            PickerMode.DateTime -> onConfirmDateTime(confirmedDate, confirmedHour, confirmedMinute)
            PickerMode.DateOnly -> onConfirmDate(confirmedDate)
            PickerMode.TimeOnly -> onConfirmTime(confirmedHour, confirmedMinute)
        }
    }

    fun requestDismiss(confirm: Boolean) {
        if (dismissRequested) return
        pendingConfirm = confirm
        if (confirm) {
            confirmedDate = selectedDate
            confirmedHour = selectedHour
            confirmedMinute = selectedMinute
        }
        dismissRequested = true
    }

    GainfulBottomSheet(
        onDismissRequest = {
            if (pendingConfirm) {
                pendingConfirm = false
                confirmSelection()
            }
            onDismiss()
        },
        dismissRequested = dismissRequested,
        header = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        footer = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (dismissRequested) Modifier.blockPointerInput() else Modifier),
            ) {
                AnimatedVisibility(
                    visible = panel != PickerPanel.Month,
                    enter = expandVertically(tween(260)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(220)) + fadeOut(tween(140)),
                ) {
                    PickerFooter(
                        confirmLabel = confirmLabel,
                        onCancel = { requestDismiss(false) },
                        onConfirm = { requestDismiss(true) },
                    )
                }
            }
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (dismissRequested) Modifier.blockPointerInput() else Modifier),
        ) {
            when (mode) {
                PickerMode.DateTime -> {
                    DateTimeSummary(
                        selectedDate = selectedDate,
                        selectedHour = selectedHour,
                        selectedMinute = selectedMinute,
                        activePanel = panel,
                        today = today,
                        weekdays = weekdays,
                        onSelectPanel = { panel = it },
                    )
                }

                PickerMode.DateOnly -> {
                    DateOnlySummary(
                        selectedDate = selectedDate,
                        today = today,
                        weekdays = weekdays,
                    )
                }

                PickerMode.TimeOnly -> {
                    TimeOnlySummary(
                        hour = selectedHour,
                        minute = selectedMinute,
                    )
                }
            }

            Spacer(modifier = Modifier.height(13.dp))

            AnimatedContent(
                targetState = panel,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    (
                        fadeIn(tween(220)) +
                            slideInVertically(tween(240)) { if (forward) it / 40 else -it / 40 }
                    ) togetherWith (
                        fadeOut(tween(160)) +
                            slideOutVertically(tween(200)) { if (forward) -it / 40 else it / 40 }
                    ) using
                        SizeTransform(
                            clip = false,
                            sizeAnimationSpec = { _, _ -> tween(340, easing = PickerResizeEasing) },
                        )
                },
                contentAlignment = Alignment.TopCenter,
                label = "picker-panel",
            ) { target ->
                when (target) {
                    PickerPanel.Date -> {
                        DatePickerPanel(
                            today = today,
                            selectedDate = selectedDate,
                            calendarYear = calendarYear,
                            calendarMonth = calendarMonth,
                            monthNames = monthNames,
                            weekdays = weekdays,
                            selectableToTodayOnly = selectableToTodayOnly,
                            onSelectDate = { selectDate(it) },
                            onPrevMonth = { changeMonth(-1) },
                            onNextMonth = { changeMonth(1) },
                            onOpenMonth = { panel = PickerPanel.Month },
                        )
                    }

                    PickerPanel.Time -> {
                        TimePickerPanel(
                            hour = selectedHour,
                            minute = selectedMinute,
                            onHourChanged = { selectedHour = it },
                            onMinuteChanged = { selectedMinute = it },
                        )
                    }

                    PickerPanel.Month -> {
                        MonthPickerPanel(
                            year = calendarYear,
                            selectedMonth = calendarMonth,
                            today = today,
                            monthNames = monthNames,
                            selectableToTodayOnly = selectableToTodayOnly,
                            onPrevYear = {
                                if (calendarYear > 1) setCalendarYear(calendarYear - 1)
                            },
                            onNextYear = {
                                if (!selectableToTodayOnly || calendarYear < today.year) {
                                    setCalendarYear(calendarYear + 1)
                                }
                            },
                            onSelectMonth = { month ->
                                if (canOpenMonth(calendarYear, month)) {
                                    calendarMonth = month
                                    panel = PickerPanel.Date
                                }
                            },
                            onBack = { panel = PickerPanel.Date },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerFooter(
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(13.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryButton(
                label = stringResource(Res.string.cancel),
                modifier = Modifier.weight(0.56f),
                height = 48.dp,
                onClick = onCancel,
            )
            PrimaryButton(
                label = confirmLabel,
                modifier = Modifier.weight(1f),
                height = 48.dp,
                onClick = onConfirm,
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun DateTimeSummary(
    selectedDate: LocalDate,
    selectedHour: Int,
    selectedMinute: Int,
    activePanel: PickerPanel,
    today: LocalDate,
    weekdays: List<String>,
    onSelectPanel: (PickerPanel) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
    ) {
        SummaryCell(
            label = stringResource(Res.string.date_label),
            value = stringResource(Res.string.month_day_format, selectedDate.month.number, selectedDate.day),
            meta = dateMeta(selectedDate, today, weekdays),
            active = activePanel != PickerPanel.Time,
            modifier = Modifier.weight(1f),
            onClick = { onSelectPanel(PickerPanel.Date) },
        )
        Box(
            modifier =
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        SummaryCell(
            label = stringResource(Res.string.time_label),
            value = "${selectedHour.pad2()}:${selectedMinute.pad2()}",
            meta = null,
            active = activePanel == PickerPanel.Time,
            modifier = Modifier.weight(1f),
            onClick = { onSelectPanel(PickerPanel.Time) },
        )
    }
}

@Composable
private fun SummaryCell(
    label: String,
    value: String,
    meta: String?,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable(onClick = onClick),
    ) {
        if (active) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.105f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.035f),
                                ),
                            ),
                        ),
            )
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(9.dp),
                    tint =
                        if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                color =
                    if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
            )
            if (meta != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        if (active) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp)
                        .height(2.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                        ),
            )
        }
    }
}

@Composable
private fun DateOnlySummary(
    selectedDate: LocalDate,
    today: LocalDate,
    weekdays: List<String>,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
                        ),
                    ),
                ).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f), MaterialTheme.shapes.medium),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_calendar),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = stringResource(Res.string.month_day_format, selectedDate.month.number, selectedDate.day),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = dateMeta(selectedDate, today, weekdays),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TimeOnlySummary(
    hour: Int,
    minute: Int,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${hour.pad2()}:${minute.pad2()}",
            style = MaterialTheme.typography.displaySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun dateMeta(
    date: LocalDate,
    today: LocalDate,
    weekdays: List<String>,
): String {
    val weekday = stringResource(Res.string.weekday_short_format, weekdays[date.dayOfWeek.ordinal])
    val relative =
        when (date) {
            today -> stringResource(Res.string.today)
            today.plus(-1, DateTimeUnit.DAY) -> stringResource(Res.string.yesterday)
            today.plus(-2, DateTimeUnit.DAY) -> stringResource(Res.string.day_before_yesterday)
            else -> null
        }
    return buildString {
        append(date.year)
        append(" · ")
        append(weekday)
        if (relative != null) {
            append(" · ")
            append(relative)
        }
    }
}

@Composable
internal fun PickerQuickChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .height(26.dp)
                .clip(MaterialTheme.shapes.small)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                )
                .border(
                    width = 1.dp,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    shape = MaterialTheme.shapes.small,
                ).clickable(enabled = enabled, onClick = onClick)
                .semantics { this.selected = selected }
                .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color =
                when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            maxLines = 1,
        )
    }
}

@Composable
internal fun PickerNavButton(
    icon: Painter,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(13.dp),
            tint =
                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (enabled) 1f else 0.26f,
                ),
        )
    }
}

@Composable
internal fun PickerSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun PickerHintDot() {
    Box(
        modifier =
            Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)),
    )
}

/**
 * Swallows all pointer events while the sheet is playing its exit animation, so taps that land on
 * the moving panel cannot mutate the draft or trigger a second dismiss.
 */
private fun Modifier.blockPointerInput(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            }
        }
    }
