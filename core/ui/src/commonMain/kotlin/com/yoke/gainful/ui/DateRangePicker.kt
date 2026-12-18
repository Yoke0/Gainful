package com.yoke.gainful.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.ic_calendar
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.date_format
import gainful.core.ui.generated.resources.date_range_between
import gainful.core.ui.generated.resources.date_range_days
import gainful.core.ui.generated.resources.date_range_end
import gainful.core.ui.generated.resources.date_range_from
import gainful.core.ui.generated.resources.date_range_inclusive
import gainful.core.ui.generated.resources.date_range_last_30_days
import gainful.core.ui.generated.resources.date_range_last_7_days
import gainful.core.ui.generated.resources.date_range_last_month
import gainful.core.ui.generated.resources.date_range_start
import gainful.core.ui.generated.resources.date_range_this_month
import gainful.core.ui.generated.resources.date_range_until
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
import gainful.core.ui.generated.resources.next_month
import gainful.core.ui.generated.resources.picker_confirm
import gainful.core.ui.generated.resources.previous_month
import gainful.core.ui.generated.resources.quick
import gainful.core.ui.generated.resources.select_date_range
import gainful.core.ui.generated.resources.today
import gainful.core.ui.generated.resources.weekday_friday
import gainful.core.ui.generated.resources.weekday_monday
import gainful.core.ui.generated.resources.weekday_saturday
import gainful.core.ui.generated.resources.weekday_short_format
import gainful.core.ui.generated.resources.weekday_sunday
import gainful.core.ui.generated.resources.weekday_thursday
import gainful.core.ui.generated.resources.weekday_tuesday
import gainful.core.ui.generated.resources.weekday_wednesday
import gainful.core.ui.generated.resources.year_month_format
import gainful.core.ui.generated.resources.yesterday
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Clock
import gainful.core.designsystem.generated.resources.Res as DsRes

private val RangeCalendarAreaHeight = 188.dp
private val RangeCalendarPagerHeight = 188.dp
private val RangeCalendarEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

private enum class DateRangePanel {
    Date,
    Month,
}

private data class DateRangePresetOption(
    val preset: DateRangePreset,
    val label: String,
    val range: DateRange,
)

