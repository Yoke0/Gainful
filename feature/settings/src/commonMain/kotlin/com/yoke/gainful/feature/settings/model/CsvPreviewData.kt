package com.yoke.gainful.feature.settings.model

import com.yoke.gainful.feature.settings.util.CsvParseResult
import com.yoke.gainful.feature.settings.util.CsvRow
import com.yoke.gainful.feature.settings.util.RowStatus
import com.yoke.gainful.model.TransactionType
import com.yoke.gainful.ui.TransactionDisplayItem

data class CsvPreviewData(
    val fileName: String,
    val parseResult: CsvParseResult,
    val removedIndices: Set<Int> = emptySet(),
    val fileSizeBytes: Long = 0L,
) {
    val totalCount: Int get() = parseResult.totalCount
    val validCount: Int get() = parseResult.validCount

    /** Duplicates still present in the preview (removed duplicates are excluded). */
    val duplicateCount: Int get() = (parseResult.duplicateIndices - removedIndices).size

    val invalidCount: Int get() = parseResult.invalidCount
    val duplicateIndices: Set<Int> get() = parseResult.duplicateIndices
    val invalidIndices: Set<Int> get() = parseResult.invalidIndices
    val rows: List<CsvRow> get() = parseResult.rows

    fun duplicateSource(index: Int): DuplicateSource? = parseResult.duplicateSources[index]

    fun isImportable(index: Int): Boolean {
        if (index in removedIndices) return false
        return rows.getOrNull(index)?.status == RowStatus.VALID
    }

    fun counts(): ImportCounts {
        var valid = 0
        var duplicates = 0
        var invalid = 0
        var importable = 0
        var buy = 0
        var sell = 0
        var dividend = 0

        rows.forEachIndexed { index, row ->
            if (index in removedIndices) return@forEachIndexed
            when (row.status) {
                RowStatus.VALID -> {
                    valid++
                }

                RowStatus.DUPLICATE -> {
                    duplicates++
                }

                RowStatus.INVALID -> {
                    invalid++
                }
            }
            if (!isImportable(index)) return@forEachIndexed
            importable++
            when (row.type) {
                TransactionType.BUY -> buy++
                TransactionType.SELL -> sell++
                TransactionType.DIVIDEND -> dividend++
            }
        }

        return ImportCounts(
            total = rows.size - removedIndices.size,
            valid = valid,
            duplicates = duplicates,
            invalid = invalid,
            importable = importable,
            buy = buy,
            sell = sell,
            dividend = dividend,
        )
    }

    fun visibleRows(filter: ImportFilter): List<IndexedValue<CsvRow>> =
        rows.withIndex().filter { (index, row) ->
            index !in removedIndices &&
                when (filter) {
                    ImportFilter.ALL -> true
                    ImportFilter.VALID -> row.status == RowStatus.VALID
                    ImportFilter.DUPLICATE -> row.status == RowStatus.DUPLICATE
                    ImportFilter.INVALID -> row.status == RowStatus.INVALID
                }
        }
}

/**
 * Maps every row (row-index aligned) to a display item.
 *
 * Removed rows are NOT filtered here — the UI skips them via [CsvPreviewData.removedIndices],
 * keeping display indices identical to CSV row indices so enrichment survives removals.
 */
fun CsvPreviewData.toDisplayItems(): List<TransactionDisplayItem> =
    rows.map { it.toDisplayItem() }

fun CsvRow.toDisplayItem(): TransactionDisplayItem =
    TransactionDisplayItem(
        name = name,
        code = code,
        pinYin = "",
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDateMs,
    )
