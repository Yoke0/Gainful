@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import com.yoke.gainful.feature.settings.util.CsvColumnMap
import com.yoke.gainful.feature.settings.util.CsvRow
import com.yoke.gainful.feature.settings.util.RowStatus
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.TransactionDisplayItem
import com.yoke.gainful.ui.TransactionTypeBadge
import com.yoke.gainful.ui.cashSign
import com.yoke.gainful.ui.displayColor
import com.yoke.gainful.ui.formatShares
import gainful.core.designsystem.generated.resources.ic_check_circle
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_info
import gainful.core.designsystem.generated.resources.ic_upload
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_change_file
import gainful.feature.settings.generated.resources.import_dividend_entry
import gainful.feature.settings.generated.resources.import_done_again
import gainful.feature.settings.generated.resources.import_done_all_processed
import gainful.feature.settings.generated.resources.import_done_invalid
import gainful.feature.settings.generated.resources.import_done_skipped
import gainful.feature.settings.generated.resources.import_done_transactions
import gainful.feature.settings.generated.resources.import_empty_valid_hint
import gainful.feature.settings.generated.resources.import_entry_browse
import gainful.feature.settings.generated.resources.import_entry_footnote
import gainful.feature.settings.generated.resources.import_entry_guide
import gainful.feature.settings.generated.resources.import_entry_hint
import gainful.feature.settings.generated.resources.import_entry_pick
import gainful.feature.settings.generated.resources.import_entry_template
import gainful.feature.settings.generated.resources.import_error_format_body
import gainful.feature.settings.generated.resources.import_error_format_title
import gainful.feature.settings.generated.resources.import_error_missing_body
import gainful.feature.settings.generated.resources.import_error_missing_title
import gainful.feature.settings.generated.resources.import_error_read_body
import gainful.feature.settings.generated.resources.import_error_read_title
import gainful.feature.settings.generated.resources.import_error_view_guide
import gainful.feature.settings.generated.resources.import_file_meta
import gainful.feature.settings.generated.resources.import_file_pick_failed
import gainful.feature.settings.generated.resources.import_footer_all_valid
import gainful.feature.settings.generated.resources.import_footer_empty
import gainful.feature.settings.generated.resources.import_footer_import_count
import gainful.feature.settings.generated.resources.import_footer_importing
import gainful.feature.settings.generated.resources.import_footer_keep_one
import gainful.feature.settings.generated.resources.import_footer_retry_count
import gainful.feature.settings.generated.resources.import_footer_unit
import gainful.feature.settings.generated.resources.import_footer_writing_count
import gainful.feature.settings.generated.resources.import_issue_both
import gainful.feature.settings.generated.resources.import_issue_duplicate
import gainful.feature.settings.generated.resources.import_issue_invalid
import gainful.feature.settings.generated.resources.import_leave_body
import gainful.feature.settings.generated.resources.import_leave_continue
import gainful.feature.settings.generated.resources.import_leave_discard
import gainful.feature.settings.generated.resources.import_leave_title
import gainful.feature.settings.generated.resources.import_quantity_price
import gainful.feature.settings.generated.resources.import_recent_empty_meta
import gainful.feature.settings.generated.resources.import_recent_empty_title
import gainful.feature.settings.generated.resources.import_recent_meta
import gainful.feature.settings.generated.resources.import_recent_success
import gainful.feature.settings.generated.resources.import_recent_title
import gainful.feature.settings.generated.resources.import_remove
import gainful.feature.settings.generated.resources.import_removed_toast
import gainful.feature.settings.generated.resources.import_reselect
import gainful.feature.settings.generated.resources.import_result_hint
import gainful.feature.settings.generated.resources.import_result_just_now
import gainful.feature.settings.generated.resources.import_review_importable
import gainful.feature.settings.generated.resources.import_review_view
import gainful.feature.settings.generated.resources.import_section_collapsed
import gainful.feature.settings.generated.resources.import_section_expanded
import gainful.feature.settings.generated.resources.import_status_duplicate
import gainful.feature.settings.generated.resources.import_status_invalid
import gainful.feature.settings.generated.resources.import_step_done
import gainful.feature.settings.generated.resources.import_step_pick
import gainful.feature.settings.generated.resources.import_step_preview
import gainful.feature.settings.generated.resources.import_success_msg
import gainful.feature.settings.generated.resources.import_summary_buy
import gainful.feature.settings.generated.resources.import_summary_dividend
import gainful.feature.settings.generated.resources.import_summary_sell
import gainful.feature.settings.generated.resources.import_template_save_failed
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
    parseError: ImportParseError?,
    parseErrorFileName: String?,
    lastImport: LastImportSummary,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPick: () -> Unit,
    onTemplate: () -> Unit,
    onOpenGuide: () -> Unit,
    filePickError: Boolean = false,
    templateSaveError: Boolean = false,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 12.dp),
    ) {
        if (filePickError) {
            Text(
                text = stringResource(Res.string.import_file_pick_failed),
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (templateSaveError) {
            Text(
                text = stringResource(Res.string.import_template_save_failed),
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (parseError != null) {
            ImportErrorCard(
                parseError = parseError,
                fileName = parseErrorFileName.orEmpty(),
                onPick = onPick,
                onTemplate = onTemplate,
                onOpenGuide = onOpenGuide,
            )
        } else {
            ImportDropzone(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onPick = onPick,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = stringResource(Res.string.import_entry_template),
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                    onClick = onTemplate,
                )
                SecondaryButton(
                    label = stringResource(Res.string.import_entry_guide),
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                    onClick = onOpenGuide,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        ImportRecentCard(lastImport = lastImport)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.import_entry_footnote),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ImportDropzone(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onPick: () -> Unit,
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
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .dashedBorder(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                    cornerRadius = 16.dp,
                ).clickable(role = Role.Button, onClick = onPick)
                .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .then(iconModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_upload),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(Res.string.import_entry_pick),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(Res.string.import_entry_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(Res.string.import_entry_browse),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ImportErrorCard(
    parseError: ImportParseError,
    fileName: String,
    onPick: () -> Unit,
    onTemplate: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val title: String
    val body: String
    val columns: List<String>
    val secondaryLabel: String?
    val secondaryAction: (() -> Unit)?
    val showGuideLink: Boolean

    when (parseError) {
        is ImportParseError.MissingColumns -> {
            title = stringResource(Res.string.import_error_missing_title, parseError.columns.size)
            body = stringResource(Res.string.import_error_missing_body, fileName)
            columns = parseError.columns
            secondaryLabel = stringResource(Res.string.import_entry_template)
            secondaryAction = onTemplate
            showGuideLink = true
        }

        ImportParseError.Format -> {
            title = stringResource(Res.string.import_error_format_title)
            body = stringResource(Res.string.import_error_format_body, fileName)
            columns = emptyList()
            secondaryLabel = stringResource(Res.string.import_entry_guide)
            secondaryAction = onOpenGuide
            showGuideLink = false
        }

        ImportParseError.ReadExisting -> {
            title = stringResource(Res.string.import_error_read_title)
            body = stringResource(Res.string.import_error_read_body)
            columns = emptyList()
            secondaryLabel = null
            secondaryAction = null
            showGuideLink = false
        }
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.06f))
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f), MaterialTheme.shapes.large)
                .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_info),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (columns.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    columns.forEach { column ->
                        Text(
                            text = column,
                            modifier =
                                Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                                        MaterialTheme.shapes.extraSmall,
                                    ).padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrimaryButton(
                    label = stringResource(Res.string.import_reselect),
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                    onClick = onPick,
                )
                if (secondaryLabel != null && secondaryAction != null) {
                    SecondaryButton(
                        label = secondaryLabel,
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                        onClick = secondaryAction,
                    )
                }
            }
            if (showGuideLink) {
                Text(
                    text = stringResource(Res.string.import_error_view_guide),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onOpenGuide),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ImportRecentCard(lastImport: LastImportSummary) {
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
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "CSV",
                    style = MaterialTheme.typography.labelSmall,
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
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ImportFileCard(
    preview: CsvPreviewData,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onPickFile: () -> Unit,
) {
    val badgeModifier =
        if (sharedTransitionScope != null && animatedVisibilityScope != null) {
            with(sharedTransitionScope) {
                Modifier.sharedElement(
                    sharedContentState = rememberSharedContentState("import-file-icon"),
                    animatedVisibilityScope = animatedVisibilityScope,
                )
            }
        } else {
            Modifier
        }

    Row(
        modifier =
            modifier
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
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .then(badgeModifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "CSV",
                style = MaterialTheme.typography.labelSmall,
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
            color =
                if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
            modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onPickFile),
        )
    }
}

@Composable
internal fun ImportReviewCard(
    counts: ImportCounts,
    onShowProblems: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasProblems = counts.duplicates > 0 || counts.invalid > 0
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.import_review_importable),
                    modifier = Modifier.padding(bottom = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${counts.importable}",
                    style = MaterialTheme.typography.displaySmall,
                    fontFamily = FontFamily.Monospace,
                    color = Green,
                )
                Text(
                    text = stringResource(Res.string.import_footer_unit),
                    modifier = Modifier.padding(bottom = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ImportTypeSummary(counts = counts, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (hasProblems) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                        .clickable(role = Role.Button, onClick = onShowProblems)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ImportIssueDots(counts = counts)
                Text(
                    text = importIssueSummary(counts),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.import_review_view),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(Green.copy(alpha = 0.06f))
                        .border(1.dp, Green.copy(alpha = 0.24f), MaterialTheme.shapes.small)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Green),
                )
                Text(
                    text = importIssueSummary(counts),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ImportTypeSummary(
    counts: ImportCounts,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "${stringResource(Res.string.import_summary_buy)} ${counts.buy}",
            style = MaterialTheme.typography.labelSmall,
            color = TransactionType.BUY.displayColor(),
        )
        Text(
            text = "·",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${stringResource(Res.string.import_summary_sell)} ${counts.sell}",
            style = MaterialTheme.typography.labelSmall,
            color = TransactionType.SELL.displayColor(),
        )
        Text(
            text = "·",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "${stringResource(Res.string.import_summary_dividend)} ${counts.dividend}",
            style = MaterialTheme.typography.labelSmall,
            color = TransactionType.DIVIDEND.displayColor(),
        )
    }
}

@Composable
private fun ImportIssueDots(counts: ImportCounts) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (counts.duplicates > 0) {
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
            )
        }
        if (counts.invalid > 0) {
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
internal fun importIssueSummary(counts: ImportCounts): String =
    when {
        counts.duplicates > 0 && counts.invalid > 0 -> {
            stringResource(Res.string.import_issue_both, counts.duplicates, counts.invalid)
        }

        counts.duplicates > 0 -> {
            stringResource(Res.string.import_issue_duplicate, counts.duplicates)
        }

        counts.invalid > 0 -> {
            stringResource(Res.string.import_issue_invalid, counts.invalid)
        }

        else -> {
            stringResource(Res.string.import_footer_all_valid)
        }
    }

@Composable
internal fun ImportGroupHeader(
    title: String,
    count: Int,
    dotColor: Color,
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val stateText =
        if (expanded != null) {
            stringResource(
                if (expanded) Res.string.import_section_expanded else Res.string.import_section_collapsed,
            )
        } else {
            null
        }
    val handleClick = onClick
    val baseModifier = modifier.fillMaxWidth()
    val rowModifier =
        if (handleClick != null) {
            baseModifier
                .clickable(role = Role.Button, onClick = handleClick)
                .semantics {
                    if (stateText != null) {
                        stateDescription = stateText
                    }
                }
        } else {
            baseModifier
        }

    Row(
        modifier = rowModifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded != null) {
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                painter =
                    painterResource(
                        if (expanded) {
                            DsRes.drawable.ic_chevron_down
                        } else {
                            DsRes.drawable.ic_chevron_right
                        },
                    ),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ImportValidEmptyState() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.4f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_info),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
        Text(
            text = stringResource(Res.string.import_footer_empty),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(Res.string.import_empty_valid_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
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
            modifier = Modifier.clickable(role = Role.Button, onClick = onUndo),
        )
    }
}

@Composable
internal fun ImportRowCard(
    row: CsvRow,
    item: TransactionDisplayItem,
    duplicateSource: DuplicateSource?,
    columnMap: CsvColumnMap,
    onRemove: (() -> Unit)? = null,
) {
    val status = row.status
    val raw = row.raw
    val code = item.code.ifBlank { raw.getOrNull(columnMap.codeIndex).orEmpty() }
    val dateText =
        if (row.tradeDateMs > 0L) {
            formatTradeDate(row.tradeDateMs, LocalTimeZone.current)
        } else {
            raw.getOrNull(columnMap.dateIndex).orEmpty()
        }
    val name =
        item.name
            .ifBlank { item.code }
            .ifBlank { columnMap.nameIndex?.let { raw.getOrNull(it) }.orEmpty() }
            .ifBlank { code }
    val metaText =
        listOf(code, dateText)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "—" }
    val invalidTypeLabel =
        if (status == RowStatus.INVALID) {
            columnMap.typeIndex?.let { raw.getOrNull(it)?.takeIf { value -> value.isNotBlank() } }
        } else {
            null
        }
    val amountText =
        if (status == RowStatus.INVALID) {
            "—"
        } else {
            "${item.type.cashSign()}${item.amount.formatLocalized()}"
        }
    val amountColor =
        if (status == RowStatus.VALID) {
            item.type.displayColor()
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val reasonText =
        when (status) {
            RowStatus.DUPLICATE -> duplicateSource?.let { importDuplicateSourceText(it) }
            RowStatus.INVALID -> importReasonText(row.invalidReason)
            RowStatus.VALID -> null
        }
    val reasonColor =
        when (status) {
            RowStatus.DUPLICATE -> MaterialTheme.colorScheme.error
            RowStatus.INVALID -> MaterialTheme.colorScheme.primary
            RowStatus.VALID -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (invalidTypeLabel != null) {
                    StatusPill(
                        label = invalidTypeLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (status != RowStatus.INVALID) {
                    TransactionTypeBadge(type = item.type)
                }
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
            Text(
                text = metaText,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (status == RowStatus.VALID) {
                Text(
                    text =
                        if (item.type == TransactionType.DIVIDEND) {
                            stringResource(Res.string.import_dividend_entry)
                        } else {
                            stringResource(
                                Res.string.import_quantity_price,
                                row.quantity.formatShares(),
                                row.price.formatLocalized(),
                            )
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (reasonText != null) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_info),
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = reasonColor,
                    )
                    Text(
                        text = reasonText,
                        style = MaterialTheme.typography.labelSmall,
                        color = reasonColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Column(
            modifier = Modifier.widthIn(min = 88.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                color = amountColor,
                maxLines = 1,
            )
            if (onRemove != null) {
                Text(
                    text = stringResource(Res.string.import_remove),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onRemove),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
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
                .padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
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
    val showWriteError = writeError && counts.importable > 0
    val isErrorNote = showWriteError && !isImporting
    val note =
        when {
            isImporting -> stringResource(Res.string.import_footer_importing)
            counts.importable == 0 -> stringResource(Res.string.import_footer_keep_one)
            showWriteError -> stringResource(Res.string.import_write_error)
            counts.duplicates > 0 || counts.invalid > 0 -> importIssueSummary(counts)
            else -> stringResource(Res.string.import_footer_all_valid)
        }
    val label =
        when {
            isImporting -> stringResource(Res.string.import_footer_writing_count, counts.importable)
            showWriteError -> stringResource(Res.string.import_footer_retry_count, counts.importable)
            else -> stringResource(Res.string.import_footer_import_count, counts.importable)
        }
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
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (isErrorNote) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
            Spacer(modifier = Modifier.height(8.dp))
            PrimaryButton(
                label = label,
                modifier = Modifier.fillMaxWidth(),
                enabled = counts.importable > 0 && !isImporting,
                height = 48.dp,
                onClick = onImport,
            )
        }
    }
}

@Composable
internal fun ImportResultContent(
    result: ImportResult,
    onViewTransactions: () -> Unit,
    onReimport: () -> Unit,
) {
    val buyColor = TransactionType.BUY.displayColor()
    val sellColor = TransactionType.SELL.displayColor()
    val dividendColor = TransactionType.DIVIDEND.displayColor()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Green.copy(alpha = 0.12f))
                        .border(1.dp, Green.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_check_circle),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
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
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${result.fileName} · ${stringResource(Res.string.import_result_just_now)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                ) {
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
                        color = dividendColor,
                        modifier = Modifier.weight(1f),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (result.skippedDuplicates > 0) {
                        ResultMetaRow(
                            text = stringResource(Res.string.import_done_skipped, result.skippedDuplicates),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (result.invalid > 0) {
                        ResultMetaRow(
                            text = stringResource(Res.string.import_done_invalid, result.invalid),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (result.skippedDuplicates == 0 && result.invalid == 0) {
                        ResultMetaRow(
                            text = stringResource(Res.string.import_done_all_processed),
                            color = Green,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.import_result_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrimaryButton(
                label = stringResource(Res.string.import_done_transactions),
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
                onClick = onViewTransactions,
            )
            SecondaryButton(
                label = stringResource(Res.string.import_done_again),
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp,
                onClick = onReimport,
            )
        }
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
        modifier = modifier,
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
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    ).clickable(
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

private fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    cornerRadius: Dp,
): Modifier =
    drawBehind {
        drawRoundRect(
            color = color,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(cornerRadius.toPx()),
            style =
                Stroke(
                    width = width.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                ),
        )
    }