@Composable
fun DateRangePickerField(
    label: String,
    startDate: LocalDate?,
    endDate: LocalDate?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    val normalizedRange =
        if (startDate != null && endDate != null) {
            if (startDate <= endDate) DateRange(startDate, endDate) else DateRange(endDate, startDate)
        } else {
            null
        }
    val displayText = dateRangeDisplayText(startDate, endDate)
    val hasRange = startDate != null || endDate != null

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (normalizedRange != null) {
                Text(
                    text = stringResource(Res.string.date_range_days, normalizedRange.daysInclusive),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_calendar),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = displayText,
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                color =
                    if (hasRange) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_down),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DateRangePickerSheet(
    initialStartDate: LocalDate? = null,
    initialEndDate: LocalDate? = null,
    onRangeSelected: (start: LocalDate, end: LocalDate) -> Unit,
    onDismiss: () -> Unit,
    selectableToTodayOnly: Boolean = true,
    title: String? = null,
    subtitle: String? = null,
    confirmLabel: String? = null,
) {
    val zone = TimeZone.currentSystemDefault()
    val today = Clock.System.now().toLocalDateTime(zone).date
    val initialRange =
        remember(initialStartDate, initialEndDate, today, selectableToTodayOnly) {
            normalizeDateRange(initialStartDate, initialEndDate, today, selectableToTodayOnly)
        }
    var selectedStart by remember { mutableStateOf(initialRange.start) }
    var selectedEnd by remember { mutableStateOf(initialRange.end) }
    var activeEndpoint by remember { mutableStateOf(DateRangeEndpoint.START) }
    var calendarYear by remember { mutableIntStateOf(initialRange.start.year) }
    var calendarMonth by remember { mutableIntStateOf(initialRange.start.month.number - 1) }
    var panel by remember { mutableStateOf(DateRangePanel.Date) }
    var pendingConfirm by remember { mutableStateOf(false) }
    var dismissRequested by remember { mutableStateOf(false) }
    var confirmedStart by remember { mutableStateOf(selectedStart) }
    var confirmedEnd by remember { mutableStateOf(selectedEnd) }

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
    val presetOptions =
        listOf(
            DateRangePresetOption(
                preset = DateRangePreset.LAST_7_DAYS,
                label = stringResource(Res.string.date_range_last_7_days),
                range = DateRangePreset.LAST_7_DAYS.range(today),
            ),
            DateRangePresetOption(
                preset = DateRangePreset.LAST_30_DAYS,
                label = stringResource(Res.string.date_range_last_30_days),
                range = DateRangePreset.LAST_30_DAYS.range(today),
            ),
            DateRangePresetOption(
                preset = DateRangePreset.THIS_MONTH,
                label = stringResource(Res.string.date_range_this_month),
                range = DateRangePreset.THIS_MONTH.range(today),
            ),
            DateRangePresetOption(
                preset = DateRangePreset.LAST_MONTH,
                label = stringResource(Res.string.date_range_last_month),
                range = DateRangePreset.LAST_MONTH.range(today),
            ),
        )

    var selectedPreset by remember { mutableStateOf(resolveDateRangePreset(initialRange, today)) }
    val canGoPrevMonth = calendarYear > 1 || calendarMonth > 0
    val canGoNextMonth =
        !selectableToTodayOnly ||
            calendarYear < today.year ||
            (calendarYear == today.year && calendarMonth < today.month.number - 1)
    val resolvedTitle = title ?: stringResource(Res.string.select_date_range)
    val resolvedSubtitle = subtitle ?: stringResource(Res.string.date_range_inclusive)
    val resolvedConfirmLabel = confirmLabel ?: stringResource(Res.string.picker_confirm)

    fun canOpenMonth(year: Int, month: Int): Boolean =
        !selectableToTodayOnly ||
            year < today.year ||
            (year == today.year && month <= today.month.number - 1)

    fun changeMonth(delta: Int): Boolean {
        val nextMonth = calendarMonth + delta
        val nextYear =
            calendarYear +
                when {
                    nextMonth < 0 -> -1
                    nextMonth > 11 -> 1
                    else -> 0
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
        val safeDate = if (selectableToTodayOnly && date > today) today else date
        val updated =
            selectDateInRange(
                selection = DateRangeSelection(selectedStart, selectedEnd, activeEndpoint),
                date = safeDate,
                today = today,
                selectableToTodayOnly = selectableToTodayOnly,
            )
        selectedStart = updated.start
        selectedEnd = updated.end
        activeEndpoint = updated.activeEndpoint
        selectedPreset = resolveDateRangePreset(updated.range, today)
        calendarYear = safeDate.year
        calendarMonth = safeDate.month.number - 1
    }

    fun activateEndpoint(endpoint: DateRangeEndpoint) {
        activeEndpoint = endpoint
        val date = if (endpoint == DateRangeEndpoint.START) selectedStart else selectedEnd
        calendarYear = date.year
        calendarMonth = date.month.number - 1
        panel = DateRangePanel.Date
    }

    fun applyPreset(option: DateRangePresetOption) {
        selectedStart = option.range.start
        selectedEnd = option.range.end
        selectedPreset = option.preset
        activeEndpoint = DateRangeEndpoint.START
        calendarYear = option.range.start.year
        calendarMonth = option.range.start.month.number - 1
    }

    fun requestDismiss(confirm: Boolean) {
        if (dismissRequested) return
        pendingConfirm = confirm
        if (confirm) {
            confirmedStart = selectedStart
            confirmedEnd = selectedEnd
        }
        dismissRequested = true
    }

    GainfulBottomSheet(
        onDismissRequest = {
            if (pendingConfirm) {
                pendingConfirm = false
                onRangeSelected(confirmedStart, confirmedEnd)
            }
            onDismiss()
        },
        dismissRequested = dismissRequested,
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = resolvedTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (resolvedSubtitle.isNotBlank()) {
                    Text(
                        text = resolvedSubtitle,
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
                PickerFooter(
                    confirmLabel = resolvedConfirmLabel,
                    onCancel = { requestDismiss(false) },
                    onConfirm = { requestDismiss(true) },
                )
            }
        },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (dismissRequested) Modifier.blockPointerInput() else Modifier),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DateRangePickerSummary(
                    startDate = selectedStart,
                    endDate = selectedEnd,
                    activeEndpoint = activeEndpoint,
                    today = today,
                    weekdays = weekdays,
                    onSelectStart = { activateEndpoint(DateRangeEndpoint.START) },
                    onSelectEnd = { activateEndpoint(DateRangeEndpoint.END) },
                )
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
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
                            )
                        },
                        contentAlignment = Alignment.TopCenter,
                        label = "date-range-panel",
                    ) { target ->
                        when (target) {
                            DateRangePanel.Date -> {
                                DateRangeCalendarPanel(
                                    today = today,
                                    selectedStart = selectedStart,
                                    selectedEnd = selectedEnd,
                                    selectableToTodayOnly = selectableToTodayOnly,
                                    calendarYear = calendarYear,
                                    calendarMonth = calendarMonth,
                                    monthNames = monthNames,
                                    weekdays = weekdays,
                                    presetOptions = presetOptions,
                                    selectedPreset = selectedPreset,
                                    canGoPrev = canGoPrevMonth,
                                    canGoNext = canGoNextMonth,
                                    onPresetClick = { applyPreset(it) },
                                    onPrevMonth = { changeMonth(-1) },
                                    onNextMonth = { changeMonth(1) },
                                    onOpenMonth = { panel = DateRangePanel.Month },
                                    onDayClick = { selectDate(it) },
                                )
                            }

                            DateRangePanel.Month -> {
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
                                            panel = DateRangePanel.Date
                                        }
                                    },
                                    onBack = { panel = DateRangePanel.Date },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateRangePickerSummary(
    startDate: LocalDate,
    endDate: LocalDate,
    activeEndpoint: DateRangeEndpoint,
    today: LocalDate,
    weekdays: List<String>,
    onSelectStart: () -> Unit,
    onSelectEnd: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        DateRangePickerSummaryCell(
            label = stringResource(Res.string.date_range_start),
            date = startDate,
            today = today,
            weekdays = weekdays,
            active = activeEndpoint == DateRangeEndpoint.START,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onClick = onSelectStart,
        )
        Box(
            modifier =
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        DateRangePickerSummaryCell(
            label = stringResource(Res.string.date_range_end),
            date = endDate,
            today = today,
            weekdays = weekdays,
            active = activeEndpoint == DateRangeEndpoint.END,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onClick = onSelectEnd,
        )
    }
}

@Composable
private fun DateRangePickerSummaryCell(
    label: String,
    date: LocalDate,
    today: LocalDate,
    weekdays: List<String>,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            modifier
                .then(
                    if (active) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(
                                    primary.copy(alpha = 0.105f),
                                    primary.copy(alpha = 0.035f),
                                ),
                            ),
                        )
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onClick)
                .semantics { selected = active },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 13.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (active) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(9.dp),
                    tint =
                        if (active) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
            Text(
                text = stringResource(Res.string.month_day_format, date.month.number, date.day),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                color =
                    if (active) {
                        primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
            )
            Text(
                text = dateRangeMeta(date, today, weekdays),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (active) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp)
                        .height(2.dp)
                        .background(primary, CircleShape),
            )
        }
    }
}

