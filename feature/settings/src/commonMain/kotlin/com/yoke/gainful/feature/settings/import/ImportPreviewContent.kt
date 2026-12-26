@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.theme.Green
import com.yoke.gainful.feature.settings.model.CsvPreviewData
import com.yoke.gainful.ui.TransactionDisplayItem
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_file_pick_failed
import gainful.feature.settings.generated.resources.import_footer_will_import
import gainful.feature.settings.generated.resources.import_section_not_imported
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ImportPreviewContent(
    preview: CsvPreviewData,
    displayItems: List<TransactionDisplayItem>,
    problemsExpanded: Boolean,
    isImporting: Boolean,
    writeError: Boolean,
    undoVisible: Boolean,
    undoCount: Int,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onPickFile: () -> Unit,
    onSetProblemsExpanded: (Boolean) -> Unit,
    onImport: () -> Unit,
    onRemove: (Int) -> Unit,
    onUndo: () -> Unit,
    filePickError: Boolean = false,
) {
    val counts = remember(preview) { preview.counts() }
    val validRows = remember(preview) { preview.validRows() }
    val problemRows = remember(preview) { preview.problemRows() }
    val problemHeaderIndex = 3 + maxOf(validRows.size, 1)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var dockHeightPx by remember { mutableIntStateOf(0) }
    val dockHeight = with(LocalDensity.current) { dockHeightPx.toDp() }
    val showProblems = {
        if (!isImporting) {
            onSetProblemsExpanded(true)
            if (problemRows.isNotEmpty()) {
                scope.launch {
                    listState.animateScrollToItem(problemHeaderIndex)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 24.dp,
                    end = 24.dp,
                    top = 8.dp,
                    bottom = dockHeight + 32.dp,
                ),
        ) {
            item(key = "file-card") {
                Column {
                    if (filePickError) {
                        Text(
                            text = stringResource(Res.string.import_file_pick_failed),
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    ImportFileCard(
                        preview = preview,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        enabled = !isImporting,
                        onPickFile = onPickFile,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            item(key = "review-card") {
                ImportReviewCard(
                    counts = counts,
                    onShowProblems = showProblems,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            item(key = "valid-header") {
                ImportGroupHeader(
                    title = stringResource(Res.string.import_footer_will_import),
                    count = counts.importable,
                    dotColor = Green,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            if (validRows.isEmpty()) {
                item(key = "valid-empty") {
                    ImportValidEmptyState()
                }
            } else {
                items(
                    items = validRows,
                    key = { "valid-${it.index}" },
                    contentType = { "import-row" },
                ) { indexed ->
                    val item = displayItems.getOrNull(indexed.index) ?: return@items
                    val isFirst = indexed.index == validRows.first().index
                    val isLast = indexed.index == validRows.last().index
                    val shape = importRowShape(isFirst = isFirst, isLast = isLast)
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        ImportRowCard(
                            row = indexed.value,
                            item = item,
                            duplicateSource = preview.duplicateSource(indexed.index),
                            columnMap = preview.parseResult.columnMap,
                            onRemove =
                                if (isImporting) {
                                    null
                                } else {
                                    { onRemove(indexed.index) }
                                },
                        )
                        if (!isLast) {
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

            if (problemRows.isNotEmpty()) {
                item(key = "problem-header") {
                    ImportGroupHeader(
                        title = stringResource(Res.string.import_section_not_imported),
                        count = problemRows.size,
                        dotColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 16.dp),
                        expanded = problemsExpanded,
                        onClick = { onSetProblemsExpanded(!problemsExpanded) },
                    )
                }

                if (problemsExpanded) {
                    items(
                        items = problemRows,
                        key = { "problem-${it.index}" },
                        contentType = { "import-problem-row" },
                    ) { indexed ->
                        val item = displayItems.getOrNull(indexed.index) ?: return@items
                        val isFirst = indexed.index == problemRows.first().index
                        val isLast = indexed.index == problemRows.last().index
                        val shape = importRowShape(isFirst = isFirst, isLast = isLast)
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            ImportRowCard(
                                row = indexed.value,
                                item = item,
                                duplicateSource = preview.duplicateSource(indexed.index),
                                columnMap = preview.parseResult.columnMap,
                            )
                            if (!isLast) {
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

private fun importRowShape(
    isFirst: Boolean,
    isLast: Boolean,
): Shape =
    RoundedCornerShape(
        topStart = if (isFirst) 12.dp else 0.dp,
        topEnd = if (isFirst) 12.dp else 0.dp,
        bottomStart = if (isLast) 12.dp else 0.dp,
        bottomEnd = if (isLast) 12.dp else 0.dp,
    )
