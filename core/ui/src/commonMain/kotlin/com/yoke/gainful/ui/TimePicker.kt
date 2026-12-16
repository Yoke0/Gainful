package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.pad2
import com.yoke.gainful.designsystem.components.rememberListIndexHaptic
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.designsystem.generated.resources.ic_clock
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.common_times
import gainful.core.ui.generated.resources.hour
import gainful.core.ui.generated.resources.minute
import gainful.core.ui.generated.resources.now
import gainful.core.ui.generated.resources.picker_confirm
import gainful.core.ui.generated.resources.scroll_time
import gainful.core.ui.generated.resources.select_time
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Instant
import gainful.core.designsystem.generated.resources.Res as DsRes

internal val TIME_ITEM_HEIGHT = 44.dp
internal const val VISIBLE_ITEMS = 5
internal const val HALF_VISIBLE = VISIBLE_ITEMS / 2

private val WheelShape = RoundedCornerShape(12.dp)

private val CommonTimePresets: List<Pair<Int, Int>> =
    listOf(0 to 0, 9 to 30, 12 to 0, 15 to 0, 18 to 0)

@Composable
internal fun TimePickerWheel(
    workingHour: Int,
    workingMinute: Int,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
    resetToken: Int = 0,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WheelColumn(
            valueRange = 0..23,
            initialValue = workingHour,
            resetToken = resetToken,
            onValueChanged = onHourChanged,
        )

        Text(
            text = ":",
            fontSize = 25.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextSecondary,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .width(18.dp)
                    .padding(bottom = 1.dp),
        )

        WheelColumn(
            valueRange = 0..59,
            initialValue = workingMinute,
            resetToken = resetToken,
            onValueChanged = onMinuteChanged,
        )
    }
}

@Composable
fun TimePickerField(
    label: String,
    dateTimeMillis: Long?,
    onClick: () -> Unit,
) {
    val time =
        dateTimeMillis?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault())
        }
    val hasValue = time != null
    val displayText = if (hasValue) "${time.hour.pad2()}:${time.minute.pad2()}" else stringResource(Res.string.select_time)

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
                painter = painterResource(DsRes.drawable.ic_clock),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = TextMuted,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayText,
                fontSize = 15.sp,
                color = if (hasValue) Gold else TextMuted,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (hasValue) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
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
fun TimePickerDialog(
    initialSelectedTimeMillis: Long? = null,
    onTimeSelected: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    confirmLabel: String? = null,
) {
    val zone = TimeZone.currentSystemDefault()
    val now = Clock.System.now().toLocalDateTime(zone)
    val initialTime =
        initialSelectedTimeMillis?.let {
            Instant.fromEpochMilliseconds(it).toLocalDateTime(zone)
        } ?: now

    PickerSheet(
        mode = PickerMode.TimeOnly,
        title = title ?: stringResource(Res.string.select_time),
        subtitle = subtitle,
        initialDate = now.date,
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        selectableToTodayOnly = false,
        confirmLabel = confirmLabel ?: stringResource(Res.string.picker_confirm),
        onDismiss = onDismiss,
        onConfirmTime = onTimeSelected,
    )
}

