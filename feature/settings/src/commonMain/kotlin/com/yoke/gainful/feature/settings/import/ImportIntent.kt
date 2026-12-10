@file:Suppress("ktlint:standard:package-name")

package com.yoke.gainful.feature.settings.`import`

import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.ImportFilter

sealed interface ImportIntent {
    data object OpenEntry : ImportIntent

    /** Close button, scrim or system back; the ViewModel decides whether to close or ask. */
    data object RequestClose : ImportIntent

    /** Final reset after the sheet exit animation. */
    data object Close : ImportIntent

    data object Collapse : ImportIntent

    data object ToggleGuide : ImportIntent

    data class SelectFile(
        val content: String,
        val fileName: String,
        val csvConfig: CsvConfig,
    ) : ImportIntent

    data class ChangeFilter(val filter: ImportFilter) : ImportIntent

    data class RemoveRow(val index: Int) : ImportIntent

    data class RemoveAll(val filter: ImportFilter) : ImportIntent

    data object UndoRemove : ImportIntent

    data object DismissUndo : ImportIntent

    data object ConfirmImport : ImportIntent

    data object Reimport : ImportIntent

    data object DismissLeave : ImportIntent

    data object DiscardAndClose : ImportIntent
}
