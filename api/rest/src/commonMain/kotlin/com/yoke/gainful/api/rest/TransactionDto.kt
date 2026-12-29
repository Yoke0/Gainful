package com.yoke.gainful.api.rest

import kotlinx.serialization.Serializable

@Serializable
data class TransactionResponse(
    val id: String,
    val assetCode: String,
    val assetName: String? = null,
    val type: Int,
    val quantity: Double,
    val price: Double,
    val amount: Double,
    val tradeDate: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Serializable
data class TransactionPageResponse(
    val items: List<TransactionResponse>,
    val nextCursor: String? = null,
)

@Serializable
data class CreateTransactionRequest(
    val id: String,
    val assetCode: String,
    val assetName: String? = null,
    val type: Int,
    val quantity: Double,
    val price: Double,
    val amount: Double,
    val tradeDate: Long,
)

@Serializable
data class UpdateTransactionRequest(
    val assetCode: String? = null,
    val assetName: String? = null,
    val type: Int? = null,
    val quantity: Double? = null,
    val price: Double? = null,
    val amount: Double? = null,
    val tradeDate: Long? = null,
)
