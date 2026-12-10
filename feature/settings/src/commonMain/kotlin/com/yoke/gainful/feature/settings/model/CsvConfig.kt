package com.yoke.gainful.feature.settings.model

import com.yoke.gainful.model.TransactionType

data class CsvConfig(
    val headers: List<String>,
    val typeValues: List<String>,
    /** Additional accepted header names per logical column, from localized resources. */
    val headerAliases: Map<CsvField, List<String>> = emptyMap(),
    /** Additional accepted transaction type values per type, from localized resources. */
    val typeAliases: Map<TransactionType, List<String>> = emptyMap(),
) {
    init {
        require(headers.size >= 7) { "CsvConfig requires at least 7 headers, got ${headers.size}" }
        require(typeValues.size >= 3) { "CsvConfig requires at least 3 type values, got ${typeValues.size}" }
    }

    val dateHeader: String get() = headers[0]
    val assetCodeHeader: String get() = headers[1]
    val assetNameHeader: String get() = headers[2]
    val typeHeader: String get() = headers[3]
    val quantityHeader: String get() = headers[4]
    val priceHeader: String get() = headers[5]
    val amountHeader: String get() = headers[6]
    val buyType: String get() = typeValues[0]
    val sellType: String get() = typeValues[1]
    val dividendType: String get() = typeValues[2]

    fun headerFor(field: CsvField): String =
        when (field) {
            CsvField.DATE -> dateHeader
            CsvField.CODE -> assetCodeHeader
            CsvField.NAME -> assetNameHeader
            CsvField.TYPE -> typeHeader
            CsvField.QUANTITY -> quantityHeader
            CsvField.PRICE -> priceHeader
            CsvField.AMOUNT -> amountHeader
        }

    fun aliasesFor(field: CsvField): List<String> =
        listOf(headerFor(field)) + headerAliases[field].orEmpty()

    fun typeValue(type: TransactionType): String =
        when (type) {
            TransactionType.BUY -> buyType
            TransactionType.SELL -> sellType
            TransactionType.DIVIDEND -> dividendType
        }

    fun typeAliasesFor(type: TransactionType): List<String> =
        listOf(typeValue(type)) + typeAliases[type].orEmpty()
}
