package com.yoke.gainful.feature.settings.util

import com.yoke.gainful.api.rest.TransactionRules
import com.yoke.gainful.common.extensions.formatLocalizedDateTime
import com.yoke.gainful.common.extensions.tryParseLocalizedDateTimeToEpochMillis
import com.yoke.gainful.domain.usecase.transaction.TransactionWithAsset
import com.yoke.gainful.feature.settings.model.CsvColumnMapping
import com.yoke.gainful.feature.settings.model.CsvConfig
import com.yoke.gainful.feature.settings.model.CsvField
import com.yoke.gainful.feature.settings.model.DuplicateSource
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.uuid.Uuid

enum class RowStatus {
    VALID,
    INVALID,
    DUPLICATE,
}

/**
 * One parsed data row of the CSV file.
 *
 * For [RowStatus.INVALID] rows only the fields parsed before the failure are populated
 * ([invalidReason] holds a machine-readable code: `column_count`, `blank_code`, `code_too_long`,
 * `name_too_long`, `unknown_type`, `bad_quantity`, `bad_price`, `bad_amount`, `bad_date`).
 */
data class CsvRow(
    val raw: List<String>,
    val code: String = "",
    val name: String = "",
    val type: TransactionType = TransactionType.BUY,
    val quantity: Double = 0.0,
    val price: Double = 0.0,
    val amount: Double = 0.0,
    val tradeDateMs: Long = 0L,
    val status: RowStatus = RowStatus.VALID,
    val invalidReason: String? = null,
)

data class CsvParseResult(
    val headers: List<String>,
    val columnMap: CsvColumnMap,
    val rows: List<CsvRow>,
    val totalCount: Int,
    val validCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int,
    val invalidIndices: Set<Int>,
    val duplicateSources: Map<Int, DuplicateSource> = emptyMap(),
    /** Non-empty when required columns are missing from the header row. */
    val missingColumns: List<String> = emptyList(),
) {
    val duplicateIndices: Set<Int> get() = duplicateSources.keys
}

/**
 * Business key used to detect duplicate transactions:
 * asset code + trade date + type + quantity + price + amount.
 * Numeric values are normalized to 4 decimals so "100" and "100.0" match.
 */
data class TransactionFingerprint(
    val code: String,
    val tradeDateMs: Long,
    val type: TransactionType,
    val quantity: Double,
    val price: Double,
    val amount: Double,
) {
    companion object {
        private const val PRECISION = 10_000

        fun normalize(value: Double): Double = (value * PRECISION).roundToLong() / PRECISION.toDouble()

        fun from(transaction: Transaction): TransactionFingerprint =
            TransactionFingerprint(
                code = transaction.assetId,
                tradeDateMs = transaction.tradeDate,
                type = transaction.type,
                quantity = normalize(transaction.quantity),
                price = normalize(transaction.price),
                amount = normalize(transaction.amount),
            )

        fun from(row: CsvRow): TransactionFingerprint =
            TransactionFingerprint(
                code = row.code,
                tradeDateMs = row.tradeDateMs,
                type = row.type,
                quantity = normalize(row.quantity),
                price = normalize(row.price),
                amount = normalize(row.amount),
            )
    }
}

