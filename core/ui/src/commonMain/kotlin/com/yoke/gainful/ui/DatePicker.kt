package com.yoke.gainful.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.common.time.TimeSnapshot
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.ic_calendar
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.back_to_calendar
import gainful.core.ui.generated.resources.date_format
import gainful.core.ui.generated.resources.day_before_yesterday
import gainful.core.ui.generated.resources.future_date_unavailable
import gainful.core.ui.generated.resources.future_month_unavailable
import gainful.core.ui.generated.resources.next_month
import gainful.core.ui.generated.resources.next_year
import gainful.core.ui.generated.resources.not_selected
import gainful.core.ui.generated.resources.picker_confirm
import gainful.core.ui.generated.resources.previous_month
import gainful.core.ui.generated.resources.previous_year
import gainful.core.ui.generated.resources.quick
import gainful.core.ui.generated.resources.select_date
import gainful.core.ui.generated.resources.select_month
import gainful.core.ui.generated.resources.swipe_months
import gainful.core.ui.generated.resources.today
import gainful.core.ui.generated.resources.year_format
import gainful.core.ui.generated.resources.year_month_format
import gainful.core.ui.generated.resources.yesterday
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
import kotlin.math.roundToInt
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

private val CalendarEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val CalendarAreaHeight = 190.dp

@Composable
fun DatePickerField(
    label: String,
    dateMillis: Long?,
    time: TimeSnapshot,
    onClick: () -> Unit,
) {
    val zone = time.timeZone
    val today = time.today
    val date = dateMillis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date }
    val dateStr = date?.let { stringResource(Res.string.date_format, it.year, it.month.number, it.day) }
    val relativeLabel =
        when (date) {
            today -> stringResource(Res.string.today)
            today.plus(-1, DateTimeUnit.DAY) -> stringResource(Res.string.yesterday)
            today.plus(-2, DateTimeUnit.DAY) -> stringResource(Res.string.day_before_yesterday)
            else -> null
        }
    val displayText = dateStr ?: stringResource(Res.string.select_date)

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayText,
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (dateStr == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (relativeLabel != null) {
                RelativeDatePill(relativeLabel)
            }
            Spacer(modifier = Modifier.width(6.dp))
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
internal fun RelativeDatePill(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun CalendarDialog(
    initialSelectedDateMillis: Long? = null,
    time: TimeSnapshot,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit,
    selectableToTodayOnly: Boolean = false,
    title: String? = null,
    subtitle: String? = null,
    confirmLabel: String? = null,
) {
    val zone = time.timeZone
    val today = time.today
    val selectedDate =
        initialSelectedDateMillis?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date
        } ?: today

    PickerSheet(
        mode = PickerMode.DateOnly,
        title = title ?: stringResource(Res.string.select_date),
        subtitle = subtitle,
        initialDate = selectedDate,
        initialHour = 0,
        initialMinute = 0,
        selectableToTodayOnly = selectableToTodayOnly,
        confirmLabel = confirmLabel ?: stringResource(Res.string.picker_confirm),
        time = time,
        onDismiss = onDismiss,
        onConfirmDate = { date ->
            onDateSelected(
                LocalDateTime(date, LocalTime(0, 0)).toInstant(zone).toEpochMilliseconds(),
            )
        },
    )
}

@Composable
internal fun DatePickerPanel(
    today: LocalDate,
    selectedDate: LocalDate,
    calendarYear: Int,
    calendarMonth: Int,
    monthNames: List<String>,
    weekdays: List<String>,
    selectableToTodayOnly: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenMonth: () -> Unit,
) {
    val canGoNext =
        !selectableToTodayOnly ||
            calendarYear < today.year ||
            (calendarYear == today.year && calendarMonth < today.month.number - 1)
    val canGoPrev = calendarYear > 1 || calendarMonth > 0

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PickerSectionLabel(stringResource(Res.string.quick))
            Spacer(modifier = Modifier.width(2.dp))
            PickerQuickChip(
                label = stringResource(Res.string.today),
                selected = selectedDate == today,
                onClick = { onSelectDate(today) },
            )
            PickerQuickChip(
                label = stringResource(Res.string.yesterday),
                selected = selectedDate == today.plus(-1, DateTimeUnit.DAY),
                onClick = { onSelectDate(today.plus(-1, DateTimeUnit.DAY)) },
            )
            PickerQuickChip(
                label = stringResource(Res.string.day_before_yesterday),
                selected = selectedDate == today.plus(-2, DateTimeUnit.DAY),
                onClick = { onSelectDate(today.plus(-2, DateTimeUnit.DAY)) },
            )
            if (selectableToTodayOnly) {
                Text(
                    text = stringResource(Res.string.future_date_unavailable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(34.dp),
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
                        .fillMaxSize()
                        .clickable(onClick = onOpenMonth),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.year_month_format, calendarYear, monthNames[calendarMonth]),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(5.dp))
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

        Spacer(modifier = Modifier.height(7.dp))

        WeekdayHeader(weekdays = weekdays)

        Spacer(modifier = Modifier.height(4.dp))

        CalendarMonthPager(
            year = calendarYear,
            month = calendarMonth,
            today = today,
            selectedDate = selectedDate,
            selectableToTodayOnly = selectableToTodayOnly,
            canGoNext = canGoNext,
            onPrevMonth = onPrevMonth,
            onNextMonth = onNextMonth,
            onDayClick = onSelectDate,
        )

        Spacer(modifier = Modifier.height(18.dp))
        SwipeMonthHint()
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CalendarMonthPager(
    year: Int,
    month: Int,
    today: LocalDate,
    selectedDate: LocalDate,
    selectableToTodayOnly: Boolean,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    key(year, month) {
        CalendarMonthPagerContent(
            year = year,
            month = month,
            today = today,
            selectedDate = selectedDate,
            selectableToTodayOnly = selectableToTodayOnly,
            canGoNext = canGoNext,
            onPrevMonth = onPrevMonth,
            onNextMonth = onNextMonth,
            onDayClick = onDayClick,
        )
    }
}

@Composable
private fun CalendarMonthPagerContent(
    year: Int,
    month: Int,
    today: LocalDate,
    selectedDate: LocalDate,
    selectableToTodayOnly: Boolean,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
) {
    val density = LocalDensity.current
    val height = CalendarAreaHeight
    val heightPx = with(density) { height.toPx() }
    val threshold = heightPx * 0.16f
    val flingThreshold = with(density) { 350.dp.toPx() }
    val canGoPrev = !(year <= 1 && month == 0)
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val velocityTracker = remember { VelocityTracker() }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val previous = previousMonth(year, month)
    val next = nextMonth(year, month)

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
                                    offset.animateTo(target, tween(260, easing = CalendarEasing))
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
                                    offset.animateTo(0f, tween(200, easing = CalendarEasing))
                                }
                        },
                    )
                },
    ) {
        if (canGoPrev) {
            CalendarGrid(
                year = previous.first,
                month = previous.second,
                today = today,
                selectedDate = selectedDate,
                selectableToTodayOnly = selectableToTodayOnly,
                modifier =
                    Modifier.offset {
                        val y = if (dragging) dragOffset else offset.value
                        IntOffset(0, (-heightPx + y).roundToInt())
                    },
                onDayClick = onDayClick,
            )
        }
        CalendarGrid(
            year = year,
            month = month,
            today = today,
            selectedDate = selectedDate,
            selectableToTodayOnly = selectableToTodayOnly,
            modifier =
                Modifier.offset {
                    val y = if (dragging) dragOffset else offset.value
                    IntOffset(0, y.roundToInt())
                },
            onDayClick = onDayClick,
        )
        if (canGoNext) {
            CalendarGrid(
                year = next.first,
                month = next.second,
                today = today,
                selectedDate = selectedDate,
                selectableToTodayOnly = selectableToTodayOnly,
                modifier =
                    Modifier.offset {
                        val y = if (dragging) dragOffset else offset.value
                        IntOffset(0, (heightPx + y).roundToInt())
                    },
                onDayClick = onDayClick,
            )
        }
    }
}

