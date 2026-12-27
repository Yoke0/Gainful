@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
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
    onPickFile: () -> Unit,
    onSetProblemsExpanded: (Boolean) -> Unit,
    onRemove: (Int) -> Unit,
    filePickError: Boolean = false,
) {
    val counts = remember(preview) { preview.counts() }
    val validRows = remember(preview) { preview.validRows() }
    val problemRows = remember(preview) { preview.problemRows() }
    val scope = rememberCoroutineScope()
    val problemHeaderRequester = remember { BringIntoViewRequester() }
    val showProblems = {
        if (!isImporting) {
            onSetProblemsExpanded(true)
            if (problemRows.isNotEmpty()) {
                scope.launch {
                    problemHeaderRequester.bringIntoView()
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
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
            enabled = !isImporting,
            onPickFile = onPickFile,
            modifier = Modifier.padding(top = 4.dp),
        )

        ImportReviewCard(
            counts = counts,
            onShowProblems = showProblems,
            modifier = Modifier.padding(top = 12.dp),
        )

        ImportGroupHeader(
            title = stringResource(Res.string.import_footer_will_import),
            count = counts.importable,
            dotColor = Green,
            modifier = Modifier.padding(top = 16.dp),
        )

        if (validRows.isEmpty()) {
            ImportValidEmptyState()
        } else {
            validRows.forEach { indexed ->
                val item = displayItems.getOrNull(indexed.index) ?: return@forEach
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
            ImportGroupHeader(
                title = stringResource(Res.string.import_section_not_imported),
                count = problemRows.size,
                dotColor = MaterialTheme.colorScheme.error,
                modifier =
                    Modifier
                        .padding(top = 16.dp)
                        .bringIntoViewRequester(problemHeaderRequester),
                expanded = problemsExpanded,
                onClick = { onSetProblemsExpanded(!problemsExpanded) },
            )

            if (problemsExpanded) {
                problemRows.forEach { indexed ->
                    val item = displayItems.getOrNull(indexed.index) ?: return@forEach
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
