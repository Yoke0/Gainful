package com.yoke.gainful.data.model

import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.model.TransactionEntity
import com.yoke.gainful.database.model.TransactionMigrationBackupEntity
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType

fun TransactionMigrationBackupEntity.toDomain(): Transaction =
    Transaction(
        id = id,
        assetId = assetId,
        type = TransactionType.fromCode(type),
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
        timestamp = timestamp,
        updatedAt = updatedAt,
    )

fun TransactionEntity.toDomain(): Transaction =
    Transaction(
        id = id,
        assetId = assetId,
        type = TransactionType.fromCode(type),
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
        timestamp = timestamp,
        updatedAt = updatedAt,
    )

fun Transaction.toEntity(accountId: String = LEGACY_ACCOUNT_ID): TransactionEntity =
    TransactionEntity(
        accountId = accountId,
        id = id,
        assetId = assetId,
        type = type.value,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
        timestamp = timestamp,
        updatedAt = updatedAt,
    )
