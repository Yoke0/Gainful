package com.yoke.gainful.feature.settings.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.yoke.gainful.common.BuildConfig
import com.yoke.gainful.designsystem.components.GainfulBottomSheet
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.theme.Green
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_logout
import gainful.core.designsystem.generated.resources.ic_user
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.about_app_name
import gainful.feature.settings.generated.resources.cancel
import gainful.feature.settings.generated.resources.save
import gainful.feature.settings.generated.resources.user_card_avatar
import gainful.feature.settings.generated.resources.user_card_default_name
import gainful.feature.settings.generated.resources.user_card_login_action
import gainful.feature.settings.generated.resources.user_card_login_prompt
import gainful.feature.settings.generated.resources.user_card_login_subtitle
import gainful.feature.settings.generated.resources.user_card_logout
import gainful.feature.settings.generated.resources.user_id_format
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private val LocalSettingsRowWidth = staticCompositionLocalOf { Dp.Unspecified }

@Composable
internal fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Measure the section width once and share it with its rows, instead of giving every
    // SettingsRow its own SubcomposeLayout just to compute a breakpoint.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val rowWidth = maxWidth
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.padding(
                        start = 4.dp,
                        top = if (first) 16.dp else 24.dp,
                        bottom = 8.dp,
                    ),
            )
            CompositionLocalProvider(LocalSettingsRowWidth provides rowWidth) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large,
                            ),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun SettingsDivider() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
internal fun SettingsRow(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    value: String? = null,
    meta: String? = null,
    monoValue: Boolean = false,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val rowWidth = LocalSettingsRowWidth.current
    val fontScale = LocalDensity.current.fontScale
    // Keep the compact default row, but never let a long value consume the label's space.
    val stacked = (rowWidth != Dp.Unspecified && rowWidth / fontScale < 300.dp) || (value?.length ?: 0) > 14
    val hasTrailing = value != null || meta != null || (showChevron && onClick != null)
    val trailing: @Composable () -> Unit = {
        Row(
            modifier = if (stacked) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = if (monoValue) FontFamily.Monospace else FontFamily.Default,
                    modifier = if (stacked) Modifier.weight(1f, fill = false) else Modifier,
                )
            }
            if (meta != null) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
            if (showChevron && onClick != null) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Column {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(onClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                leading()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (stacked) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (stacked) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (stacked && hasTrailing) {
                    Spacer(modifier = Modifier.height(4.dp))
                    trailing()
                }
            }
            if (!stacked && hasTrailing) trailing()
        }
        if (showDivider) SettingsDivider()
    }
}

@Composable
internal fun UserCard(
    isLoggedIn: Boolean,
    nickname: String?,
    userId: String?,
    avatarEmoji: String?,
    avatarUrl: String?,
    lastSyncAt: Long,
    nowMillis: Long,
    timeZone: TimeZone,
    onClickLogin: () -> Unit,
    onClickAvatar: () -> Unit,
    onClickLogout: () -> Unit,
) {
    if (isLoggedIn) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.large,
                    )
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(
                            onClickLabel = stringResource(Res.string.user_card_avatar),
                            role = Role.Button,
                            onClick = onClickAvatar,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl != null) {
                    AsyncImage(
                        model = "${BuildConfig.SERVER_BASE_URL}$avatarUrl",
                        contentDescription = null,
                        modifier = Modifier.size(46.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = avatarEmoji ?: "\uD83D\uDE0E",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = nickname ?: stringResource(Res.string.user_card_default_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (userId != null) {
                    Text(
                        text = stringResource(Res.string.user_id_format, userId),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Green),
                    )
                    SyncStatusLabel(lastSyncAt = lastSyncAt, nowMillis = nowMillis, timeZone = timeZone)
                }
            }

            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClickLogout),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(30.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_logout),
                        contentDescription = stringResource(Res.string.user_card_logout),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    } else {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.large,
                    )
                    .clickable(onClick = onClickLogin)
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .dashedCircleBorder(MaterialTheme.colorScheme.outlineVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_user),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.user_card_login_prompt, stringResource(Res.string.about_app_name)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.user_card_login_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            GoldPill(text = stringResource(Res.string.user_card_login_action))
        }
    }
}

/** Reads the minute ticker in its own scope so only this label recomposes every minute. */
@Composable
private fun SyncStatusLabel(
    lastSyncAt: Long,
    nowMillis: Long,
    timeZone: TimeZone,
) {
    Text(
        text = syncStatusText(lastSyncAt, nowMillis, timeZone),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
internal fun SettingsSheet(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    footer: @Composable (requestDismiss: () -> Unit) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var dismissRequested by remember { mutableStateOf(false) }
    val requestDismiss: () -> Unit = { dismissRequested = true }

    GainfulBottomSheet(
        onDismissRequest = onDismiss,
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
        footer = { footer(requestDismiss) },
        content = content,
    )
}

@Composable
internal fun SettingsSheetFooter(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: (() -> Unit)? = null,
    cancelLabel: String? = null,
    danger: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(12.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val buttonHeight = maxOf(48.dp, with(density) { 24.sp.toDp() } + 16.dp)
            val stacked = maxWidth / density.fontScale < 250.dp
            val cancel = onCancel
            val cancelText = cancelLabel
            val cancelButton: @Composable (Modifier) -> Unit = { modifier ->
                if (cancel != null && cancelText != null) {
                    SecondaryButton(
                        label = cancelText,
                        modifier = modifier,
                        height = buttonHeight,
                        onClick = cancel,
                    )
                }
            }
            val confirmButton: @Composable (Modifier) -> Unit = { modifier ->
                if (danger) {
                    DangerButton(
                        label = confirmLabel,
                        modifier = modifier,
                        enabled = confirmEnabled,
                        onClick = onConfirm,
                    )
                } else {
                    PrimaryButton(
                        label = confirmLabel,
                        modifier = modifier,
                        height = buttonHeight,
                        enabled = confirmEnabled,
                        onClick = onConfirm,
                    )
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cancelButton(Modifier.fillMaxWidth())
                    confirmButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cancelButton(Modifier.widthIn(min = 76.dp))
                    confirmButton(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun OptionRow(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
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
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    shape = MaterialTheme.shapes.medium,
                ).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier =
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                    ).border(
                        1.dp,
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
internal fun <T> OptionSheet(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    hint: String,
    onSave: (T) -> Unit,
    onDismiss: () -> Unit,
    optionContent: @Composable RowScope.(T) -> Unit,
) {
    var draft by remember(selected) { mutableStateOf(selected) }

    SettingsSheet(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss,
        footer = { requestDismiss ->
            SettingsSheetFooter(
                cancelLabel = stringResource(Res.string.cancel),
                confirmLabel = stringResource(Res.string.save),
                onCancel = requestDismiss,
                onConfirm = {
                    onSave(draft)
                    requestDismiss()
                },
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                OptionRow(
                    selected = option == draft,
                    onClick = { draft = option },
                ) {
                    optionContent(option)
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun GoldPill(text: String) {
    Box(
        modifier =
            Modifier
                .heightIn(min = 32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun DangerButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.42f),
                    CircleShape,
                )
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

private fun Modifier.dashedCircleBorder(
    color: Color,
    width: Dp = 1.dp,
): Modifier =
    drawBehind {
        drawCircle(
            color = color,
            radius = size.minDimension / 2f - width.toPx() / 2f,
            style =
                Stroke(
                    width = width.toPx(),
                    pathEffect =
                        PathEffect.dashPathEffect(
                            floatArrayOf(3.dp.toPx(), 3.dp.toPx()),
                        ),
                ),
        )
    }
