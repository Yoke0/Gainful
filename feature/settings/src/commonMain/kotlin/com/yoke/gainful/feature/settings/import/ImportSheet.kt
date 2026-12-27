@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.GainfulSheetFooter
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.file.CsvPickResult
import com.yoke.gainful.file.CsvSaveResult
import com.yoke.gainful.file.rememberCsvFileUtil
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_dialog_title
import gainful.feature.settings.generated.resources.import_done_again
import gainful.feature.settings.generated.resources.import_done_transactions
import gainful.feature.settings.generated.resources.import_loading
import gainful.feature.settings.generated.resources.import_loading_hint
import gainful.feature.settings.generated.resources.import_success
import gainful.feature.settings.generated.resources.import_template_save_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun ImportSheet(
    uiState: ImportUiState,
    onIntent: (ImportIntent) -> Unit,
    csvConfig: CsvConfig,
    accountId: String?,
    onNavigateToTransactions: () -> Unit,
) {
    if (uiState.presentation == ImportPresentation.CLOSED) return

    val title =
        stringResource(
            if (uiState.presentation == ImportPresentation.WORKSPACE && uiState.step == ImportStep.RESULT) {
                Res.string.import_success
            } else {
                Res.string.import_dialog_title
            },
        )
    val templateSaveTitle = stringResource(Res.string.import_template_save_title)
    var filePickError by remember { mutableStateOf(false) }
    var templateSaveError by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isImporting, uiState.result) {
        if (uiState.isImporting || uiState.result != null) {
            filePickError = false
            templateSaveError = false
        }
    }
    val handlePickResult: (CsvPickResult) -> Unit = { result ->
        when (result) {
            is CsvPickResult.Success -> {
                filePickError = false
                templateSaveError = false
                onIntent(
                    ImportIntent.SelectFile(
                        content = result.content,
                        fileName = result.fileName,
                        csvConfig = csvConfig,
                    ),
                )
            }

            CsvPickResult.Cancelled -> {
                filePickError = false
            }

            CsvPickResult.Failed -> {
                filePickError = true
            }
        }
    }
    val footerContent: (@Composable () -> Unit)? =
        if (uiState.presentation == ImportPresentation.WORKSPACE &&
            uiState.step == ImportStep.PREVIEW &&
            uiState.preview != null
        ) {
            {
                ImportDock(
                    counts = uiState.counts,
                    isImporting = uiState.isImporting,
                    writeError = uiState.writeError,
                    undoVisible = uiState.undoVisible,
                    undoCount = uiState.lastRemoved?.indices?.size ?: 0,
                    onUndo = { onIntent(ImportIntent.UndoRemove) },
                    onImport = { onIntent(ImportIntent.ConfirmImport) },
                )
            }
        } else if (uiState.presentation == ImportPresentation.WORKSPACE &&
            uiState.step == ImportStep.RESULT &&
            uiState.result != null
        ) {
            {
                GainfulSheetFooter(
                    secondaryLabel = stringResource(Res.string.import_done_again),
                    onSecondary = { onIntent(ImportIntent.Reimport) },
                    primaryLabel = stringResource(Res.string.import_done_transactions),
                    onPrimary = {
                        onIntent(ImportIntent.Close)
                        onNavigateToTransactions()
                    },
                )
            }
        } else {
            null
        }

    GainfulAdaptiveSheet(
        onDismissRequest = { onIntent(ImportIntent.Close) },
        onCloseRequest = { onIntent(ImportIntent.RequestClose) },
        dismissRequested = uiState.dismissRequested,
        header = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ImportProgress(step = uiState.progressStep)
            }
        },
        footer = footerContent,
        contentScrollable = true,
    ) {
        // Resolve the presenter in the sheet dialog, not its already-presenting parent on iOS.
        val fileUtil = rememberCsvFileUtil(accountId)
        val pickFile: () -> Unit = {
            filePickError = false
            fileUtil.pickFile(handlePickResult)
        }
        val saveTemplate: () -> Unit = {
            templateSaveError = false
            fileUtil.saveFile(
                fileName = "gainful_import_template.csv",
                content = CsvUtil.generateTemplate(csvConfig),
                title = templateSaveTitle,
            ) { result ->
                templateSaveError = result == CsvSaveResult.Failed
            }
        }

        if (uiState.presentation == ImportPresentation.WORKSPACE) {
            ImportWorkspaceContent(
                uiState = uiState,
                onIntent = onIntent,
                onPickFile = pickFile,
                filePickError = filePickError,
            )
        } else {
            ImportEntryContent(
                parseError = uiState.parseError,
                parseErrorFileName = uiState.parseErrorFileName,
                lastImport = uiState.lastImport,
                onPick = pickFile,
                onTemplate = saveTemplate,
                onOpenGuide = { onIntent(ImportIntent.ToggleGuide) },
                filePickError = filePickError,
                templateSaveError = templateSaveError,
            )
        }
    }

    if (uiState.guideExpanded) {
        ImportGuideDialog(
            headers = csvConfig.headers,
            buyType = csvConfig.buyType,
            csvConfig = csvConfig,
            accountId = accountId,
            templateSaveTitle = templateSaveTitle,
            templateSaveError = templateSaveError,
            onTemplateSaveError = { templateSaveError = it },
            onDismiss = { onIntent(ImportIntent.ToggleGuide) },
        )
    }

    if (uiState.leaveDialogOpen) {
        ImportLeaveDialog(
            onContinue = { onIntent(ImportIntent.DismissLeave) },
            onDiscard = { onIntent(ImportIntent.DiscardAndClose) },
        )
    }
}

@Composable
private fun ImportWorkspaceContent(
    uiState: ImportUiState,
    onIntent: (ImportIntent) -> Unit,
    onPickFile: () -> Unit,
    filePickError: Boolean,
) {
    when {
        uiState.isParsing -> {
            ImportParsingContent()
        }

        uiState.step == ImportStep.RESULT && uiState.result != null -> {
            ImportResultContent(result = uiState.result)
        }

        uiState.preview != null -> {
            ImportPreviewContent(
                preview = uiState.preview,
                displayItems = uiState.displayItems,
                problemsExpanded = uiState.problemsExpanded,
                isImporting = uiState.isImporting,
                onPickFile = onPickFile,
                onSetProblemsExpanded = { onIntent(ImportIntent.SetProblemsExpanded(it)) },
                onRemove = { onIntent(ImportIntent.RemoveRow(it)) },
                filePickError = filePickError,
            )
        }

        else -> {
            ImportParsingContent()
        }
    }
}

@Composable
private fun ImportParsingContent() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(Res.string.import_loading),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.import_loading_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            )
        }
    }
}
