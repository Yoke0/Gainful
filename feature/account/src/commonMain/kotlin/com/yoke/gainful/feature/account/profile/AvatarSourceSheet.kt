package com.yoke.gainful.feature.account.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.GainfulSheetFooter
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.file.ImagePickResult
import com.yoke.gainful.file.rememberCameraLauncher
import com.yoke.gainful.file.rememberImagePickerLauncher
import gainful.core.designsystem.generated.resources.ic_camera
import gainful.core.designsystem.generated.resources.ic_image
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.avatar_source_camera
import gainful.feature.account.generated.resources.avatar_source_cancel
import gainful.feature.account.generated.resources.avatar_source_gallery
import gainful.feature.account.generated.resources.avatar_source_title_change
import gainful.feature.account.generated.resources.avatar_source_title_set
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun AvatarSourceSheet(
    hasAvatar: Boolean,
    cameraAvailable: Boolean,
    accountId: String?,
    onImageResult: (ImagePickResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val title =
        stringResource(
            if (hasAvatar) Res.string.avatar_source_title_change else Res.string.avatar_source_title_set,
        )
    GainfulAdaptiveSheet(
        onDismissRequest = onDismiss,
        header = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        footer = {
            GainfulSheetFooter(
                secondaryLabel = stringResource(Res.string.avatar_source_cancel),
                onSecondary = onDismiss,
            )
        },
    ) {
        val imagePicker = rememberImagePickerLauncher(onImageResult)
        val cameraLauncher = rememberCameraLauncher(onImageResult, accountId)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (cameraAvailable) {
                SourceOptionCard(
                    icon = DsRes.drawable.ic_camera,
                    label = stringResource(Res.string.avatar_source_camera),
                    modifier = Modifier.weight(1f),
                    onClick = { cameraLauncher.launch() },
                )
            }
            SourceOptionCard(
                icon = DsRes.drawable.ic_image,
                label = stringResource(Res.string.avatar_source_gallery),
                modifier =
                    if (cameraAvailable) {
                        Modifier.weight(1f)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                onClick = { imagePicker.launch() },
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SourceOptionCard(
    icon: DrawableResource,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    MaterialTheme.shapes.large,
                )
                .gainfulClickable(shape = MaterialTheme.shapes.large, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