@Composable
private fun DateRangeCalendarPanel(
    today: LocalDate,
    selectedStart: LocalDate,
    selectedEnd: LocalDate,
    selectableToTodayOnly: Boolean,
    calendarYear: Int,
    calendarMonth: Int,
    monthNames: List<String>,
    weekdays: List<String>,
    presetOptions: List<DateRangePresetOption>,
    selectedPreset: DateRangePreset?,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    onPresetClick: (DateRangePresetOption) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PickerSectionLabel(stringResource(Res.string.quick))
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                presetOptions.forEach { option ->
                    PickerQuickChip(
                        label = option.label,
                        selected = option.preset == selectedPreset,
                        onClick = { onPresetClick(option) },
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PickerNavButton(
                    icon = painterResource(DsRes.drawable.ic_chevron_left),
                    contentDescription = stringResource(Res.string.previous_month),
                    enabled = canGoPrev,
                    onClick = onPrevMonth,
                )
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onOpenMonth),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.year_month_format, calendarYear, monthNames[calendarMonth]),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_chevron_down),
                        contentDescription = null,
                        modifier = Modifier.size(10.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PickerNavButton(
                    icon = painterResource(DsRes.drawable.ic_chevron_right),
                    contentDescription = stringResource(Res.string.next_month),
                    enabled = canGoNext,
                    onClick = onNextMonth,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WeekdayHeader(weekdays)
                RangeCalendarPager(
                    year = calendarYear,
                    month = calendarMonth,
                    today = today,
                    startDate = selectedStart,
                    endDate = selectedEnd,
                    selectableToTodayOnly = selectableToTodayOnly,
                    canGoPrev = canGoPrev,
                    canGoNext = canGoNext,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth,
                    onDayClick = onDayClick,
                )
            }
        }
        SwipeMonthHint()
    }
}