@Composable
internal fun TimePickerPanel(
    hour: Int,
    minute: Int,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
) {
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val selectionHaptic = rememberListIndexHaptic()
    var resetToken by remember { mutableIntStateOf(0) }

    fun applyTime(newHour: Int, newMinute: Int) {
        selectionHaptic()
        onHourChanged(newHour)
        onMinuteChanged(newMinute)
        resetToken++
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PickerSectionLabel(stringResource(Res.string.common_times))
            Spacer(modifier = Modifier.width(2.dp))
            PickerQuickChip(
                label = stringResource(Res.string.now),
                selected = hour == now.hour && minute == now.minute,
                onClick = {
                    val current = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                    applyTime(current.hour, current.minute)
                },
            )
            CommonTimePresets.forEach { (presetHour, presetMinute) ->
                PickerQuickChip(
                    label = "${presetHour.pad2()}:${presetMinute.pad2()}",
                    selected = hour == presetHour && minute == presetMinute,
                    onClick = { applyTime(presetHour, presetMinute) },
                )
            }
        }

        Spacer(modifier = Modifier.height(13.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.hour),
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(104.dp),
            )
            Spacer(modifier = Modifier.width(20.dp))
            Text(
                text = stringResource(Res.string.minute),
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(104.dp),
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

        TimePickerWheel(
            workingHour = hour,
            workingMinute = minute,
            onHourChanged = onHourChanged,
            onMinuteChanged = onMinuteChanged,
            resetToken = resetToken,
        )

        Spacer(modifier = Modifier.height(30.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PickerHintDot()
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.scroll_time),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = TextMuted,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
internal fun WheelColumn(
    valueRange: IntRange,
    initialValue: Int,
    onValueChanged: (Int) -> Unit,
    resetToken: Int = 0,
) {
    val itemCount = valueRange.count()
    val repeatCount = 100
    val totalItems = itemCount * repeatCount
    val middleOffset = (repeatCount / 2) * itemCount
    val clampedInitial = initialValue.coerceIn(valueRange.first, valueRange.last)
    val startIndex = middleOffset + (clampedInitial - valueRange.first)
    val itemHeightPx = with(LocalDensity.current) { TIME_ITEM_HEIGHT.toPx() }

    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = startIndex - HALF_VISIBLE,
        )
    val snapBehavior = rememberSnapFlingBehavior(listState)
    val scope = rememberCoroutineScope()
    val selectionHaptic = rememberListIndexHaptic()
    var lastHapticValue by remember { mutableStateOf<Int?>(null) }

    val centerFraction by remember(itemHeightPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex +
                listState.firstVisibleItemScrollOffset / itemHeightPx +
                HALF_VISIBLE
        }
    }

    val currentValue by remember {
        derivedStateOf {
            val wrapped = (((listState.firstVisibleItemIndex + HALF_VISIBLE) % itemCount) + itemCount) % itemCount
            (wrapped + valueRange.first).coerceIn(valueRange)
        }
    }

    var syncing by remember { mutableStateOf(false) }
    var pendingSyncValue by remember { mutableStateOf<Int?>(null) }
    var syncToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentValue) {
        if (!syncing) {
            val previous = lastHapticValue
            lastHapticValue = currentValue
            if (previous != null && previous != currentValue) selectionHaptic()
            onValueChanged(currentValue)
        }
    }

    LaunchedEffect(resetToken) {
        if (resetToken != 0) {
            pendingSyncValue = clampedInitial
            syncToken++
        }
    }

    LaunchedEffect(syncToken) {
        val token = syncToken
        val value = pendingSyncValue ?: return@LaunchedEffect
        lastHapticValue = value
        syncing = true
        try {
            val target = middleOffset + (value - valueRange.first)
            listState.animateScrollToItem(target - HALF_VISIBLE)
            onValueChanged(value)
        } finally {
            if (syncToken == token) {
                syncing = false
                pendingSyncValue = null
                // A manual drag can interrupt the sync animation and leave the wheel centered on a
                // different value whose change was suppressed while syncing. Commit the actual
                // centered value so the summary and the confirmed result never diverge.
                val settled = currentValue
                if (settled != value) {
                    lastHapticValue = settled
                    onValueChanged(settled)
                }
            }
        }
    }

    Box(
        modifier =
            Modifier
                .width(104.dp)
                .height(TIME_ITEM_HEIGHT * VISIBLE_ITEMS)
                .clip(WheelShape)
                .background(Surface)
                .border(1.dp, Border, WheelShape),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(TIME_ITEM_HEIGHT)
                    .align(Alignment.Center)
                    .background(GoldDim)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        drawLine(
                            color = Gold.copy(alpha = 0.44f),
                            start = Offset(0f, stroke / 2),
                            end = Offset(size.width, stroke / 2),
                            strokeWidth = stroke,
                        )
                        drawLine(
                            color = Gold.copy(alpha = 0.44f),
                            start = Offset(0f, size.height - stroke / 2),
                            end = Offset(size.width, size.height - stroke / 2),
                            strokeWidth = stroke,
                        )
                    },
        )

        LazyColumn(
            state = listState,
            flingBehavior = snapBehavior,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(
                count = totalItems,
                key = { index -> index },
                contentType = { "wheel-item" },
            ) { index ->
                val value = (index % itemCount) + valueRange.first
                // `currentValue` only changes when the wheel crosses an item boundary, so this
                // read does not subscribe the row to every scroll pixel.
                val isActive = value == currentValue

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(TIME_ITEM_HEIGHT)
                            .clickable {
                                selectionHaptic()
                                onValueChanged(value)
                                pendingSyncValue = value
                                syncToken++
                            }.semantics { selected = isActive },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = value.pad2(),
                        fontSize = 24.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimary,
                        modifier =
                            Modifier.graphicsLayer {
                                // Read the scroll-derived fraction in the draw phase.
                                val distance = abs(index - centerFraction)
                                val progress = (1f - distance / 2f).coerceIn(0f, 1f)
                                val scale = 0.62f + 0.38f * progress
                                scaleX = scale
                                scaleY = scale
                                alpha = 0.2f + 0.8f * progress
                            },
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun TimePickerPreview() {
    var showDialog by remember { mutableStateOf(false) }
    var timeMillis by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(20.dp),
        ) {
            TimePickerField(
                label = "Trade Time",
                dateTimeMillis = timeMillis,
                onClick = { showDialog = true },
            )

            Spacer(modifier = Modifier.height(16.dp))

            val time = Instant.fromEpochMilliseconds(timeMillis).toLocalDateTime(TimeZone.currentSystemDefault())
            Text(
                text = "Selected: ${time.hour.pad2()}:${time.minute.pad2()}",
                fontSize = 15.sp,
                color = TextSecondary,
            )
        }

        if (showDialog) {
            TimePickerDialog(
                initialSelectedTimeMillis = timeMillis,
                onTimeSelected = { h, m ->
                    val currentDate = Instant.fromEpochMilliseconds(timeMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date
                    timeMillis =
                        LocalDateTime(
                            currentDate,
                            LocalTime(h, m),
                        ).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                    showDialog = false
                },
                onDismiss = { showDialog = false },
            )
        }
    }
}