/** Resolved column indices for a CSV table against a [CsvColumnMapping]. */
class CsvColumnMap(
    val headerCount: Int,
    val dateIndex: Int,
    val codeIndex: Int,
    val nameIndex: Int?,
    val typeIndex: Int?,
    val quantityIndex: Int,
    val priceIndex: Int,
    val amountIndex: Int,
) {
    fun missingRequiredColumns(config: CsvConfig): List<String> =
        buildList {
            if (dateIndex < 0) add(config.dateHeader)
            if (codeIndex < 0) add(config.assetCodeHeader)
            if (typeIndex == null) add(config.typeHeader)
            if (quantityIndex < 0) add(config.quantityHeader)
            if (priceIndex < 0) add(config.priceHeader)
            if (amountIndex < 0) add(config.amountHeader)
        }

    companion object {
        fun from(config: CsvConfig, headers: List<String>): CsvColumnMap {
            val mapping = CsvUtil.autoMap(config, headers)

            fun indexOf(field: CsvField): Int =
                mapping.header(field)?.let { header ->
                    headers.indexOfFirst { it.equals(header, ignoreCase = true) }
                } ?: -1

            return CsvColumnMap(
                headerCount = headers.size,
                dateIndex = indexOf(CsvField.DATE),
                codeIndex = indexOf(CsvField.CODE),
                nameIndex = indexOf(CsvField.NAME).takeIf { it >= 0 },
                typeIndex = indexOf(CsvField.TYPE).takeIf { it >= 0 },
                quantityIndex = indexOf(CsvField.QUANTITY),
                priceIndex = indexOf(CsvField.PRICE),
                amountIndex = indexOf(CsvField.AMOUNT),
            )
        }
    }
}

object CsvUtil {
    fun generateCsv(
        transactions: List<TransactionWithAsset>,
        config: CsvConfig,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(config.headers.joinToString(",", transform = ::escapeField))
        transactions.forEach { tx ->
            sb.appendLine(
                listOf(
                    tx.transaction.tradeDate.formatLocalizedDateTime(),
                    tx.transaction.assetId,
                    tx.name,
                    config.typeValue(tx.transaction.type),
                    tx.transaction.quantity.toString(),
                    tx.transaction.price.toString(),
                    tx.transaction.amount.toString(),
                ).joinToString(",", transform = ::escapeField),
            )
        }
        return sb.toString()
    }