private fun previousMonth(year: Int, month: Int): Pair<Int, Int> =
    if (month == 0) (year - 1) to 11 else year to (month - 1)

private fun nextMonth(year: Int, month: Int): Pair<Int, Int> =
    if (month == 11) (year + 1) to 0 else year to (month + 1)

@Composable
private fun WeekdayHeader(weekdays: List<String>) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEachIndexed { index, day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (index >= 5) 0.62f else 1f,
                        ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
internal fun CalendarGrid(
    year: Int,
    month: Int,
    today: LocalDate,
    selectedDate: LocalDate,
    selectableToTodayOnly: Boolean,
    modifier: Modifier = Modifier,
    onDayClick: (LocalDate) -> Unit,
) {
    val firstDayOfMonth = LocalDate(year, month + 1, 1)
    val firstDayOfNextMonth = firstDayOfMonth.plus(1, DateTimeUnit.MONTH)
    val daysInMonth = (firstDayOfNextMonth.toEpochDays() - firstDayOfMonth.toEpochDays()).toInt()
    val offset = firstDayOfMonth.dayOfWeek.ordinal
    val rows = (offset + daysInMonth + 6) / 7
    val rowHeight = CalendarAreaHeight / rows

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .height(CalendarAreaHeight),
    ) {
        repeat(rows) { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val cellIndex = row * 7 + col
                    val dayNum = cellIndex - offset + 1
                    if (dayNum in 1..daysInMonth) {
                        val date = LocalDate(year, month + 1, dayNum)
                        CalendarDay(
                            dayNum = dayNum,
                            date = date,
                            today = today,
                            selected = date == selectedDate,
                            enabled = !selectableToTodayOnly || date <= today,
                            height = rowHeight,
                            modifier = Modifier.weight(1f),
                            onDayClick = { onDayClick(date) },
                        )
                    } else {
                        Spacer(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(rowHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    dayNum: Int,
    date: LocalDate,
    today: LocalDate,
    selected: Boolean,
    enabled: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    onDayClick: () -> Unit,
) {
    val isToday = date == today
    val weekend = date.dayOfWeek.ordinal >= 5
    // Keep the gesture handler stable across recompositions: keying it on the freshly allocated
    // lambda restarted every day's pointer coroutine on each calendar update.
    val currentOnDayClick by rememberUpdatedState(onDayClick)
    val textColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            selected -> MaterialTheme.colorScheme.onPrimary
            isToday -> MaterialTheme.colorScheme.primary
            weekend -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .height(height)
                .semantics(mergeDescendants = true) {
                    this.selected = selected
                    if (enabled) {
                        onClick {
                            onDayClick()
                            true
                        }
                    } else {
                        disabled()
                    }
                }
                .then(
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
                    .clip(CircleShape)
                    .then(
                        when {
                            selected -> {
                                Modifier.background(MaterialTheme.colorScheme.primary)
                            }

                            isToday -> {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.48f),
                                    CircleShape,
                                )
                            }

                            else -> {
                                Modifier
                            }
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$dayNum",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = textColor,
            )
        }
    }
}

@Composable
private fun SwipeMonthHint() {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(11.dp)) {
            val color = primary.copy(alpha = 0.75f)
            val stroke = 1.1.dp.toPx()
            drawLine(
                color = color,
                start = Offset(size.width * 0.18f, size.height * 0.4f),
                end = Offset(size.width * 0.5f, size.height * 0.16f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.16f),
                end = Offset(size.width * 0.82f, size.height * 0.4f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.18f, size.height * 0.6f),
                end = Offset(size.width * 0.5f, size.height * 0.84f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.84f),
                end = Offset(size.width * 0.82f, size.height * 0.6f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = stringResource(Res.string.swipe_months),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MonthPickerPanel(
    year: Int,
    selectedMonth: Int,
    today: LocalDate,
    monthNames: List<String>,
    selectableToTodayOnly: Boolean,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    onSelectMonth: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val canGoNextYear = !selectableToTodayOnly || year < today.year
    val canGoPrevYear = year > 1

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier =
                    Modifier
                        .clickable(onClick = onBack)
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_left),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(Res.string.back_to_calendar),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(Res.string.select_month),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(44.dp))
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PickerNavButton(
                icon = painterResource(DsRes.drawable.ic_chevron_left),
                contentDescription = stringResource(Res.string.previous_year),
                enabled = canGoPrevYear,
                onClick = onPrevYear,
            )
            Spacer(modifier = Modifier.width(18.dp))
            Text(
                text = stringResource(Res.string.year_format, year),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 82.dp),
            )
            Spacer(modifier = Modifier.width(18.dp))
            PickerNavButton(
                icon = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = stringResource(Res.string.next_year),
                enabled = canGoNextYear,
                onClick = onNextYear,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            repeat(3) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    repeat(4) { col ->
                        val month = row * 4 + col
                        val enabled =
                            !selectableToTodayOnly ||
                                year < today.year ||
                                (year == today.year && month <= today.month.number - 1)
                        MonthCell(
                            label = monthNames[month],
                            selected = month == selectedMonth && enabled,
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectMonth(month) },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectableToTodayOnly) {
            Text(
                text = stringResource(Res.string.future_month_unavailable),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MonthCell(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier =
            modifier
                .height(42.dp)
                .clip(shape)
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
                    shape = shape,
                ).clickable(enabled = enabled, onClick = onClick)
                .semantics {
                    this.selected = selected
                    if (!enabled) disabled()
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color =
                when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Preview
@Composable
fun DatePickerPreview() {
    var showDialog by remember { mutableStateOf(false) }
    val time = TimeSnapshot(today = LocalDate(2026, 12, 17), timeZone = TimeZone.of("Asia/Shanghai"))
    var dateMillis by remember {
        mutableLongStateOf(LocalDateTime(2026, 12, 17, 10, 0).toInstant(time.timeZone).toEpochMilliseconds())
    }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(20.dp),
        ) {
            DatePickerField(
                label = "Trade Date",
                dateMillis = dateMillis,
                time = time,
                onClick = { showDialog = true },
            )

            Spacer(modifier = Modifier.height(16.dp))

            val dateStr =
                if (dateMillis > 0) {
                    val d = Instant.fromEpochMilliseconds(dateMillis).toLocalDateTime(time.timeZone).date
                    "${d.year}-${d.month.number.pad2()}-${d.day.pad2()}"
                } else {
                    stringResource(Res.string.not_selected)
                }
            Text(
                text = "Selected: $dateStr",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (showDialog) {
            CalendarDialog(
                initialSelectedDateMillis = if (dateMillis > 0) dateMillis else null,
                time = time,
                onDateSelected = {
                    dateMillis = it
                    showDialog = false
                },
                onDismiss = { showDialog = false },
            )
        }
    }
}
