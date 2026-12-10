@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.GainfulExpandableSheet
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.file.rememberCsvFileUtil
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_dialog_title
import gainful.feature.settings.generated.resources.import_loading
import gainful.feature.settings.generated.resources.import_success
import org.jetbrains.compose.resources.stringResource

@Composable
fun ImportSheet(
    uiState: ImportUiState,
    onIntent: (ImportIntent) -> Unit,
    csvConfig: CsvConfig,
    onNavigateToTransactions: () -> Unit,
) {
    if (uiState.presentation == ImportPresentation.CLOSED) return

    val title =
        stringResource(
            if (uiState.presentation == ImportPresentation.FULL && uiState.step == ImportStep.RESULT) {
                Res.string.import_success
            } else {
                Res.string.import_dialog_title
            },
        )

    GainfulExpandableSheet(
        expanded = uiState.presentation == ImportPresentation.FULL,
        dismissRequested = uiState.dismissRequested,
        onCloseRequest = { onIntent(ImportIntent.RequestClose) },
        onDismissed = { onIntent(ImportIntent.Close) },
        onCollapseRequest = { onIntent(ImportIntent.Collapse) },
        header = {
            Text(
                text = title,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                letterSpacing = (-0.4).sp,
            )
        },
        progress = { ImportProgress(step = uiState.progressStep) },
        overlay = {
            if (uiState.leaveDialogOpen) {
                ImportLeaveDialog(
                    onContinue = { onIntent(ImportIntent.DismissLeave) },
                    onDiscard = { onIntent(ImportIntent.DiscardAndClose) },
                )
            }
        },
    ) { expanded, animatedVisibilityScope ->
        // Resolve the presenter in the sheet dialog, not its already-presenting parent on iOS.
        val fileUtil = rememberCsvFileUtil()
        if (!expanded) {
            ImportEntryContent(
                isParsing = uiState.isParsing,
                parseError = uiState.parseError,
                guideExpanded = uiState.guideExpanded,
                lastImport = uiState.lastImport,
                sharedTransitionScope = this,
                animatedVisibilityScope = animatedVisibilityScope,
                onPick = {
                    fileUtil.pickFile { content, fileName ->
                        if (content != null && fileName != null) {
                            onIntent(
                                ImportIntent.SelectFile(
                                    content = content,
                                    fileName = fileName,
                                    csvConfig = csvConfig,
                                ),
                            )
                        }
                    }
                },
                onTemplate = {
                    fileUtil.saveFile(
                        fileName = "gainful_import_template.csv",
                        content = CsvUtil.generateTemplate(csvConfig),
                    ) { }
                },
                onToggleGuide = { onIntent(ImportIntent.ToggleGuide) },
            )
            return@GainfulExpandableSheet
        }

        when {
            uiState.isParsing -> {
                ImportParsingContent()
            }

            uiState.step == ImportStep.RESULT && uiState.result != null -> {
                ImportResultContent(
                    result = uiState.result,
                    onViewTransactions = {
                        onIntent(ImportIntent.Close)
                        onNavigateToTransactions()
                    },
                    onReimport = { onIntent(ImportIntent.Reimport) },
                )
            }

            uiState.preview != null -> {
                ImportPreviewContent(
                    preview = uiState.preview,
                    displayItems = uiState.displayItems,
                    filter = uiState.filter,
                    isImporting = uiState.isImporting,
                    writeError = uiState.writeError,
                    undoVisible = uiState.undoVisible,
                    undoCount = uiState.lastRemoved?.indices?.size ?: 0,
                    sharedTransitionScope = this,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onFilterChange = { onIntent(ImportIntent.ChangeFilter(it)) },
                    onChangeFile = { onIntent(ImportIntent.OpenEntry) },
                    onImport = { onIntent(ImportIntent.ConfirmImport) },
                    onRemove = { onIntent(ImportIntent.RemoveRow(it)) },
                    onRemoveAll = { onIntent(ImportIntent.RemoveAll(it)) },
                    onUndo = { onIntent(ImportIntent.UndoRemove) },
                )
            }

            else -> {
                ImportParsingContent()
            }
        }
    }
}

@Composable
private fun ImportParsingContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = Gold,
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(Res.string.import_loading),
                fontSize = 11.sp,
                color = TextMuted,
            )
        }
    }
}
