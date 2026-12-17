@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.components.GainfulSectionHeading
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.feature.settings.model.DuplicateSource
import com.yoke.gainful.feature.settings.model.ImportCounts
import com.yoke.gainful.feature.settings.model.ImportParseError
import com.yoke.gainful.feature.settings.model.ImportResult
import com.yoke.gainful.feature.settings.util.CsvRow
import com.yoke.gainful.feature.settings.util.RowStatus
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.LocalCurrentTimeZone
import com.yoke.gainful.ui.TransactionDisplayItem
import com.yoke.gainful.ui.TransactionTypeBadge
import com.yoke.gainful.ui.cashSign
import com.yoke.gainful.ui.displayColor
import com.yoke.gainful.ui.formatShares
import gainful.core.designsystem.generated.resources.ic_check_circle
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_info
import gainful.core.designsystem.generated.resources.ic_upload
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_amount_label
import gainful.feature.settings.generated.resources.import_change_file
import gainful.feature.settings.generated.resources.import_done_again
import gainful.feature.settings.generated.resources.import_done_all_processed
import gainful.feature.settings.generated.resources.import_done_invalid
import gainful.feature.settings.generated.resources.import_done_skipped
import gainful.feature.settings.generated.resources.import_done_transactions
import gainful.feature.settings.generated.resources.import_dup_skipped
import gainful.feature.settings.generated.resources.import_duplicate_count
import gainful.feature.settings.generated.resources.import_entry_footnote
import gainful.feature.settings.generated.resources.import_entry_guide
import gainful.feature.settings.generated.resources.import_entry_guide_collapse
import gainful.feature.settings.generated.resources.import_entry_hint
import gainful.feature.settings.generated.resources.import_entry_parsing
import gainful.feature.settings.generated.resources.import_entry_parsing_hint
import gainful.feature.settings.generated.resources.import_entry_pick
import gainful.feature.settings.generated.resources.import_entry_template
import gainful.feature.settings.generated.resources.import_error_format
import gainful.feature.settings.generated.resources.import_error_read_existing
import gainful.feature.settings.generated.resources.import_file_meta
import gainful.feature.settings.generated.resources.import_footer_all_valid
import gainful.feature.settings.generated.resources.import_footer_empty
import gainful.feature.settings.generated.resources.import_footer_import
import gainful.feature.settings.generated.resources.import_footer_importing
import gainful.feature.settings.generated.resources.import_footer_invalid
import gainful.feature.settings.generated.resources.import_footer_skipped
import gainful.feature.settings.generated.resources.import_footer_unit
import gainful.feature.settings.generated.resources.import_footer_will_import
import gainful.feature.settings.generated.resources.import_footer_writing
import gainful.feature.settings.generated.resources.import_guide_date_label
import gainful.feature.settings.generated.resources.import_guide_date_value
import gainful.feature.settings.generated.resources.import_guide_dividend_label
import gainful.feature.settings.generated.resources.import_guide_dividend_value
import gainful.feature.settings.generated.resources.import_guide_encoding_label
import gainful.feature.settings.generated.resources.import_guide_encoding_value
import gainful.feature.settings.generated.resources.import_guide_headers_label
import gainful.feature.settings.generated.resources.import_guide_headers_value
import gainful.feature.settings.generated.resources.import_invalid_notice
import gainful.feature.settings.generated.resources.import_leave_body
import gainful.feature.settings.generated.resources.import_leave_continue
import gainful.feature.settings.generated.resources.import_leave_discard
import gainful.feature.settings.generated.resources.import_leave_title
import gainful.feature.settings.generated.resources.import_not_imported
import gainful.feature.settings.generated.resources.import_parse_error_missing
import gainful.feature.settings.generated.resources.import_quantity_price
import gainful.feature.settings.generated.resources.import_recent_empty_meta
import gainful.feature.settings.generated.resources.import_recent_empty_title
import gainful.feature.settings.generated.resources.import_recent_meta
import gainful.feature.settings.generated.resources.import_recent_success
import gainful.feature.settings.generated.resources.import_recent_title
import gainful.feature.settings.generated.resources.import_remove
import gainful.feature.settings.generated.resources.import_removed_toast
import gainful.feature.settings.generated.resources.import_stat_duplicate
import gainful.feature.settings.generated.resources.import_stat_invalid
import gainful.feature.settings.generated.resources.import_stat_valid
import gainful.feature.settings.generated.resources.import_status_duplicate
import gainful.feature.settings.generated.resources.import_status_invalid
import gainful.feature.settings.generated.resources.import_step_done
import gainful.feature.settings.generated.resources.import_step_pick
import gainful.feature.settings.generated.resources.import_step_preview
import gainful.feature.settings.generated.resources.import_success_msg
import gainful.feature.settings.generated.resources.import_summary_buy
import gainful.feature.settings.generated.resources.import_summary_dividend
import gainful.feature.settings.generated.resources.import_summary_sell
import gainful.feature.settings.generated.resources.import_undo
import gainful.feature.settings.generated.resources.import_write_error
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun ImportProgress(step: Int) {
    val labels =
        listOf(
            stringResource(Res.string.import_step_pick),
            stringResource(Res.string.import_step_preview),
            stringResource(Res.string.import_step_done),
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 12.dp)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 1f..3f) },
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                val number = index + 1
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        when {
                            number < step -> Green
                            number == step -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) { index ->
                val number = index + 1
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    number < step -> Green.copy(alpha = 0.55f)
                                    number == step -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ImportEntryContent(
    isParsing: Boolean,
    parseError: ImportParseError?,
    guideExpanded: Boolean,
    lastImport: LastImportSummary,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPick: () -> Unit,
    onTemplate: () -> Unit,
    onToggleGuide: () -> Unit,
) {
    val iconModifier =
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState("import-file-icon"),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 12.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                    .clickable(enabled = !isParsing, onClick = onPick)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.small,
                        )
                        .then(iconModifier),
                contentAlignment = Alignment.Center,
            ) {
                if (isParsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_upload),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        stringResource(
                            if (isParsing) Res.string.import_entry_parsing else Res.string.import_entry_pick,
                        ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        stringResource(
                            if (isParsing) Res.string.import_entry_parsing_hint else Res.string.import_entry_hint,
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (parseError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text =
                    when (parseError) {
                        ImportParseError.Format -> {
                            stringResource(Res.string.import_error_format)
                        }

                        ImportParseError.ReadExisting -> {
                            stringResource(Res.string.import_error_read_existing)
                        }

                        is ImportParseError.MissingColumns -> {
                            stringResource(
                                Res.string.import_parse_error_missing,
                                parseError.columns.joinToString(", "),
                            )
                        }
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(
                label = stringResource(Res.string.import_entry_template),
                modifier = Modifier.weight(1f),
                height = 44.dp,
                onClick = onTemplate,
            )
            SecondaryButton(
                label =
                    stringResource(
                        if (guideExpanded) {
                            Res.string.import_entry_guide_collapse
                        } else {
                            Res.string.import_entry_guide
                        },
                    ),
                modifier = Modifier.weight(1f),
                height = 44.dp,
                onClick = onToggleGuide,
            )
        }

        AnimatedVisibility(visible = guideExpanded) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GuideRow(
                    label = stringResource(Res.string.import_guide_headers_label),
                    value = stringResource(Res.string.import_guide_headers_value),
                )
                GuideRow(
                    label = stringResource(Res.string.import_guide_date_label),
                    value = stringResource(Res.string.import_guide_date_value),
                )
                GuideRow(
                    label = stringResource(Res.string.import_guide_dividend_label),
                    value = stringResource(Res.string.import_guide_dividend_value),
                )
                GuideRow(
                    label = stringResource(Res.string.import_guide_encoding_label),
                    value = stringResource(Res.string.import_guide_encoding_value),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        GainfulSectionHeading(title = stringResource(Res.string.import_recent_title)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(width = 34.dp, height = 38.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.small,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "CSV",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            if (lastImport.at > 0) {
                                lastImport.fileName
                            } else {
                                stringResource(Res.string.import_recent_empty_title)
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text =
                            if (lastImport.at > 0) {
                                stringResource(
                                    Res.string.import_recent_meta,
                                    lastImportTime(lastImport.at),
                                    lastImport.imported,
                                    lastImport.skipped,
                                )
                            } else {
                                stringResource(Res.string.import_recent_empty_meta)
                            },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (lastImport.at > 0) {
                    Text(
                        text = stringResource(Res.string.import_recent_success),
                        style = MaterialTheme.typography.labelSmall,
                        color = Green,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.import_entry_footnote),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun GuideRow(
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(42.dp),
        )
        Text(
            text = value,
            fontSize = 9.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ImportFileCard(
    preview: CsvPreviewData,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onChange: () -> Unit,
) {
    val badgeModifier =
        with(sharedTransitionScope) {
            Modifier.sharedElement(
                sharedContentState = rememberSharedContentState("import-file-icon"),
                animatedVisibilityScope = animatedVisibilityScope,
            )
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 35.dp, height = 39.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.small,
                    )
                    .then(badgeModifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "CSV",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preview.fileName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        Res.string.import_file_meta,
                        formatFileSize(preview.fileSizeBytes),
                        preview.totalCount,
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(Res.string.import_change_file),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onChange),
        )
    }
}

@Composable
internal fun ImportSummaryCard(counts: ImportCounts) {
    val duplicateColor = MaterialTheme.colorScheme.error
    val invalidColor = MaterialTheme.colorScheme.primary
    val buyColor = TransactionType.BUY.displayColor()
    val sellColor = TransactionType.SELL.displayColor()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            SummaryStat(
                value = counts.valid,
                label = stringResource(Res.string.import_stat_valid),
                color = Green,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                value = counts.duplicates,
                label = stringResource(Res.string.import_stat_duplicate),
                color = duplicateColor,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                value = counts.invalid,
                label = stringResource(Res.string.import_stat_invalid),
                color = invalidColor,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
        ) {
            if (counts.total == 0) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.outlineVariant))
            } else {
                listOf(
                    counts.valid to Green,
                    counts.duplicates to duplicateColor,
                    counts.invalid to invalidColor,
                )
                    .forEach { (count, color) ->
                        if (count > 0) {
                            Box(
                                modifier =
                                    Modifier
                                        .weight(count.toFloat())
                                        .fillMaxHeight()
                                        .background(color),
                            )
                        }
                    }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TypeChip(label = stringResource(Res.string.import_summary_buy), count = counts.buy, color = buyColor)
            TypeChip(label = stringResource(Res.string.import_summary_sell), count = counts.sell, color = sellColor)
            TypeChip(
                label = stringResource(Res.string.import_summary_dividend),
                count = counts.dividend,
                color = invalidColor,
            )
        }

        if (counts.duplicates > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            NoticeRow(
                text =
                    stringResource(Res.string.import_duplicate_count, counts.duplicates) +
                        " · " +
                        stringResource(Res.string.import_dup_skipped),
                color = duplicateColor,
            )
        }
        if (counts.invalid > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            NoticeRow(
                text = stringResource(Res.string.import_invalid_notice, counts.invalid),
                color = invalidColor,
            )
        }
    }
}

@Composable
private fun SummaryStat(
    value: Int,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$value",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeChip(
    label: String,
    count: Int,
    color: Color,
) {
    Row(
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(color.copy(alpha = 0.09f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
    }
}

@Composable
private fun NoticeRow(
    text: String,
    color: Color,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(color.copy(alpha = 0.06f))
                .border(1.dp, color.copy(alpha = 0.22f), MaterialTheme.shapes.small)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_info),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = color,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ImportBulkRow(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onAction),
        )
    }
}

@Composable
internal fun ImportUndoBar(
    count: Int,
    onUndo: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.import_removed_toast, count),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(Res.string.import_undo),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onUndo),
        )
    }
}