@Composable
private fun RangeCalendarPager(
    year: Int,
    month: Int,
    today: LocalDate,
    startDate: LocalDate,
    endDate: LocalDate,
    selectableToTodayOnly: Boolean,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    key(year, month) {
        RangeCalendarPagerContent(
            year = year,
            month = month,
            today = today,
            startDate = startDate,
            endDate = endDate,
            selectableToTodayOnly = selectableToTodayOnly,
            canGoPrev = canGoPrev,
            canGoNext = canGoNext,
            onPrevMonth = onPrevMonth,
            onNextMonth = onNextMonth,
            onDayClick = onDayClick,
        )
    }
}

@Composable
private fun RangeCalendarPagerContent(
    year: Int,
    month: Int,
    today: LocalDate,
    startDate: LocalDate,
    endDate: LocalDate,
    selectableToTodayOnly: Boolean,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val density = LocalDensity.current
    val height = RangeCalendarPagerHeight
    val heightPx = with(density) { height.toPx() }
    val threshold = heightPx * 0.16f
    val flingThreshold = with(density) { 350.dp.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val velocityTracker = remember { VelocityTracker() }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val previous = previousRangeMonth(year, month)
    val next = nextRangeMonth(year, month)

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .pointerInput(year, month, heightPx, canGoNext, canGoPrev) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            settleJob?.cancel()
                            dragging = true
                            dragOffset = offset.value
                            velocityTracker.resetTracking()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val raw = dragOffset + dragAmount
                            val resisted =
                                when {
                                    raw > 0f && !canGoPrev -> raw * 0.2f
                                    raw < 0f && !canGoNext -> raw * 0.2f
                                    else -> raw
                                }
                            dragOffset = resisted.coerceIn(-heightPx * 1.2f, heightPx * 1.2f)
                        },
                        onDragEnd = {
                            val velocity = velocityTracker.calculateVelocity().y
                            val target =
                                when {
                                    canGoNext && (dragOffset <= -threshold || velocity <= -flingThreshold) -> -heightPx
                                    canGoPrev && (dragOffset >= threshold || velocity >= flingThreshold) -> heightPx
                                    else -> 0f
                                }
                            settleJob =
                                scope.launch {
                                    offset.snapTo(dragOffset)
                                    dragging = false
                                    offset.animateTo(target, tween(260, easing = RangeCalendarEasing))
                                    when {
                                        target < 0f -> onNextMonth()
                                        target > 0f -> onPrevMonth()
                                    }
                                }
                        },
                        onDragCancel = {
                            settleJob =
                                scope.launch {
                                    offset.snapTo(dragOffset)
                                    dragging = false
                                    offset.animateTo(0f, tween(200, easing = RangeCalendarEasing))
                                }
                        },
                    )
                },
    ) {
        if (canGoPrev) {
            RangeCalendarPage(
                year = previous.first,
                month = previous.second,
                today = today,
                startDate = startDate,
                endDate = endDate,
                selectableToTodayOnly = selectableToTodayOnly,
                modifier =
                    Modifier.offset {
                        val y = if (dragging) dragOffset else offset.value
                        IntOffset(0, (-heightPx + y).roundToInt())
                    }.semantics { hideFromAccessibility() },
                onDayClick = onDayClick,
            )
        }
        RangeCalendarPage(
            year = year,
            month = month,
            today = today,
            startDate = startDate,
            endDate = endDate,
            selectableToTodayOnly = selectableToTodayOnly,
            modifier =
                Modifier.offset {
                    val y = if (dragging) dragOffset else offset.value
                    IntOffset(0, y.roundToInt())
                },
            onDayClick = onDayClick,
        )
        if (canGoNext) {
            RangeCalendarPage(
                year = next.first,
                month = next.second,
                today = today,
                startDate = startDate,
                endDate = endDate,
                selectableToTodayOnly = selectableToTodayOnly,
                modifier =
                    Modifier.offset {
                        val y = if (dragging) dragOffset else offset.value
                        IntOffset(0, (heightPx + y).roundToInt())
                    }.semantics { hideFromAccessibility() },
                onDayClick = onDayClick,
            )
        }
    }
}

