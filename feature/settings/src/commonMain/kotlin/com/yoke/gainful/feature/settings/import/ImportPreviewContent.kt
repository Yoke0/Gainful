@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulFilterChip
import com.yoke.gainful.designsystem.components.GainfulSectionHeading
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.feature.settings.model.ImportFilter
import com.yoke.gainful.ui.TransactionDisplayItem
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_bulk_remove_all
import gainful.feature.settings.generated.resources.import_dup_skipped
import gainful.feature.settings.generated.resources.import_duplicate_count
import gainful.feature.settings.generated.resources.import_empty_filtered
import gainful.feature.settings.generated.resources.import_filter_all
import gainful.feature.settings.generated.resources.import_filter_duplicate
import gainful.feature.settings.generated.resources.import_filter_invalid
import gainful.feature.settings.generated.resources.import_filter_valid
import gainful.feature.settings.generated.resources.import_invalid_notice
import gainful.feature.settings.generated.resources.import_rows_count
import gainful.feature.settings.generated.resources.import_rows_total
import gainful.feature.settings.generated.resources.import_section_rows
import gainful.feature.settings.generated.resources.import_section_summary
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun ImportPreviewContent(
    preview: CsvPreviewData,
    displayItems: List<TransactionDisplayItem>,
    filter: ImportFilter,
    isImporting: Boolean,
    writeError: Boolean,
    undoVisible: Boolean,
    undoCount: Int,
    timeZone: TimeZone,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onFilterChange: (ImportFilter) -> Unit,
    onChangeFile: () -> Unit,
    onImport: () -> Unit,
    onRemove: (Int) -> Unit,
    onRemoveAll: (ImportFilter) -> Unit,
    onUndo: () -> Unit,
) {
    val counts = remember(preview, filter) { preview.counts() }
    val rows = remember(preview, filter) { preview.visibleRows(filter) }
    var dockHeightPx by remember { mutableIntStateOf(0) }
    val dockHeight = with(LocalDensity.current) { dockHeightPx.toDp() }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = 8.dp,
                    bottom = dockHeight + 32.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                ImportFileCard(
                    preview = preview,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onChange = onChangeFile,
                )
            }

            item {
                GainfulSectionHeading(
                    title = stringResource(Res.string.import_section_summary),
                    meta = stringResource(Res.string.import_rows_total, preview.totalCount),
                ) {
                    ImportSummaryCard(counts = counts)
                }
            }

            item {
                GainfulSectionHeading(
                    title = stringResource(Res.string.import_section_rows),
                    meta = stringResource(Res.string.import_rows_count, rows.size),
                ) {
                    Column {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GainfulFilterChip(
                                label = stringResource(Res.string.import_filter_all),
                                count = counts.total,
                                isSelected = filter == ImportFilter.ALL,
                                onClick = { onFilterChange(ImportFilter.ALL) },
                            )
                            GainfulFilterChip(
                                label = stringResource(Res.string.import_filter_valid),
                                count = counts.valid,
                                isSelected = filter == ImportFilter.VALID,
                                onClick = { onFilterChange(ImportFilter.VALID) },
                            )
                            GainfulFilterChip(
                                label = stringResource(Res.string.import_filter_duplicate),
                                count = counts.duplicates,
                                isSelected = filter == ImportFilter.DUPLICATE,
                                onClick = { onFilterChange(ImportFilter.DUPLICATE) },
                            )
                            GainfulFilterChip(
                                label = stringResource(Res.string.import_filter_invalid),
                                count = counts.invalid,
                                isSelected = filter == ImportFilter.INVALID,
                                onClick = { onFilterChange(ImportFilter.INVALID) },
                            )
                        }
                        if (!isImporting && filter == ImportFilter.DUPLICATE && counts.duplicates > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ImportBulkRow(
                                text =
                                    stringResource(Res.string.import_duplicate_count, counts.duplicates) +
                                        " · " +
                                        stringResource(Res.string.import_dup_skipped),
                                actionLabel = stringResource(Res.string.import_bulk_remove_all),
                                onAction = { onRemoveAll(ImportFilter.DUPLICATE) },
                            )
                        } else if (!isImporting && filter == ImportFilter.INVALID && counts.invalid > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            ImportBulkRow(
                                text = stringResource(Res.string.import_invalid_notice, counts.invalid),
                                actionLabel = stringResource(Res.string.import_bulk_remove_all),
                                onAction = { onRemoveAll(ImportFilter.INVALID) },
                            )
                        }
                    }
                }
            }

            if (rows.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.import_empty_filtered),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(
                    items = rows,
                    key = { it.index },
                    contentType = { "import-row" },
                ) { indexed ->
                    val item = displayItems.getOrNull(indexed.index) ?: return@items
                    ImportRowCard(
                        row = indexed.value,
                        item = item,
                        duplicateSource = preview.duplicateSource(indexed.index),
                        timeZone = timeZone,
                        onRemove =
                            if (isImporting) {
                                null
                            } else {
                                { onRemove(indexed.index) }
                            },
                    )
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = dockHeight)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, MaterialTheme.colorScheme.surface),
                        ),
                    ),
        )

        AnimatedVisibility(
            visible = undoVisible && !isImporting,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = dockHeight + 8.dp),
        ) {
            ImportUndoBar(count = undoCount, onUndo = onUndo)
        }

        ImportDock(
            counts = counts,
            isImporting = isImporting,
            writeError = writeError,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { dockHeightPx = it.height },
            onImport = onImport,
        )
    }
}
