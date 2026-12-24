package com.yoke.gainful.data.repository

import com.yoke.gainful.data.model.toDomain
import com.yoke.gainful.data.model.toEntity
import com.yoke.gainful.database.LEGACY_ACCOUNT_ID
import com.yoke.gainful.database.dao.TransactionDao
import com.yoke.gainful.model.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

class OfflineTransactionRepository(
    private val dao: TransactionDao,
    private val accountId: String = LEGACY_ACCOUNT_ID,
) : TransactionRepository {
    override fun getTransactions(): Flow<List<Transaction>> {
        return dao.getAll(accountId).map { entities -> entities.map { it.toDomain() } }
    }

    override fun getTransactionsByAssetId(assetId: String): Flow<List<Transaction>> {
        return dao.getByAssetId(assetId, accountId).map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getAllTransactions(): List<Transaction> {
        return dao.getAllList(accountId).map { it.toDomain() }
    }

    override suspend fun getTransactionsByDateRange(startDate: Long, endDate: Long): List<Transaction> {
        return dao.getAllByDateRange(startDate, endDate, accountId).map { it.toDomain() }
    }

    override suspend fun getTransactionById(id: String): Transaction? {
        return dao.getById(id, accountId)?.toDomain()
    }

    override suspend fun insertTransaction(transaction: Transaction) {
        dao.insert(transaction.toEntity(accountId))
    }

    override suspend fun insertTransactions(transactions: List<Transaction>) {
        dao.insertAll(transactions.map { it.toEntity(accountId) })
    }

    override suspend fun insertTransactionWithCreateQueue(transaction: Transaction) {
        dao.insertWithCreateQueue(
            transaction = transaction.toEntity(accountId),
            createdAt = Clock.System.now().toEpochMilliseconds(),
        )
    }

    override suspend fun insertTransactionsWithCreateQueue(transactions: List<Transaction>) {
        if (transactions.isEmpty()) return
        dao.insertAllWithCreateQueue(
            transactions = transactions.map { it.toEntity(accountId) },
            createdAt = Clock.System.now().toEpochMilliseconds(),
        )
    }

    override suspend fun deleteTransaction(id: String) {
        dao.deleteById(id, accountId)
    }

    override suspend fun deleteByIds(ids: List<String>) {
        dao.deleteByIds(ids, accountId)
    }

    override suspend fun mergeServerTransactions(transactions: List<Transaction>) {
        // Server records are authoritative: the pull is ordered by (updatedAt, id) and tombstones
        // are deleted separately, so every received row replaces the local copy.
        if (transactions.isNotEmpty()) {
            dao.insertAll(transactions.map { it.toEntity(accountId) })
        }
    }

    override suspend fun updateServerUpdatedAt(id: String, updatedAt: Long) {
        dao.updateServerUpdatedAt(id, updatedAt, accountId)
    }
}