@Composable
private fun RangeCalendarPage(
    year: Int,
    month: Int,
    today: LocalDate,
    startDate: LocalDate,
    endDate: LocalDate,
    selectableToTodayOnly: Boolean,
    modifier: Modifier = Modifier,
    onDayClick: (LocalDate) -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(RangeCalendarPagerHeight),
        contentAlignment = Alignment.Center,
    ) {
        RangeCalendarGrid(
            year = year,
            month = month,
            today = today,
            startDate = startDate,
            endDate = endDate,
            selectableToTodayOnly = selectableToTodayOnly,
            modifier = Modifier.fillMaxWidth(),
            onDayClick = onDayClick,
        )
    }
}

@Composable
private fun RangeCalendarGrid(
    year: Int,
    month: Int,
    today: LocalDate,
    startDate: LocalDate,
    endDate: LocalDate,
    selectableToTodayOnly: Boolean,
    modifier: Modifier = Modifier,
    onDayClick: (LocalDate) -> Unit,
) {
    val firstDayOfMonth = LocalDate(year, month + 1, 1)
    val offset = firstDayOfMonth.dayOfWeek.ordinal
    val gridStart = firstDayOfMonth.minus(offset, DateTimeUnit.DAY)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .height(RangeCalendarAreaHeight),
    ) {
        repeat(6) { row ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            ) {
                repeat(7) { column ->
                    val date = gridStart.plus(row * 7 + column, DateTimeUnit.DAY)
                    val outsideMonth = date.year != year || date.month.number != month + 1
                    val enabled = !selectableToTodayOnly || date <= today
                    RangeCalendarDay(
                        date = date,
                        today = today,
                        startDate = startDate,
                        endDate = endDate,
                        enabled = enabled,
                        outsideMonth = outsideMonth,
                        column = column,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onClick = { onDayClick(date) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RangeCalendarDay(
    date: LocalDate,
    today: LocalDate,
    startDate: LocalDate,
    endDate: LocalDate,
    enabled: Boolean,
    outsideMonth: Boolean,
    column: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isStart = date == startDate
    val isEnd = date == endDate
    val single = isStart && isEnd
    val inRange = date >= startDate && date <= endDate
    val isToday = date == today
    val dateDescription = fullDateText(date)
    val startLabel = stringResource(Res.string.date_range_start)
    val endLabel = stringResource(Res.string.date_range_end)
    val todayLabel = stringResource(Res.string.today)
    val rangeState =
        when {
            isStart && isEnd -> "$startLabel, $endLabel"
            isStart -> startLabel
            isEnd -> endLabel
            isToday -> todayLabel
            else -> null
        }
    val primary = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val bandColor = primary.copy(alpha = 0.16f)
    val textColor =
        when {
            !enabled -> onSurfaceVariant.copy(alpha = 0.25f)
            isStart || isEnd -> MaterialTheme.colorScheme.onPrimary
            isToday -> primary
            outsideMonth -> onSurfaceVariant.copy(alpha = 0.36f)
            else -> MaterialTheme.colorScheme.onSurface
        }
    val currentOnDayClick by rememberUpdatedState(onClick)
    val shape = CircleShape

    Box(
        modifier =
            modifier
                .drawBehind {
                    if (!inRange || single) return@drawBehind
                    val bandHeight = 30.dp.toPx()
                    val top = (size.height - bandHeight) / 2f
                    val center = size.width / 2f
                    val left = if (isStart) center else 0f
                    val right = if (isEnd) center else size.width
                    val roundLeft = !isStart && column == 0
                    val roundRight = !isEnd && column == 6
                    val radius = CornerRadius(bandHeight / 2f)
                    val zero = CornerRadius(0f)
                    val path =
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    rect = Rect(left, top, right, top + bandHeight),
                                    topLeft = if (roundLeft) radius else zero,
                                    topRight = if (roundRight) radius else zero,
                                    bottomRight = if (roundRight) radius else zero,
                                    bottomLeft = if (roundLeft) radius else zero,
                                ),
                            )
                        }
                    drawPath(path, bandColor)
                }.clearAndSetSemantics {
                    contentDescription = dateDescription
                    selected = inRange
                    if (rangeState != null) {
                        stateDescription = rangeState
                    }
                    if (enabled) {
                        onClick {
                            currentOnDayClick()
                            true
                        }
                    } else {
                        disabled()
                    }
                }.then(
                    if (enabled) {
                        Modifier.pointerInput(date) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val up = waitForUpOrCancellation()
                                if (up != null) {
                                    currentOnDayClick()
                                    up.consume()
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(30.dp)
                    .clip(shape)
                    .then(
                        when {
                            isStart || isEnd -> {
                                Modifier.background(primary)
                            }

                            isToday -> {
                                Modifier.border(1.dp, primary.copy(alpha = 0.48f), shape)
                            }

                            else -> {
                                Modifier
                            }
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.day.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isStart || isEnd || isToday) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = textColor,
            )
        }
    }
}

@Composable
private fun dateRangeDisplayText(
    startDate: LocalDate?,
    endDate: LocalDate?,
): String {
    if (startDate == null && endDate == null) return stringResource(Res.string.select_date_range)
    if (startDate == null) {
        return stringResource(Res.string.date_range_until, fullDateText(endDate!!))
    }
    if (endDate == null) {
        return stringResource(Res.string.date_range_from, fullDateText(startDate))
    }
    val start = if (startDate <= endDate) startDate else endDate
    val end = if (startDate <= endDate) endDate else startDate
    val startText = fullDateText(start)
    val endText =
        if (start.year == end.year) {
            stringResource(Res.string.month_day_format, end.month.number, end.day)
        } else {
            fullDateText(end)
        }
    return stringResource(Res.string.date_range_between, startText, endText)
}

@Composable
private fun fullDateText(date: LocalDate): String =
    stringResource(Res.string.date_format, date.year, date.month.number, date.day)

@Composable
private fun dateRangeMeta(
    date: LocalDate,
    today: LocalDate,
    weekdays: List<String>,
): String {
    val weekday = stringResource(Res.string.weekday_short_format, weekdays[date.dayOfWeek.ordinal])
    val relative =
        when (date) {
            today -> stringResource(Res.string.today)
            today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.yesterday)
            today.minus(2, DateTimeUnit.DAY) -> stringResource(Res.string.day_before_yesterday)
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

private fun previousRangeMonth(
    year: Int,
    month: Int,
): Pair<Int, Int> = if (month == 0) (year - 1) to 11 else year to (month - 1)

private fun nextRangeMonth(
    year: Int,
    month: Int,
): Pair<Int, Int> = if (month == 11) (year + 1) to 0 else year to (month + 1)

@Preview
@Composable
fun DateRangePickerPreview() {
    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    var start by remember { mutableStateOf(today.minus(6, DateTimeUnit.DAY)) }
    var end by remember { mutableStateOf(today) }
    var showSheet by remember { mutableStateOf(false) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(20.dp),
        ) {
            DateRangePickerField(
                label = "Date Range",
                startDate = start,
                endDate = end,
                onClick = { showSheet = true },
            )
        }
        if (showSheet) {
            DateRangePickerSheet(
                initialStartDate = start,
                initialEndDate = end,
                onRangeSelected = { newStart, newEnd ->
                    start = newStart
                    end = newEnd
                    showSheet = false
                },
                onDismiss = { showSheet = false },
            )
        }
    }
}