@Composable
internal fun ImportRowCard(
    row: CsvRow,
    item: TransactionDisplayItem,
    duplicateSource: DuplicateSource?,
    onRemove: (() -> Unit)? = null,
) {
    val status = row.status
    val name = item.name.ifBlank { item.code }
    val timeZone = LocalCurrentTimeZone.current
    val amountText =
        if (status == RowStatus.INVALID) {
            "—"
        } else {
            "${item.type.cashSign()}${item.amount.formatLocalized()}"
        }
    val borderColor =
        when (status) {
            RowStatus.DUPLICATE -> MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
            RowStatus.INVALID -> MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
            RowStatus.VALID -> MaterialTheme.colorScheme.outlineVariant
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, borderColor, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TransactionTypeBadge(type = item.type)
                    if (status == RowStatus.DUPLICATE) {
                        StatusPill(
                            label = stringResource(Res.string.import_status_duplicate),
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (status == RowStatus.INVALID) {
                        StatusPill(
                            label = stringResource(Res.string.import_status_invalid),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${item.code} · ${formatTradeDate(row.tradeDateMs, timeZone)}",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color =
                        if (status == RowStatus.INVALID) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            item.type.displayColor()
                        },
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        stringResource(
                            when {
                                status == RowStatus.INVALID -> Res.string.import_not_imported
                                else -> Res.string.import_amount_label
                            },
                        ),
                    fontSize = 8.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text =
                    when (status) {
                        RowStatus.DUPLICATE -> {
                            val sourceText =
                                duplicateSource?.let { importDuplicateSourceText(it) }
                                    ?: stringResource(Res.string.import_dup_skipped)
                            "$sourceText · ${stringResource(Res.string.import_dup_skipped)}"
                        }

                        RowStatus.INVALID -> {
                            importReasonText(row.invalidReason)
                        }

                        RowStatus.VALID -> {
                            stringResource(Res.string.import_quantity_price, row.quantity.formatShares(), row.price.formatLocalized())
                        }
                    },
                fontSize = 10.sp,
                lineHeight = 14.sp,
                color =
                    when (status) {
                        RowStatus.DUPLICATE -> MaterialTheme.colorScheme.error
                        RowStatus.INVALID -> MaterialTheme.colorScheme.primary
                        RowStatus.VALID -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onRemove != null) {
                ActionText(
                    label = stringResource(Res.string.import_remove),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onRemove,
                )
            }
        }
    }
}

@Composable
private fun ActionText(
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier =
            Modifier
                .padding(start = 12.dp)
                .clickable(onClick = onClick),
    )
}

@Composable
private fun StatusPill(
    label: String,
    color: Color,
) {
    Text(
        text = label,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(color.copy(alpha = 0.12f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
        fontSize = 8.sp,
        fontWeight = FontWeight.ExtraBold,
        color = color,
    )
}

@Composable
internal fun ImportDock(
    counts: ImportCounts,
    isImporting: Boolean,
    writeError: Boolean,
    modifier: Modifier = Modifier,
    onImport: () -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Column(
            modifier =
                Modifier.padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            stringResource(
                                if (isImporting) {
                                    Res.string.import_footer_importing
                                } else {
                                    Res.string.import_footer_will_import
                                },
                            ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = footerSubtitle(counts),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${counts.importable}",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        color =
                            if (counts.importable > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(Res.string.import_footer_unit),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            PrimaryButton(
                label =
                    stringResource(
                        if (isImporting) Res.string.import_footer_writing else Res.string.import_footer_import,
                    ),
                modifier = Modifier.fillMaxWidth(),
                enabled = counts.importable > 0 && !isImporting,
                height = 48.dp,
                onClick = onImport,
            )
            if (writeError) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.import_write_error),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun footerSubtitle(counts: ImportCounts): String {
    if (counts.importable == 0) return stringResource(Res.string.import_footer_empty)
    if (counts.duplicates == 0 && counts.invalid == 0) {
        return stringResource(Res.string.import_footer_all_valid)
    }
    val parts =
        buildList {
            if (counts.duplicates > 0) {
                add(stringResource(Res.string.import_footer_skipped, counts.duplicates))
            }
            if (counts.invalid > 0) {
                add(stringResource(Res.string.import_footer_invalid, counts.invalid))
            }
        }
    return parts.joinToString(" · ")
}

@Composable
internal fun ImportResultContent(
    result: ImportResult,
    onViewTransactions: () -> Unit,
    onReimport: () -> Unit,
) {
    val buyColor = TransactionType.BUY.displayColor()
    val sellColor = TransactionType.SELL.displayColor()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Green.copy(alpha = 0.12f))
                    .border(1.dp, Green.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_check_circle),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = Green,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.import_success_msg, result.imported),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            ResultStat(
                value = result.buy,
                label = stringResource(Res.string.import_summary_buy),
                color = buyColor,
                modifier = Modifier.weight(1f),
            )
            ResultStat(
                value = result.sell,
                label = stringResource(Res.string.import_summary_sell),
                color = sellColor,
                modifier = Modifier.weight(1f),
            )
            ResultStat(
                value = result.dividend,
                label = stringResource(Res.string.import_summary_dividend),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (result.skippedDuplicates > 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_skipped, result.skippedDuplicates),
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (result.invalid > 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_invalid, result.invalid),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (result.skippedDuplicates == 0 && result.invalid == 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_all_processed),
                color = Green,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        PrimaryButton(
            label = stringResource(Res.string.import_done_transactions),
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
            onClick = onViewTransactions,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(
            label = stringResource(Res.string.import_done_again),
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
            onClick = onReimport,
        )
    }
}

@Composable
private fun ResultStat(
    value: Int,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "$value",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResultMetaRow(
    text: String,
    color: Color,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ImportLeaveDialog(
    onContinue: () -> Unit,
    onDiscard: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 24.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.extraLarge,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(Res.string.import_leave_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.import_leave_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    label = stringResource(Res.string.import_leave_continue),
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                    onClick = onContinue,
                )
                PrimaryButton(
                    label = stringResource(Res.string.import_leave_discard),
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error,
                    height = 44.dp,
                    onClick = onDiscard,
                )
            }
        }
    }
}