    private fun escapeField(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    /** Header + three example rows, UTF-8 BOM so spreadsheet apps detect the encoding. */
    fun generateTemplate(config: CsvConfig): String =
        buildString {
            append('\uFEFF')
            appendLine(config.headers.joinToString(","))
            appendLine("2026-12-05 09:30,600519,,${config.buyType},100,1800.00,180006.00")
            appendLine("2026-12-04 14:05,300750,,${config.sellType},200,245.60,49113.20")
            appendLine("2026-12-03 10:00,510300,,${config.dividendType},0,0,128.50")
        }

    /**
     * Matches localized headers to logical columns. Exact canonical names win, then the
     * configured aliases. A header can only be assigned to one logical column.
     */
    fun autoMap(config: CsvConfig, headers: List<String>): CsvColumnMapping {
        val used = mutableSetOf<Int>()
        val columns = mutableMapOf<CsvField, String>()
        CsvField.entries.forEach { field ->
            val aliases = config.aliasesFor(field)
            val index =
                aliases.firstNotNullOfOrNull { alias ->
                    headers.indices.firstOrNull { i ->
                        i !in used && alias.isNotBlank() &&
                            headers[i].trim().equals(alias.trim(), ignoreCase = true)
                    }
                }
            if (index != null) {
                used += index
                columns[field] = headers[index].trim()
            }
        }
        return CsvColumnMapping(columns)
    }

    /**
     * Parses CSV content into a [CsvParseResult].
     *
     * Returns `null` when the file has no data rows. When required columns are missing,
     * the result is returned with a non-empty [CsvParseResult.missingColumns] so the UI can
     * explain which headers are expected.
     *
     * Duplicates are detected against [existing] transactions (DB) and within the file itself
     * using [TransactionFingerprint].
     */
    fun parseCsv(
        csvContent: String,
        config: CsvConfig,
        existing: List<TransactionWithAsset> = emptyList(),
    ): CsvParseResult? {
        val table = parseCsvTable(csvContent) ?: return null
        val columnMap = CsvColumnMap.from(config, table.headers)
        val missingColumns = columnMap.missingRequiredColumns(config)
        if (missingColumns.isNotEmpty()) {
            return CsvParseResult(
                headers = table.headers,
                columnMap = columnMap,
                rows = emptyList(),
                totalCount = table.rows.size,
                validCount = 0,
                duplicateCount = 0,
                invalidCount = 0,
                invalidIndices = emptySet(),
                missingColumns = missingColumns,
            )
        }

        return parseRows(table.headers, table.rows, columnMap, config, existing)
    }

    /**
     * Converts a [CsvParseResult] into [Transaction]s.
     *
     * Invalid, duplicate and removed rows are skipped.
     */
    fun toTransactions(
        result: CsvParseResult,
        deletedIndices: Set<Int> = emptySet(),
    ): List<Transaction> {
        val now = Clock.System.now().toEpochMilliseconds()
        return result.rows.mapIndexedNotNull { index, row ->
            if (index in deletedIndices || row.status != RowStatus.VALID) return@mapIndexedNotNull null
            Transaction(
                id = Uuid.random().toString(),
                assetId = row.code,
                type = row.type,
                quantity = row.quantity,
                price = row.price,
                amount = row.amount,
                tradeDate = row.tradeDateMs,
                timestamp = now,
                // Keep the generated UUID as the sync identity and avoid letting the device
                // clock drive the incremental merge boundary.
                updatedAt = 0L,
            )
        }
    }

    // ---------- Internals ----------

    private data class CsvTable(
        val headers: List<String>,
        val rows: List<List<String>>,
    )

    private fun parseCsvTable(csvContent: String): CsvTable? {
        val normalized =
            csvContent
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
        val records = parseRecords(normalized)?.filter { record -> record.any { it.isNotBlank() } } ?: return null
        if (records.size < 2) return null

        val headers = records.first().map { it.trim() }
        val rows = records.drop(1).map { record -> record.map { it.trim() } }
        if (rows.isEmpty()) return null
        return CsvTable(headers, rows)
    }

    /**
     * RFC 4180-style scanner: quoted fields may contain commas, escaped quotes and newlines;
     * empty trailing fields are preserved.
     */
    private fun parseRecords(text: String): List<List<String>>? {
        val records = mutableListOf<List<String>>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var afterQuote = false
        var index = 0

        while (index < text.length) {
            val char = text[index]
            when {
                inQuotes -> {
                    if (char == '"') {
                        if (index + 1 < text.length && text[index + 1] == '"') {
                            field.append('"')
                            index++
                        } else {
                            inQuotes = false
                            afterQuote = true
                        }
                    } else {
                        field.append(char)
                    }
                }

                char == ',' -> {
                    fields.add(field.toString())
                    field.clear()
                    afterQuote = false
                }

                char == '\n' -> {
                    fields.add(field.toString())
                    records.add(fields)
                    fields = mutableListOf()
                    field.clear()
                    afterQuote = false
                }

                afterQuote -> {
                    if (!char.isWhitespace()) return null
                }

                char == '"' -> {
                    if (field.isNotEmpty()) return null
                    inQuotes = true
                }

                else -> {
                    field.append(char)
                }
            }
            index++
        }

        if (inQuotes) return null
        if (field.isNotEmpty() || fields.isNotEmpty() || afterQuote) {
            fields.add(field.toString())
            records.add(fields)
        }
        return records
    }

    private fun parseRows(
        headers: List<String>,
        rawRows: List<List<String>>,
        columnMap: CsvColumnMap,
        config: CsvConfig,
        existing: List<TransactionWithAsset>,
    ): CsvParseResult {
        val dbFingerprints = existing.mapTo(mutableSetOf()) { TransactionFingerprint.from(it.transaction) }
        val seenFingerprints = mutableMapOf<TransactionFingerprint, Int>()

        var validCount = 0
        var duplicateCount = 0
        var invalidCount = 0
        val duplicateSources = mutableMapOf<Int, DuplicateSource>()
        val invalidIndices = mutableSetOf<Int>()
        val rows = mutableListOf<CsvRow>()

        rawRows.forEachIndexed { index, raw ->
            val row = parseRow(raw, columnMap, config)
            if (row.status == RowStatus.INVALID) {
                invalidCount++
                invalidIndices.add(index)
                rows.add(row)
                return@forEachIndexed
            }

            val fingerprint = TransactionFingerprint.from(row)
            val source =
                when {
                    fingerprint in dbFingerprints -> DuplicateSource.Existing
                    seenFingerprints.containsKey(fingerprint) -> DuplicateSource.InFile(seenFingerprints.getValue(fingerprint))
                    else -> null
                }

            if (source != null) {
                duplicateCount++
                duplicateSources[index] = source
                rows.add(row.copy(status = RowStatus.DUPLICATE))
            } else {
                validCount++
                seenFingerprints[fingerprint] = index
                rows.add(row)
            }
        }

        return CsvParseResult(
            headers = headers,
            columnMap = columnMap,
            rows = rows,
            totalCount = rawRows.size,
            validCount = validCount,
            duplicateCount = duplicateCount,
            invalidCount = invalidCount,
            invalidIndices = invalidIndices,
            duplicateSources = duplicateSources,
        )
    }

    private fun parseRow(
        raw: List<String>,
        columnMap: CsvColumnMap,
        config: CsvConfig,
    ): CsvRow {
        if (raw.size != columnMap.headerCount) {
            return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "column_count")
        }
        val code = raw.getOrNull(columnMap.codeIndex)?.trim().orEmpty()
        if (code.isBlank()) {
            return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "blank_code")
        }
        if (!TransactionRules.isValidAssetCode(code)) {
            return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "code_too_long")
        }
        val name = columnMap.nameIndex?.let { raw.getOrNull(it) }.orEmpty()
        if (!TransactionRules.isValidAssetName(name)) {
            return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "name_too_long")
        }

        val typeIndex = columnMap.typeIndex
        val type =
            if (typeIndex == null) {
                TransactionType.BUY
            } else {
                resolveType(raw.getOrNull(typeIndex).orEmpty(), config)
                    ?: return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "unknown_type")
            }

        val quantity =
            raw.getOrNull(columnMap.quantityIndex)
                ?.trim()
                ?.toDoubleOrNull()
                ?.takeIf { TransactionRules.isValidQuantity(type.value, it) }
                ?: return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "bad_quantity")
        val price =
            raw.getOrNull(columnMap.priceIndex)
                ?.trim()
                ?.toDoubleOrNull()
                ?.takeIf { TransactionRules.isValidPrice(type.value, it) }
                ?: return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "bad_price")
        val amount =
            raw.getOrNull(columnMap.amountIndex)
                ?.trim()
                ?.toDoubleOrNull()
                ?.takeIf { TransactionRules.isValidAmount(it) }
                ?: return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "bad_amount")
        if (!TransactionRules.isValidMarketValue(type.value, quantity, price)) {
            return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "bad_price")
        }
        val dateStr = raw.getOrNull(columnMap.dateIndex)?.trim().orEmpty()
        val tradeDateMs =
            dateStr.tryParseLocalizedDateTimeToEpochMillis()
                ?: return CsvRow(raw = raw, status = RowStatus.INVALID, invalidReason = "bad_date")
        return CsvRow(
            raw = raw,
            code = code,
            name = name,
            type = type,
            quantity = quantity,
            price = price,
            amount = amount,
            tradeDateMs = tradeDateMs,
            status = RowStatus.VALID,
        )
    }

    private fun resolveType(
        value: String,
        config: CsvConfig,
    ): TransactionType? {
        val normalized = value.trim()
        if (normalized.isEmpty()) return null
        return TransactionType.entries.firstOrNull { type ->
            config.typeAliasesFor(type).any { alias -> alias.equals(normalized, ignoreCase = true) }
        }
    }
}
