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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.GainGreen
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GreenDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.feature.settings.model.DuplicateSource
import com.yoke.gainful.feature.settings.model.ImportCounts
import com.yoke.gainful.feature.settings.model.ImportParseError
import com.yoke.gainful.feature.settings.model.ImportResult
import com.yoke.gainful.feature.settings.util.CsvRow
import com.yoke.gainful.feature.settings.util.RowStatus
import com.yoke.gainful.model.LastImportSummary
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
                .padding(top = 4.dp, bottom = 10.dp)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 1f..3f) },
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEachIndexed { index, label ->
                val number = index + 1
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color =
                        when {
                            number < step -> GainGreen
                            number == step -> Gold
                            else -> TextMuted
                        },
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) { index ->
                val number = index + 1
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    number < step -> GainGreen.copy(alpha = 0.55f)
                                    number == step -> Gold
                                    else -> Border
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
                .padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 12.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Surface)
                    .border(1.dp, Border, RoundedCornerShape(10.dp))
                    .clickable(enabled = !isParsing, onClick = onPick)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Card)
                        .border(1.dp, Border, RoundedCornerShape(10.dp))
                        .then(iconModifier),
                contentAlignment = Alignment.Center,
            ) {
                if (isParsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Gold,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_upload),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = Gold,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        stringResource(
                            if (isParsing) Res.string.import_entry_parsing else Res.string.import_entry_pick,
                        ),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text =
                        stringResource(
                            if (isParsing) Res.string.import_entry_parsing_hint else Res.string.import_entry_hint,
                        ),
                    fontSize = 9.sp,
                    color = TextMuted,
                )
            }
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = TextMuted,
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
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = GainRed,
            )
        }

        Spacer(modifier = Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(
                label = stringResource(Res.string.import_entry_template),
                modifier = Modifier.weight(1f),
                height = 44.dp,
                fontSize = 12.sp,
                shape = RoundedCornerShape(10.dp),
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
                fontSize = 12.sp,
                shape = RoundedCornerShape(10.dp),
                onClick = onToggleGuide,
            )
        }

        AnimatedVisibility(visible = guideExpanded) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 9.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(Surface)
                        .border(1.dp, Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(width = 34.dp, height = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Card)
                            .border(1.dp, Border, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "CSV",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = Gold,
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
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
                        fontSize = 9.sp,
                        color = TextMuted,
                    )
                }
                if (lastImport.at > 0) {
                    Text(
                        text = stringResource(Res.string.import_recent_success),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = GainGreen,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(Res.string.import_entry_footnote),
            fontSize = 9.sp,
            lineHeight = 15.sp,
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 1.dp),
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
            color = TextMuted,
            modifier = Modifier.width(42.dp),
        )
        Text(
            text = value,
            fontSize = 9.sp,
            lineHeight = 15.sp,
            color = TextSecondary,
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
                .clip(RoundedCornerShape(10.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 35.dp, height = 39.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Card)
                    .border(1.dp, Border, RoundedCornerShape(8.dp))
                    .then(badgeModifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "CSV",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Gold,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preview.fileName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text =
                    stringResource(
                        Res.string.import_file_meta,
                        formatFileSize(preview.fileSizeBytes),
                        preview.totalCount,
                    ),
                fontSize = 9.sp,
                color = TextMuted,
            )
        }
        Text(
            text = stringResource(Res.string.import_change_file),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Gold,
            modifier = Modifier.clickable(onClick = onChange),
        )
    }
}

