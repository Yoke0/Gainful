package com.yoke.gainful.server.feature.transactions

import com.yoke.gainful.api.rest.CreateTransactionRequest
import com.yoke.gainful.api.rest.TransactionPageResponse
import com.yoke.gainful.api.rest.TransactionResponse
import com.yoke.gainful.api.rest.UpdateTransactionRequest
import com.yoke.gainful.server.feature.transactions.TransactionTimeValidation
import com.yoke.gainful.server.feature.transactions.TransactionValidation
import com.yoke.gainful.server.infra.config.TransactionPaginationConfig
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncHintRecorder
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class TransactionService(
    private val paginationConfig: TransactionPaginationConfig = TransactionPaginationConfig(),
    private val syncHints: SyncHintRecorder = NoOpSyncHintRecorder,
) {
    data class CreateTransactionResult(
        val transaction: TransactionResponse,
        val created: Boolean,
    )

    fun createTransaction(
        userId: Uuid,
        request: CreateTransactionRequest,
        originSessionId: Uuid? = null,
    ): CreateTransactionResult {
        val id = parseTransactionId(request.id)
        TransactionTimeValidation.validateTradeDate(request.tradeDate)
        TransactionValidation.validate(
            assetCode = request.assetCode,
            assetName = request.assetName,
            type = request.type,
            quantity = request.quantity,
            price = request.price,
            amount = request.amount,
        )
        val tz = TimeZoneContext.System.currentTimeZone()

        val existing = transaction { selectById(id) }
        if (existing != null) {
            return resolveExisting(userId, existing, request)
        }

        val now = Clock.System.now()
        val created: ResultRow
        try {
            created =
                transaction {
                    Transactions.insert {
                        it[Transactions.id] = id
                        it[Transactions.userId] = userId
                        it[Transactions.assetCode] = request.assetCode
                        it[Transactions.assetName] = request.assetName
                        it[Transactions.type] = request.type
                        it[Transactions.quantity] = request.quantity
                        it[Transactions.price] = request.price
                        it[Transactions.amount] = request.amount
                        it[Transactions.tradeDate] =
                            Instant.fromEpochMilliseconds(request.tradeDate).toLocalDateTime(tz)
                        it[Transactions.createdAt] = now.toLocalDateTime(tz)
                        it[Transactions.updatedAt] = now.toLocalDateTime(tz)
                        it[Transactions.deletedAt] = null
                    }
                    val row = selectById(id) ?: error("Transaction not found after insert: id=$id")
                    syncHints.recordTransactionChanged(userId, id.toString(), originSessionId)
                    row
                }
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                // A concurrent request inserted the same ID first; resolve idempotency or conflict
                // against the committed row.
                val concurrent = transaction { selectById(id) } ?: throw cause
                return resolveExisting(userId, concurrent, request)
            }
            throw cause
        }

        return CreateTransactionResult(transaction = created.toResponse(), created = true)
    }

    fun getTransactions(userId: Uuid, cursor: String?, limit: Int?): TransactionPageResponse {
        val pageSize = resolveLimit(limit)
        val position = cursor?.takeIf { it.isNotBlank() }?.let(TransactionCursor::decode)
        val tz = TimeZoneContext.System.currentTimeZone()
        val cursorUpdatedAt = position?.updatedAt?.toLocalDateTime(tz)

        val (items, nextCursor) =
            transaction {
                val rows =
                    Transactions
                        .selectAll()
                        .where {
                            var condition = Transactions.userId eq userId
                            if (position != null && cursorUpdatedAt != null) {
                                condition =
                                    condition and (
                                        (Transactions.updatedAt greater cursorUpdatedAt) or
                                            (
                                                (Transactions.updatedAt eq cursorUpdatedAt) and
                                                    (Transactions.id greater position.id)
                                            )
                                    )
                            }
                            condition
                        }.orderBy(
                            Transactions.updatedAt to SortOrder.ASC,
                            Transactions.id to SortOrder.ASC,
                        ).limit(pageSize + 1)
                        .toList()
                val hasMore = rows.size > pageSize
                val pageRows = if (hasMore) rows.take(pageSize) else rows
                val last = if (hasMore) pageRows.lastOrNull() else null
                val next =
                    last?.let {
                        TransactionCursor.encode(
                            TransactionCursor.Position(
                                updatedAt = it[Transactions.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE),
                                id = it[Transactions.id],
                            ),
                        )
                    }
                pageRows.map { it.toResponse() } to next
            }

        return TransactionPageResponse(items = items, nextCursor = nextCursor)
    }

    fun latestCursor(userId: Uuid): String? {
        val tz = TimeZoneContext.System.currentTimeZone()
        return transaction {
            val latest =
                Transactions
                    .selectAll()
                    .where { Transactions.userId eq userId }
                    .orderBy(
                        Transactions.updatedAt to SortOrder.DESC,
                        Transactions.id to SortOrder.DESC,
                    ).limit(1)
                    .singleOrNull() ?: return@transaction null
            TransactionCursor.encode(
                TransactionCursor.Position(
                    updatedAt = latest[Transactions.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE),
                    id = latest[Transactions.id],
                ),
            )
        }
    }

    fun getTransactionById(userId: Uuid, transactionId: Uuid): TransactionResponse? {
        return transaction {
            Transactions.selectAll().where {
                (Transactions.id eq transactionId) and (Transactions.userId eq userId) and Transactions.deletedAt.isNull()
            }.singleOrNull()?.toResponse()
        }
    }

    fun updateTransaction(
        userId: Uuid,
        transactionId: Uuid,
        request: UpdateTransactionRequest,
        originSessionId: Uuid? = null,
    ): TransactionResponse {
        request.tradeDate?.let(TransactionTimeValidation::validateTradeDate)
        val now = Clock.System.now()
        val tz = TimeZoneContext.System.currentTimeZone()
        val updated: ResultRow? =
            transaction {
                val existing =
                    Transactions
                        .selectAll()
                        .where {
                            (Transactions.id eq transactionId) and (Transactions.userId eq userId)
                        }.forUpdate(ForUpdateOption.ForUpdate)
                        .singleOrNull()
                if (existing == null || existing[Transactions.deletedAt] != null) {
                    return@transaction null
                }

                val assetCode = request.assetCode ?: existing[Transactions.assetCode]
                val assetName = request.assetName ?: existing[Transactions.assetName]
                val type = request.type ?: existing[Transactions.type]
                val quantity = request.quantity ?: existing[Transactions.quantity]
                val price = request.price ?: existing[Transactions.price]
                val amount = request.amount ?: existing[Transactions.amount]
                TransactionValidation.validate(
                    assetCode = assetCode,
                    assetName = assetName,
                    type = type,
                    quantity = quantity,
                    price = price,
                    amount = amount,
                )

                val updatedAt = nextUpdatedAt(existing[Transactions.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE), now)
                val updatedCount =
                    Transactions.update({
                        (Transactions.id eq transactionId) and
                            (Transactions.userId eq userId) and
                            Transactions.deletedAt.isNull()
                    }) {
                        val tradeDate = request.tradeDate
                        if (request.assetCode != null) it[this.assetCode] = assetCode
                        if (request.assetName != null) it[this.assetName] = assetName
                        if (request.type != null) it[this.type] = type
                        if (request.quantity != null) it[this.quantity] = quantity
                        if (request.price != null) it[this.price] = price
                        if (request.amount != null) it[this.amount] = amount
                        if (tradeDate != null) {
                            it[this.tradeDate] = Instant.fromEpochMilliseconds(tradeDate).toLocalDateTime(tz)
                        }
                        it[this.updatedAt] = updatedAt.toLocalDateTime(tz)
                    }
                if (updatedCount == 0) {
                    return@transaction null
                }
                syncHints.recordTransactionChanged(userId, transactionId.toString(), originSessionId)

                Transactions.selectAll().where {
                    (Transactions.id eq transactionId) and
                        (Transactions.userId eq userId) and
                        Transactions.deletedAt.isNull()
                }.singleOrNull()
            }
        return updated?.toResponse() ?: throw NotFoundException("Transaction not found")
    }

    fun deleteTransaction(
        userId: Uuid,
        transactionId: Uuid,
        originSessionId: Uuid? = null,
    ): Boolean {
        val now = Clock.System.now()
        val tz = TimeZoneContext.System.currentTimeZone()
        return transaction {
            val existing =
                Transactions
                    .selectAll()
                    .where {
                        (Transactions.id eq transactionId) and (Transactions.userId eq userId)
                    }.forUpdate(ForUpdateOption.ForUpdate)
                    .singleOrNull() ?: throw NotFoundException("Transaction not found")
            if (existing[Transactions.deletedAt] != null) {
                // Repeated deletes are idempotent and keep the original tombstone timestamp.
                return@transaction false
            }

            val updatedAt = nextUpdatedAt(existing[Transactions.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE), now)
            val updatedCount =
                Transactions.update({
                    (Transactions.id eq transactionId) and
                        (Transactions.userId eq userId) and
                        Transactions.deletedAt.isNull()
                }) {
                    it[deletedAt] = now.toLocalDateTime(tz)
                    it[this.updatedAt] = updatedAt.toLocalDateTime(tz)
                }
            if (updatedCount == 0) {
                throw NotFoundException("Transaction not found")
            }
            syncHints.recordTransactionChanged(userId, transactionId.toString(), originSessionId)
            true
        }
    }

    private fun resolveExisting(
        userId: Uuid,
        existing: ResultRow,
        request: CreateTransactionRequest,
    ): CreateTransactionResult {
        val matches =
            existing[Transactions.userId] == userId &&
                existing[Transactions.deletedAt] == null &&
                matchesRequest(existing, request)
        if (!matches) {
            throw ConflictException(TRANSACTION_ID_CONFLICT_MESSAGE)
        }
        return CreateTransactionResult(transaction = existing.toResponse(), created = false)
    }

    private fun matchesRequest(row: ResultRow, request: CreateTransactionRequest): Boolean =
        row[Transactions.assetCode] == request.assetCode &&
            row[Transactions.assetName] == request.assetName &&
            row[Transactions.type] == request.type &&
            row[Transactions.quantity] == request.quantity &&
            row[Transactions.price] == request.price &&
            row[Transactions.amount] == request.amount &&
            row[Transactions.tradeDate].toInstant(
                TimeZoneContext.System.currentTimeZone(),
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds() ==
            request.tradeDate

    private fun selectById(id: Uuid): ResultRow? =
        Transactions.selectAll().where { Transactions.id eq id }.singleOrNull()

    private fun parseTransactionId(raw: String): Uuid =
        try {
            Uuid.parse(raw)
        } catch (_: IllegalArgumentException) {
            throw ValidationException("Invalid transaction id")
        }

    private fun resolveLimit(limit: Int?): Int {
        val resolved = limit ?: paginationConfig.defaultPageSize
        if (resolved !in 1..paginationConfig.maxPageSize) {
            throw ValidationException("Limit must be between 1 and ${paginationConfig.maxPageSize}")
        }
        return resolved
    }

    /**
     * Keeps `updatedAt` strictly increasing per record so a sync client positioned at the old
     * cursor always observes the change, even when the clock repeats a value or moves backwards.
     */
    private fun nextUpdatedAt(previous: Instant, now: Instant): Instant = maxOf(now, previous + 1.milliseconds)

    private fun ResultRow.toResponse(): TransactionResponse {
        val tz = TimeZoneContext.System.currentTimeZone()
        return TransactionResponse(
            id = this[Transactions.id].toString(),
            assetCode = this[Transactions.assetCode],
            assetName = this[Transactions.assetName],
            type = this[Transactions.type],
            quantity = this[Transactions.quantity],
            price = this[Transactions.price],
            amount = this[Transactions.amount],
            tradeDate = this[Transactions.tradeDate].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
            createdAt = this[Transactions.createdAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
            updatedAt = this[Transactions.updatedAt].toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds(),
            deletedAt = this[Transactions.deletedAt]?.toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE)?.toEpochMilliseconds(),
        )
    }

    private companion object {
        const val TRANSACTION_ID_CONFLICT_MESSAGE = "Transaction ID conflict"
        const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
