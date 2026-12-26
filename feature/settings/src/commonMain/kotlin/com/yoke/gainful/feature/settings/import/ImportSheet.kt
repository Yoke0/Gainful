@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulExpandableSheet
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.ImportPresentation
import com.yoke.gainful.feature.settings.model.ImportStep
import com.yoke.gainful.feature.settings.util.CsvUtil
import com.yoke.gainful.file.CsvPickResult
import com.yoke.gainful.file.CsvSaveResult
import com.yoke.gainful.file.rememberCsvFileUtil
import gainful.core.designsystem.generated.resources.ic_close
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.import_close
import gainful.feature.settings.generated.resources.import_dialog_title
import gainful.feature.settings.generated.resources.import_loading
import gainful.feature.settings.generated.resources.import_loading_hint
import gainful.feature.settings.generated.resources.import_success
import gainful.feature.settings.generated.resources.import_template_save_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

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
            if (uiState.presentation == ImportPresentation.FULL && uiState.step == ImportStep.RESULT) {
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

    GainfulExpandableSheet(
        expanded = false,
        dismissRequested = uiState.dismissRequested,
        onCloseRequest = { onIntent(ImportIntent.RequestClose) },
        onDismissed = { onIntent(ImportIntent.Close) },
        onCollapseRequest = { onIntent(ImportIntent.Collapse) },
        header = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        progress = { ImportProgress(step = uiState.progressStep) },
        overlay = {
            val overlayFileUtil = rememberCsvFileUtil(accountId)
            val overlayPickFile: () -> Unit = {
                filePickError = false
                overlayFileUtil.pickFile(handlePickResult)
            }

            if (uiState.presentation == ImportPresentation.FULL) {
                ImportFullScreenContent(
                    uiState = uiState,
                    onIntent = onIntent,
                    onPickFile = overlayPickFile,
                    onViewTransactions = {
                        onIntent(ImportIntent.Close)
                        onNavigateToTransactions()
                    },
                    onReimport = { onIntent(ImportIntent.Reimport) },
                    filePickError = filePickError,
                )
            } else if (uiState.guideExpanded) {
                ImportGuideOverlay(
                    headers = csvConfig.headers,
                    buyType = csvConfig.buyType,
                    onDismiss = { onIntent(ImportIntent.ToggleGuide) },
                    onTemplate = {
                        templateSaveError = false
                        overlayFileUtil.saveFile(
                            fileName = "gainful_import_template.csv",
                            content = CsvUtil.generateTemplate(csvConfig),
                            title = templateSaveTitle,
                        ) { result ->
                            templateSaveError = result == CsvSaveResult.Failed
                        }
                    },
                    templateSaveError = templateSaveError,
                )
            }

            if (uiState.leaveDialogOpen) {
                ImportLeaveDialog(
                    onContinue = { onIntent(ImportIntent.DismissLeave) },
                    onDiscard = { onIntent(ImportIntent.DiscardAndClose) },
                )
            }
        },
    ) { _, animatedVisibilityScope ->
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

        ImportEntryContent(
            parseError = uiState.parseError,
            parseErrorFileName = uiState.parseErrorFileName,
            lastImport = uiState.lastImport,
            sharedTransitionScope = this,
            animatedVisibilityScope = animatedVisibilityScope,
            onPick = pickFile,
            onTemplate = saveTemplate,
            onOpenGuide = { onIntent(ImportIntent.ToggleGuide) },
            filePickError = filePickError,
            templateSaveError = templateSaveError,
        )
    }
}

@Composable
private fun ImportFullScreenContent(
    uiState: ImportUiState,
    onIntent: (ImportIntent) -> Unit,
    onPickFile: () -> Unit,
    onViewTransactions: () -> Unit,
    onReimport: () -> Unit,
    filePickError: Boolean,
) {
    val title =
        stringResource(
            if (uiState.step == ImportStep.RESULT) {
                Res.string.import_success
            } else {
                Res.string.import_dialog_title
            },
        )
    val requestClose: () -> Unit = {
        if (uiState.step == ImportStep.RESULT) {
            onIntent(ImportIntent.Close)
        } else {
            onIntent(ImportIntent.RequestClose)
        }
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                // Keep taps on empty full-screen areas from reaching the half sheet behind.
                .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
        ) {
            ImportFullScreenGrabHandle()
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                NavIconButton(
                    icon = painterResource(DsRes.drawable.ic_close),
                    contentDescription = stringResource(Res.string.import_close),
                    onClick = requestClose,
                )
            }
            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                ImportProgress(step = uiState.progressStep)
            }
            Box(modifier = Modifier.weight(1f)) {
                when {
                    uiState.isParsing -> {
                        ImportParsingContent()
                    }

                    uiState.step == ImportStep.RESULT && uiState.result != null -> {
                        ImportResultContent(
                            result = uiState.result,
                            onViewTransactions = onViewTransactions,
                            onReimport = onReimport,
                        )
                    }

                    uiState.preview != null -> {
                        ImportPreviewContent(
                            preview = uiState.preview,
                            displayItems = uiState.displayItems,
                            problemsExpanded = uiState.problemsExpanded,
                            isImporting = uiState.isImporting,
                            writeError = uiState.writeError,
                            undoVisible = uiState.undoVisible,
                            undoCount = uiState.lastRemoved?.indices?.size ?: 0,
                            sharedTransitionScope = null,
                            animatedVisibilityScope = null,
                            onPickFile = onPickFile,
                            onSetProblemsExpanded = { onIntent(ImportIntent.SetProblemsExpanded(it)) },
                            onImport = { onIntent(ImportIntent.ConfirmImport) },
                            onRemove = { onIntent(ImportIntent.RemoveRow(it)) },
                            onUndo = { onIntent(ImportIntent.UndoRemove) },
                            filePickError = filePickError,
                        )
                    }

                    else -> {
                        ImportParsingContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportFullScreenGrabHandle() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)),
        )
    }
}

@Composable
private fun ImportParsingContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