@Composable
internal fun ImportSummaryCard(counts: ImportCounts) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(10.dp))
                .padding(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            SummaryStat(
                value = counts.valid,
                label = stringResource(Res.string.import_stat_valid),
                color = GainGreen,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                value = counts.duplicates,
                label = stringResource(Res.string.import_stat_duplicate),
                color = GainRed,
                modifier = Modifier.weight(1f),
            )
            SummaryStat(
                value = counts.invalid,
                label = stringResource(Res.string.import_stat_invalid),
                color = Gold,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
        ) {
            if (counts.total == 0) {
                Box(modifier = Modifier.fillMaxSize().background(Border))
            } else {
                listOf(counts.valid to GainGreen, counts.duplicates to GainRed, counts.invalid to Gold)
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

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TypeChip(label = stringResource(Res.string.import_summary_buy), count = counts.buy, color = GainRed)
            TypeChip(label = stringResource(Res.string.import_summary_sell), count = counts.sell, color = GainGreen)
            TypeChip(label = stringResource(Res.string.import_summary_dividend), count = counts.dividend, color = Gold)
        }

        if (counts.duplicates > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            NoticeRow(
                text =
                    stringResource(Res.string.import_duplicate_count, counts.duplicates) +
                        " · " +
                        stringResource(Res.string.import_dup_skipped),
                color = GainRed,
            )
        }
        if (counts.invalid > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            NoticeRow(
                text = stringResource(Res.string.import_invalid_notice, counts.invalid),
                color = Gold,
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
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, fontSize = 9.sp, color = TextMuted)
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
                .clip(RoundedCornerShape(5.dp))
                .background(color.copy(alpha = 0.09f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = label, fontSize = 9.sp, color = color)
        Text(
            text = "$count",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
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
                .clip(RoundedCornerShape(7.dp))
                .background(color.copy(alpha = 0.06f))
                .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_info),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = color,
        )
        Text(
            text = text,
            fontSize = 9.sp,
            lineHeight = 13.sp,
            color = TextSecondary,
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
                .clip(RoundedCornerShape(7.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            fontSize = 9.sp,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionLabel,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Gold,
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
                .clip(RoundedCornerShape(8.dp))
                .background(Card)
                .border(1.dp, Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.import_removed_toast, count),
            fontSize = 10.sp,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(Res.string.import_undo),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Gold,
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
    val amountText =
        if (status == RowStatus.INVALID) {
            "—"
        } else {
            "${item.type.cashSign()}${item.amount.formatLocalized()}"
        }
    val borderColor =
        when (status) {
            RowStatus.DUPLICATE -> GainRed.copy(alpha = 0.38f)
            RowStatus.INVALID -> Gold.copy(alpha = 0.42f)
            RowStatus.VALID -> Border
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Surface)
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp),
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
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TransactionTypeBadge(type = item.type)
                    if (status == RowStatus.DUPLICATE) {
                        StatusPill(
                            label = stringResource(Res.string.import_status_duplicate),
                            color = GainRed,
                        )
                    } else if (status == RowStatus.INVALID) {
                        StatusPill(
                            label = stringResource(Res.string.import_status_invalid),
                            color = Gold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${item.code} · ${formatTradeDate(row.tradeDateMs)}",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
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
                    color = if (status == RowStatus.INVALID) TextMuted else item.type.displayColor(),
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text =
                        stringResource(
                            when {
                                status == RowStatus.INVALID -> Res.string.import_not_imported
                                else -> Res.string.import_amount_label
                            },
                        ),
                    fontSize = 8.5.sp,
                    color = TextMuted,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.64f)),
        )
        Spacer(modifier = Modifier.height(7.dp))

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
                        RowStatus.DUPLICATE -> GainRed
                        RowStatus.INVALID -> Gold
                        RowStatus.VALID -> TextSecondary
                    },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onRemove != null) {
                ActionText(label = stringResource(Res.string.import_remove), color = TextMuted, onClick = onRemove)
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
                .padding(start = 10.dp)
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
                .clip(RoundedCornerShape(3.dp))
                .background(color.copy(alpha = 0.12f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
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
    Column(modifier = modifier.fillMaxWidth().background(Background).navigationBarsPadding()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border.copy(alpha = 0.64f)),
        )
        Column(
            modifier =
                Modifier.padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = 10.dp,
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = footerSubtitle(counts),
                        fontSize = 9.sp,
                        color = TextMuted,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${counts.importable}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (counts.importable > 0) Gold else TextMuted,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = stringResource(Res.string.import_footer_unit),
                        fontSize = 9.sp,
                        color = TextMuted,
                        modifier = Modifier.padding(bottom = 2.dp),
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
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                onClick = onImport,
            )
            if (writeError) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.import_write_error),
                    fontSize = 10.sp,
                    color = GainRed,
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
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(GreenDim)
                    .border(1.dp, GainGreen.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_check_circle),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = GainGreen,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.import_success_msg, result.imported),
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            ResultStat(
                value = result.buy,
                label = stringResource(Res.string.import_summary_buy),
                color = GainRed,
                modifier = Modifier.weight(1f),
            )
            ResultStat(
                value = result.sell,
                label = stringResource(Res.string.import_summary_sell),
                color = GainGreen,
                modifier = Modifier.weight(1f),
            )
            ResultStat(
                value = result.dividend,
                label = stringResource(Res.string.import_summary_dividend),
                color = Gold,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (result.skippedDuplicates > 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_skipped, result.skippedDuplicates),
                color = GainRed,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (result.invalid > 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_invalid, result.invalid),
                color = Gold,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (result.skippedDuplicates == 0 && result.invalid == 0) {
            ResultMetaRow(
                text = stringResource(Res.string.import_done_all_processed),
                color = GainGreen,
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        PrimaryButton(
            label = stringResource(Res.string.import_done_transactions),
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            onClick = onViewTransactions,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SecondaryButton(
            label = stringResource(Res.string.import_done_again),
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
            fontSize = 14.sp,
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
                .clip(RoundedCornerShape(10.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(10.dp))
                .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "$value",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, fontSize = 9.sp, color = TextMuted)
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
                .clip(RoundedCornerShape(8.dp))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 9.dp),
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
            fontSize = 10.sp,
            color = TextSecondary,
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
                .background(Color.Black.copy(alpha = 0.55f))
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(Card)
                    .border(1.dp, Border, RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(Res.string.import_leave_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(Res.string.import_leave_body),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    label = stringResource(Res.string.import_leave_continue),
                    modifier = Modifier.weight(1f),
                    height = 44.dp,
                    fontSize = 13.sp,
                    onClick = onContinue,
                )
                PrimaryButton(
                    label = stringResource(Res.string.import_leave_discard),
                    modifier = Modifier.weight(1f),
                    color = GainRed,
                    height = 44.dp,
                    fontSize = 13.sp,
                    onClick = onDiscard,
                )
            }
        }
    }
}
