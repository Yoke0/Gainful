package com.yoke.gainful.feature.account.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.model.UserSession
import gainful.core.designsystem.generated.resources.ic_desktop
import gainful.core.designsystem.generated.resources.ic_phone
import gainful.core.designsystem.generated.resources.ic_unknown_device
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.profile_current_device
import gainful.feature.account.generated.resources.profile_session_logout
import gainful.feature.account.generated.resources.profile_session_meta
import gainful.feature.account.generated.resources.profile_session_meta_active
import gainful.feature.account.generated.resources.profile_session_unknown_device
import gainful.feature.account.generated.resources.profile_sessions
import gainful.feature.account.generated.resources.profile_sessions_count
import gainful.feature.account.generated.resources.profile_sessions_empty
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun ProfileSessionSection(
    sessions: List<UserSession>,
    loading: Boolean,
    revokingSessionIds: Set<String>,
    onRevoke: (String) -> Unit,
) {
    val hasCurrent = sessions.any { it.isCurrent }
    ProfileSection(
        title = stringResource(Res.string.profile_sessions),
        trailing = {
            if (loading) {
                LoadingDots(size = 4.dp, spacing = 4.dp)
            } else {
                ProfilePill(
                    text = stringResource(Res.string.profile_sessions_count, sessions.size),
                )
            }
        },
    ) {
        if (sessions.isEmpty()) {
            if (loading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LoadingDots()
                }
            } else {
                Text(
                    text = stringResource(Res.string.profile_sessions_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            sessions.forEachIndexed { index, session ->
                key(session.id) {
                    ProfileSessionRow(
                        session = session,
                        canRevoke = hasCurrent && !session.isCurrent,
                        revoking = session.id in revokingSessionIds,
                        onRevoke = { onRevoke(session.id) },
                    )
                }
                if (index < sessions.lastIndex) {
                    ProfileDivider()
                }
            }
        }
    }
}

@Composable
private fun ProfileSessionRow(
    session: UserSession,
    canRevoke: Boolean,
    revoking: Boolean,
    onRevoke: () -> Unit,
) {
    val deviceName =
        session.device?.model?.takeIf { it.isNotBlank() }
            ?: session.deviceInfo?.takeIf { it.isNotBlank() }
            ?: stringResource(Res.string.profile_session_unknown_device)
    val platformLabel =
        listOfNotNull(
            platformDisplay(session.device?.platform)
                ?: platformDisplayFromDeviceInfo(session.deviceInfo),
            session.device?.osVersion?.takeIf { it.isNotBlank() },
        ).joinToString(" ")
    val lastActiveAt = session.lastActiveAt
    val meta =
        if (lastActiveAt != null) {
            stringResource(
                Res.string.profile_session_meta_active,
                formatSessionTimeAgo(lastActiveAt),
                formatSessionTimeAgo(session.createdAt),
            )
        } else {
            stringResource(Res.string.profile_session_meta, formatSessionTimeAgo(session.createdAt))
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter =
                    painterResource(
                        sessionDeviceIcon(session.device?.platform, session.deviceInfo),
                    ),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = deviceName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (session.isCurrent) {
                    Row(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(Green.copy(alpha = 0.1f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(Green),
                        )
                        Text(
                            text = stringResource(Res.string.profile_current_device),
                            style = MaterialTheme.typography.labelSmall,
                            color = Green,
                        )
                    }
                } else if (platformLabel.isNotEmpty()) {
                    Text(
                        text = platformLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canRevoke) {
            if (revoking) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                            .clickable(onClick = onRevoke)
                            .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.profile_session_logout),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun sessionDeviceIcon(
    platform: String?,
    deviceInfo: String?,
): DrawableResource {
    val value = platform.orEmpty().lowercase()
    return when {
        value == "android" || value == "ios" -> {
            DsRes.drawable.ic_phone
        }

        value == "macos" || value == "windows" || value == "linux" || value == "desktop" -> {
            DsRes.drawable.ic_desktop
        }

        else -> {
            val fallback = deviceInfo.orEmpty().lowercase()
            when {
                "android" in fallback || "ios" in fallback || "iphone" in fallback || "ipad" in fallback -> {
                    DsRes.drawable.ic_phone
                }

                "desktop" in fallback || "windows" in fallback || "mac" in fallback || "linux" in fallback -> {
                    DsRes.drawable.ic_desktop
                }

                else -> {
                    DsRes.drawable.ic_unknown_device
                }
            }
        }
    }
}

private fun platformDisplay(platform: String?): String? =
    when (platform?.lowercase()) {
        "android" -> "Android"
        "ios" -> "iOS"
        "macos" -> "macOS"
        "windows" -> "Windows"
        "linux" -> "Linux"
        "other", null -> null
        else -> platform
    }

private fun platformDisplayFromDeviceInfo(deviceInfo: String?): String? {
    val value = deviceInfo.orEmpty()
    return when {
        value.contains("android", ignoreCase = true) -> "Android"
        value.contains("iphone", ignoreCase = true) || value.contains("ios", ignoreCase = true) -> "iOS"
        value.contains("ipad", ignoreCase = true) -> "iPadOS"
        value.contains("mac", ignoreCase = true) -> "macOS"
        value.contains("windows", ignoreCase = true) -> "Windows"
        value.contains("linux", ignoreCase = true) -> "Linux"
        else -> null
    }
}
