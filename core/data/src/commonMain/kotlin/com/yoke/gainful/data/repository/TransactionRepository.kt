package com.yoke.gainful.data.repository

import com.yoke.gainful.model.Transaction
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun getTransactions(): Flow<List<Transaction>>

    fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>>

    suspend fun getAllTransactions(): List<Transaction>

    suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction>

    suspend fun getTransactionById(id: String): Transaction?

    suspend fun insertTransaction(transaction: Transaction)

    suspend fun insertTransactions(transactions: List<Transaction>)

    /**
     * Inserts a local transaction and its CREATE outbox row atomically when supported. The
     * default keeps lightweight test doubles working; production overrides it with a Room
     * transaction.
     */
    suspend fun insertTransactionWithCreateQueue(transaction: Transaction) {
        insertTransaction(transaction)
    }

    suspend fun insertTransactionsWithCreateQueue(transactions: List<Transaction>) {
        insertTransactions(transactions)
    }

    suspend fun deleteTransaction(id: String)

    suspend fun deleteByIds(ids: List<String>)

    suspend fun mergeServerTransactions(transactions: List<Transaction>)

    /** Writes back the server-authoritative updatedAt after an online create. */
    suspend fun updateServerUpdatedAt(id: String, updatedAt: Long)
}
