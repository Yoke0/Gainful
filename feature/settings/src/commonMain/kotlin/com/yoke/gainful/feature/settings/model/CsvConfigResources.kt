package com.yoke.gainful.feature.settings.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.yoke.gainful.model.TransactionType
import gainful.feature.settings.generated.resources.Res
import gainful.feature.settings.generated.resources.csv_amount_aliases
import gainful.feature.settings.generated.resources.csv_buy_aliases
import gainful.feature.settings.generated.resources.csv_code_aliases
import gainful.feature.settings.generated.resources.csv_date_aliases
import gainful.feature.settings.generated.resources.csv_dividend_aliases
import gainful.feature.settings.generated.resources.csv_headers
import gainful.feature.settings.generated.resources.csv_name_aliases
import gainful.feature.settings.generated.resources.csv_price_aliases
import gainful.feature.settings.generated.resources.csv_quantity_aliases
import gainful.feature.settings.generated.resources.csv_sell_aliases
import gainful.feature.settings.generated.resources.csv_type_aliases
import gainful.feature.settings.generated.resources.csv_type_values
import org.jetbrains.compose.resources.getStringArray

/** Builds the localized CSV config, including header and type aliases used by auto-mapping. */
@Composable
fun rememberCsvConfig(): CsvConfig? {
    val config by
        produceState<CsvConfig?>(initialValue = null) {
            val headers = getStringArray(Res.array.csv_headers)
            val typeValues = getStringArray(Res.array.csv_type_values)
            val dateAliases = getStringArray(Res.array.csv_date_aliases)
            val codeAliases = getStringArray(Res.array.csv_code_aliases)
            val nameAliases = getStringArray(Res.array.csv_name_aliases)
            val typeAliases = getStringArray(Res.array.csv_type_aliases)
            val quantityAliases = getStringArray(Res.array.csv_quantity_aliases)
            val priceAliases = getStringArray(Res.array.csv_price_aliases)
            val amountAliases = getStringArray(Res.array.csv_amount_aliases)
            val buyAliases = getStringArray(Res.array.csv_buy_aliases)
            val sellAliases = getStringArray(Res.array.csv_sell_aliases)
            val dividendAliases = getStringArray(Res.array.csv_dividend_aliases)
            value =
                CsvConfig(
                    headers = headers,
                    typeValues = typeValues,
                    headerAliases =
                        mapOf(
                            CsvField.DATE to dateAliases,
                            CsvField.CODE to codeAliases,
                            CsvField.NAME to nameAliases,
                            CsvField.TYPE to typeAliases,
                            CsvField.QUANTITY to quantityAliases,
                            CsvField.PRICE to priceAliases,
                            CsvField.AMOUNT to amountAliases,
                        ),
                    typeAliases =
                        mapOf(
                            TransactionType.BUY to buyAliases,
                            TransactionType.SELL to sellAliases,
                            TransactionType.DIVIDEND to dividendAliases,
                        ),
                )
        }
    return config
}
