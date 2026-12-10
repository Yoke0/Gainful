package com.yoke.gainful.feature.settings.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import org.jetbrains.compose.resources.stringArrayResource

/** Builds the localized CSV config, including header and type aliases used by auto-mapping. */
@Composable
fun rememberCsvConfig(): CsvConfig {
    val headers = stringArrayResource(Res.array.csv_headers).toList()
    val typeValues = stringArrayResource(Res.array.csv_type_values).toList()
    val dateAliases = stringArrayResource(Res.array.csv_date_aliases).toList()
    val codeAliases = stringArrayResource(Res.array.csv_code_aliases).toList()
    val nameAliases = stringArrayResource(Res.array.csv_name_aliases).toList()
    val typeAliases = stringArrayResource(Res.array.csv_type_aliases).toList()
    val quantityAliases = stringArrayResource(Res.array.csv_quantity_aliases).toList()
    val priceAliases = stringArrayResource(Res.array.csv_price_aliases).toList()
    val amountAliases = stringArrayResource(Res.array.csv_amount_aliases).toList()
    val buyAliases = stringArrayResource(Res.array.csv_buy_aliases).toList()
    val sellAliases = stringArrayResource(Res.array.csv_sell_aliases).toList()
    val dividendAliases = stringArrayResource(Res.array.csv_dividend_aliases).toList()

    return remember(
        headers,
        typeValues,
        dateAliases,
        codeAliases,
        nameAliases,
        typeAliases,
        quantityAliases,
        priceAliases,
        amountAliases,
        buyAliases,
        sellAliases,
        dividendAliases,
    ) {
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
}
