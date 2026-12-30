package com.yoke.gainful.data.account

import com.yoke.gainful.data.repository.NoOpSyncRequestSink
import com.yoke.gainful.data.repository.SyncRequestSink

interface GuestTransactionImportSource {
    suspend fun guestTransactionCount(): Int

    suspend fun importGuestTransactions(targetAccountId: String): Int
}

/**
 * Imports the device-local guest transactions into a newly registered account. This is a
 * one-way copy: the guest scope and its transactions are left untouched.
 */
class GuestTransactionImporter(
    private val scopeFactory: AccountDataScopeFactory,
    private val syncRequests: SyncRequestSink = NoOpSyncRequestSink,
) : GuestTransactionImportSource {
    override suspend fun guestTransactionCount(): Int =
        scopeFactory.create(LOCAL_ACCOUNT_ID).transactions.getAllTransactions().size

    override suspend fun importGuestTransactions(targetAccountId: String): Int {
        require(targetAccountId != LOCAL_ACCOUNT_ID) { "Guest data cannot be imported into itself" }
        val guestTransactions =
            scopeFactory.create(LOCAL_ACCOUNT_ID).transactions.getAllTransactions()
        if (guestTransactions.isEmpty()) return 0

        val target = scopeFactory.create(targetAccountId)
        // A registration starts with an empty account. Refuse to overwrite if another writer
        // already populated it before the user confirmed the import.
        if (target.transactions.getAllTransactions().isNotEmpty()) return 0
        target.transactions.insertTransactionsWithCreateQueue(
            guestTransactions.map { it.copy(updatedAt = 0L) },
        )
        target.pnlCache.clear()
        syncRequests.requestOutbox()
        return guestTransactions.size
    }
}
