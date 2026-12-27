@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import gainful.core.designsystem.generated.resources.ic_close
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_close
import gainful.feature.settings.generated.resources.import_entry_template
import gainful.feature.settings.generated.resources.import_guide_date_label
import gainful.feature.settings.generated.resources.import_guide_date_value
import gainful.feature.settings.generated.resources.import_guide_dividend_label
import gainful.feature.settings.generated.resources.import_guide_dividend_value
import gainful.feature.settings.generated.resources.import_guide_encoding_label
import gainful.feature.settings.generated.resources.import_guide_encoding_value
import gainful.feature.settings.generated.resources.import_guide_example_name
import gainful.feature.settings.generated.resources.import_guide_example_title
import gainful.feature.settings.generated.resources.import_guide_headers_label
import gainful.feature.settings.generated.resources.import_guide_title
import gainful.feature.settings.generated.resources.import_template_save_failed
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun ImportGuideOverlay(
    headers: List<String>,
    buyType: String,
    onDismiss: () -> Unit,
    onTemplate: () -> Unit,
    templateSaveError: Boolean = false,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
        val centered =
            windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
        val maxCardHeight = maxHeight * if (centered) 0.84f else 0.86f
        val cardShape =
            if (centered) {
                MaterialTheme.shapes.extraLarge
            } else {
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
        )
        Column(
            modifier =
                Modifier
                    .align(if (centered) Alignment.Center else Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxCardHeight)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .then(
                        if (centered) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.import_guide_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                NavIconButton(
                    icon = painterResource(DsRes.drawable.ic_close),
                    contentDescription = stringResource(Res.string.import_close),
                    tooltip = stringResource(Res.string.import_close),
                    onClick = onDismiss,
                )
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.import_guide_headers_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    headers.forEach { header ->
                        GuideColumnChip(text = header)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.import_guide_example_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GuideExampleTable(headers = headers, buyType = buyType)

                Spacer(modifier = Modifier.height(4.dp))
                GuideNote(
                    label = stringResource(Res.string.import_guide_date_label),
                    value = stringResource(Res.string.import_guide_date_value),
                )
                GuideNote(
                    label = stringResource(Res.string.import_guide_dividend_label),
                    value = stringResource(Res.string.import_guide_dividend_value),
                )
                GuideNote(
                    label = stringResource(Res.string.import_guide_encoding_label),
                    value = stringResource(Res.string.import_guide_encoding_value),
                )
            }

            if (templateSaveError) {
                Text(
                    text = stringResource(Res.string.import_template_save_failed),
                    modifier = Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp)
                        .padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.import_close),
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                    onClick = onDismiss,
                )
                PrimaryButton(
                    label = stringResource(Res.string.import_entry_template),
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                    onClick = onTemplate,
                )
            }
        }
    }
}

@Composable
private fun GuideColumnChip(text: String) {
    Text(
        text = text,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    MaterialTheme.shapes.extraSmall,
                ).padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun GuideExampleTable(
    headers: List<String>,
    buyType: String,
) {
    val examples =
        listOf(
            headers.getOrElse(0) { "" } to "2026-12-05 09:30",
            headers.getOrElse(1) { "" } to "SH600519",
            headers.getOrElse(2) { "" } to stringResource(Res.string.import_guide_example_name),
            headers.getOrElse(3) { "" } to buyType,
            headers.getOrElse(4) { "" } to "100",
            headers.getOrElse(5) { "" } to "1800.00",
            headers.getOrElse(6) { "" } to "180000.00",
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
    ) {
        examples.forEachIndexed { index, (label, value) ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.width(64.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (index < examples.lastIndex) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
    }
}

@Composable
private fun GuideNote(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "·",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            modifier = Modifier.width(64.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
