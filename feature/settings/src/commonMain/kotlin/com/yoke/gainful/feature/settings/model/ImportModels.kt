package com.yoke.gainful.feature.settings.model

/** Logical columns of a transaction CSV, independent of the localized header names. */
enum class CsvField {
    DATE,
    CODE,
    NAME,
    TYPE,
    QUANTITY,
    PRICE,
    AMOUNT,
}

enum class ImportFilter {
    ALL,
    VALID,
    DUPLICATE,
    INVALID,
}

/** Maps each logical column to the header name found in the imported file. */
data class CsvColumnMapping(
    val columns: Map<CsvField, String> = emptyMap(),
) {
    fun header(field: CsvField): String? = columns[field]

    fun isMapped(field: CsvField): Boolean = !columns[field].isNullOrBlank()

    fun missingRequiredColumns(config: CsvConfig): List<String> =
        buildList {
            if (!isMapped(CsvField.DATE)) add(config.dateHeader)
            if (!isMapped(CsvField.CODE)) add(config.assetCodeHeader)
            if (!isMapped(CsvField.TYPE)) add(config.typeHeader)
            if (!isMapped(CsvField.QUANTITY)) add(config.quantityHeader)
            if (!isMapped(CsvField.PRICE)) add(config.priceHeader)
            if (!isMapped(CsvField.AMOUNT)) add(config.amountHeader)
        }
}

/** Why a parsed row is considered a duplicate. */
sealed interface DuplicateSource {
    data object Existing : DuplicateSource

    /** Index of the earlier row in the same file (zero-based data row). */
    data class InFile(val rowIndex: Int) : DuplicateSource
}

/** Counts shown in the summary card and footer, excluding removed rows. */
data class ImportCounts(
    val total: Int = 0,
    val valid: Int = 0,
    val duplicates: Int = 0,
    val invalid: Int = 0,
    val importable: Int = 0,
    val buy: Int = 0,
    val sell: Int = 0,
    val dividend: Int = 0,
)

enum class ImportPresentation {
    CLOSED,
    HALF,
    FULL,
}

enum class ImportStep {
    PREVIEW,
    RESULT,
}

sealed interface ImportParseError {
    data object Format : ImportParseError

    data object ReadExisting : ImportParseError

    data class MissingColumns(val columns: List<String>) : ImportParseError
}

/** Immutable snapshot of a completed import, kept while its result sheet is open. */
data class ImportResult(
    val imported: Int,
    val buy: Int,
    val sell: Int,
    val dividend: Int,
    val skippedDuplicates: Int,
    val invalid: Int,
)
