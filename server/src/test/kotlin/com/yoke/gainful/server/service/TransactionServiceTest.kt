package com.yoke.gainful.server.service

import com.yoke.gainful.api.CreateTransactionRequest
import com.yoke.gainful.api.TransactionResponse
import com.yoke.gainful.api.UpdateTransactionRequest
import com.yoke.gainful.server.config.TransactionPaginationConfig
import com.yoke.gainful.server.db.Transactions
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.testPasswordHash
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.uuid.Uuid

class TransactionServiceTest {
    private lateinit var database: Database
    private lateinit var transactionService: TransactionService
    private lateinit var testUserId: Uuid
    private lateinit var otherUserId: Uuid

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions)
        }

        transactionService = TransactionService()

        testUserId = Uuid.random()
        otherUserId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
            Users.insert {
                it[id] = otherUserId
                it[username] = "otheruser"
                it[usernameNormalized] = "otheruser"
                it[email] = "other@test.com"
                it[emailNormalized] = "other@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions)
        }
    }

    private fun request(
        id: String = Uuid.random().toString(),
        assetCode: String = "600519",
        assetName: String? = "贵州茅台",
        type: Int = 0,
        quantity: Double = 100.0,
        price: Double = 1800.0,
        amount: Double = 180000.0,
        tradeDate: Long = 1736955000000L,
    ) = CreateTransactionRequest(
        id = id,
        assetCode = assetCode,
        assetName = assetName,
        type = type,
        quantity = quantity,
        price = price,
        amount = amount,
        tradeDate = tradeDate,
    )

    private fun create(
        userId: Uuid = testUserId,
        request: CreateTransactionRequest = request(),
    ) = transactionService.createTransaction(userId, request)

    private fun insertTransaction(
        id: Uuid = Uuid.random(),
        userId: Uuid = testUserId,
        updatedAt: Instant,
        createdAt: Instant = updatedAt,
        deletedAt: Instant? = null,
        assetCode: String = "600519",
        tradeDate: Instant = Instant.fromEpochMilliseconds(1736955000000L),
    ): Uuid {
        val tz = TimeZoneContext.System.currentTimeZone()
        transaction(database) {
            Transactions.insert {
                it[Transactions.id] = id
                it[Transactions.userId] = userId
                it[Transactions.assetCode] = assetCode
                it[Transactions.assetName] = null
                it[Transactions.type] = 0
                it[Transactions.quantity] = 100.0
                it[Transactions.price] = 1800.0
                it[Transactions.amount] = 180000.0
                it[Transactions.tradeDate] = tradeDate.toLocalDateTime(tz)
                it[Transactions.createdAt] = createdAt.toLocalDateTime(tz)
                it[Transactions.updatedAt] = updatedAt.toLocalDateTime(tz)
                it[Transactions.deletedAt] = deletedAt?.toLocalDateTime(tz)
            }
        }
        return id
    }

    private fun transactionRow(id: Uuid) =
        transaction {
            Transactions.selectAll().where { Transactions.id eq id }.single()
        }

    @Test
    fun `createTransaction uses client supplied id and server timestamps`() {
        val request = request()
        val before = Clock.System.now()
        val result = create(request = request)
        val after = Clock.System.now()

        assertTrue(result.created)
        assertEquals(request.id, result.transaction.id)
        assertEquals("600519", result.transaction.assetCode)
        assertEquals(0, result.transaction.type)
        assertEquals(request.tradeDate, result.transaction.tradeDate)
        assertNull(result.transaction.deletedAt)
        assertTrue(result.transaction.createdAt >= before.toEpochMilliseconds())
        assertTrue(result.transaction.createdAt <= after.toEpochMilliseconds())
        assertEquals(result.transaction.createdAt, result.transaction.updatedAt)

        val tz = TimeZoneContext.System.currentTimeZone()
        val row = transactionRow(Uuid.parse(request.id))
        assertTrue(
            row[Transactions.createdAt].toInstant(
                tz,
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds() >= before.toEpochMilliseconds(),
        )
        assertTrue(
            row[Transactions.createdAt].toInstant(
                tz,
                TransitionHandler.USE_OFFSET_BEFORE,
            ).toEpochMilliseconds() <= after.toEpochMilliseconds(),
        )
        assertEquals(row[Transactions.createdAt], row[Transactions.updatedAt])
    }

    @Test
    fun `createTransaction is idempotent for identical replay`() {
        val request = request()
        val first = create(request = request)
        val second = create(request = request)

        assertTrue(first.created)
        assertFalse(second.created)
        assertEquals(first.transaction, second.transaction)
        val count = transaction { Transactions.selectAll().count() }
        assertEquals(1, count)
    }

    @Test
    fun `createTransaction rejects same id with different content`() {
        val request = request()
        create(request = request)

        assertFailsWith<ConflictException> {
            create(request = request.copy(quantity = 200.0))
        }
        assertEquals(1, transaction { Transactions.selectAll().count() })
    }

    @Test
    fun `createTransaction rejects soft deleted id`() {
        val request = request()
        create(request = request)
        transactionService.deleteTransaction(testUserId, Uuid.parse(request.id))

        assertFailsWith<ConflictException> {
            create(request = request)
        }
        val row = transactionRow(Uuid.parse(request.id))
        assertNotNull(row[Transactions.deletedAt])
    }

    @Test
    fun `createTransaction rejects id owned by another user without leaking ownership`() {
        val request = request()
        create(request = request)

        val failure =
            assertFailsWith<ConflictException> {
                create(userId = otherUserId, request = request)
            }
        assertEquals("Transaction ID conflict", failure.message)
        val row = transactionRow(Uuid.parse(request.id))
        assertEquals(testUserId, row[Transactions.userId])
    }

    @Test
    fun `createTransaction keeps same business fields with different ids`() {
        val first = create(request = request())
        val second = create(request = request())

        assertTrue(first.created)
        assertTrue(second.created)
        assertNotEquals(first.transaction.id, second.transaction.id)
        assertEquals(2, transaction { Transactions.selectAll().count() })
    }

    @Test
    fun `createTransaction rejects malformed id`() {
        val failure =
            assertFailsWith<ValidationException> {
                create(request = request(id = "not-a-uuid"))
            }
        assertEquals("Invalid transaction id", failure.message)
        assertEquals(0, transaction { Transactions.selectAll().count() })
    }

    @Test
    fun `create and update reject out of range trade dates`() {
        listOf(Long.MAX_VALUE, Long.MIN_VALUE).forEach { badTradeDate ->
            assertFailsWith<ValidationException> {
                create(request = request(tradeDate = badTradeDate))
            }
        }
        assertEquals(0, transaction { Transactions.selectAll().count() })

        val created = create(request = request())
        listOf(Long.MAX_VALUE, Long.MIN_VALUE).forEach { badTradeDate ->
            assertFailsWith<ValidationException> {
                transactionService.updateTransaction(
                    testUserId,
                    Uuid.parse(created.transaction.id),
                    UpdateTransactionRequest(tradeDate = badTradeDate),
                )
            }
        }
        assertEquals(
            created.transaction.tradeDate,
            transactionRow(Uuid.parse(created.transaction.id))[Transactions.tradeDate]
                .toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
                .toEpochMilliseconds(),
        )
    }

    @Test
    fun `createTransaction handles concurrent inserts of the same id`() {
        val request = request()
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                (1..2).map {
                    executor.submit<Result<TransactionService.CreateTransactionResult>> {
                        start.await()
                        runCatching { create(request = request) }
                    }
                }
            start.countDown()
            val results = futures.map { it.get(15, TimeUnit.SECONDS) }

            assertTrue(results.all { it.isSuccess })
            val createdCount = results.count { it.getOrThrow().created }
            assertEquals(1, createdCount)
            assertEquals(1, results.map { it.getOrThrow().transaction.id }.distinct().size)
            assertEquals(1, transaction { Transactions.selectAll().count() })
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `getTransactions orders by updatedAt then id ascending`() {
        val base = Instant.parse("2026-01-01T00:00:00.000001Z")
        val firstId = insertTransaction(id = Uuid.parse("00000000-0000-0000-0000-000000000002"), updatedAt = base)
        val secondId = insertTransaction(id = Uuid.parse("00000000-0000-0000-0000-000000000003"), updatedAt = base)
        val thirdId = insertTransaction(id = Uuid.parse("00000000-0000-0000-0000-000000000001"), updatedAt = base.plus(1.microseconds))

        val page = transactionService.getTransactions(testUserId, cursor = null, limit = null)

        assertEquals(listOf(firstId.toString(), secondId.toString(), thirdId.toString()), page.items.map { it.id })
        assertNotNull(page.nextCursor)
    }

    @Test
    fun `getTransactions includes tombstones and excludes other users`() {
        val activeId = insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:01Z"))
        val deletedId =
            insertTransaction(
                updatedAt = Instant.parse("2026-01-01T00:00:02Z"),
                deletedAt = Instant.parse("2026-01-01T00:00:02Z"),
            )
        insertTransaction(userId = otherUserId, updatedAt = Instant.parse("2026-01-01T00:00:03Z"))

        val page = transactionService.getTransactions(testUserId, cursor = null, limit = null)

        assertEquals(listOf(activeId.toString(), deletedId.toString()), page.items.map { it.id })
        assertNull(page.items.first().deletedAt)
        assertEquals(Instant.parse("2026-01-01T00:00:02Z").toEpochMilliseconds(), page.items.last().deletedAt)
    }

    @Test
    fun `getTransactions paginates without skip or duplicate for sub-millisecond timestamps`() {
        val base = Instant.parse("2026-01-01T00:00:00.000000Z")
        val expectedIds =
            listOf(
                insertTransaction(updatedAt = base.plus(1.microseconds)),
                insertTransaction(updatedAt = base.plus(1.microseconds)),
                insertTransaction(updatedAt = base.plus(2.microseconds)),
                insertTransaction(updatedAt = base.plus(2.microseconds)),
                insertTransaction(updatedAt = base.plus(2.microseconds)),
                insertTransaction(updatedAt = base.plus(3.microseconds)),
                insertTransaction(updatedAt = base.plus(1.milliseconds)),
            )
        val orderedIds =
            expectedIds.sortedWith(
                compareBy<Uuid> { id ->
                    transactionRow(id)[Transactions.updatedAt]
                }.thenBy { it.toString() },
            ).map { it.toString() }

        val collected = mutableListOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = transactionService.getTransactions(testUserId, cursor = cursor, limit = 3)
            pages += 1
            if (page.items.isNotEmpty()) {
                assertNotNull(page.nextCursor)
                collected += page.items.map { it.id }
            } else {
                assertNull(page.nextCursor)
            }
            cursor = page.nextCursor
        } while (cursor != null && pages < 10)

        assertEquals(orderedIds, collected)
        assertEquals(7, collected.distinct().size)
        assertEquals(4, pages)
    }

    @Test
    fun `getTransactions non empty page returns continuation cursor even below limit`() {
        insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:01Z"))
        insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:02Z"))

        val first = transactionService.getTransactions(testUserId, cursor = null, limit = 10)
        assertEquals(2, first.items.size)
        assertNotNull(first.nextCursor)

        val second = transactionService.getTransactions(testUserId, cursor = first.nextCursor, limit = 10)
        assertTrue(second.items.isEmpty())
        assertNull(second.nextCursor)
    }

    @Test
    fun `getTransactions uses configured default and maximum page sizes`() {
        val service =
            TransactionService(
                TransactionPaginationConfig(defaultPageSize = 2, maxPageSize = 3),
            )
        repeat(4) { index ->
            insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:0${index}Z"))
        }

        val defaultPage = service.getTransactions(testUserId, cursor = null, limit = null)
        assertEquals(2, defaultPage.items.size)
        assertNotNull(defaultPage.nextCursor)

        val maxPage = service.getTransactions(testUserId, cursor = null, limit = 3)
        assertEquals(3, maxPage.items.size)

        assertFailsWith<ValidationException> {
            service.getTransactions(testUserId, cursor = null, limit = 4)
        }
        assertFailsWith<ValidationException> {
            service.getTransactions(testUserId, cursor = null, limit = 0)
        }
    }

    @Test
    fun `getTransactions rejects invalid cursors and treats blank cursor as start`() {
        insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:01Z"))

        val invalidCursors =
            listOf(
                "not-a-cursor",
                encodeCursorPayload("v2|1|0|${Uuid.random()}"),
                encodeCursorPayload("v1|not-a-number|0|${Uuid.random()}"),
                encodeCursorPayload("v1|1|1000000000|${Uuid.random()}"),
                encodeCursorPayload("v1|9223372036854775807|0|${Uuid.random()}"),
                encodeCursorPayload("v1|-9223372036854775808|0|${Uuid.random()}"),
                encodeCursorPayload("v1|253402300800|0|${Uuid.random()}"),
                encodeCursorPayload("v1|1|0|not-a-uuid"),
                encodeCursorPayload("v1|1|0"),
            )
        invalidCursors.forEach { cursor ->
            assertFailsWith<ValidationException>("cursor=$cursor") {
                transactionService.getTransactions(testUserId, cursor = cursor, limit = null)
            }
        }

        val blank = transactionService.getTransactions(testUserId, cursor = "   ", limit = null)
        assertEquals(1, blank.items.size)
        assertNotNull(blank.nextCursor)
    }

    @Test
    fun `getTransactionById returns active own record and hides deleted or foreign records`() {
        val id = insertTransaction(updatedAt = Instant.parse("2026-01-01T00:00:01Z"))
        assertEquals(id.toString(), transactionService.getTransactionById(testUserId, id)?.id)
        assertNull(transactionService.getTransactionById(otherUserId, id))
        assertNull(transactionService.getTransactionById(testUserId, Uuid.random()))

        transactionService.deleteTransaction(testUserId, id)
        assertNull(transactionService.getTransactionById(testUserId, id))
    }

    @Test
    fun `updateTransaction updates fields and advances updatedAt`() {
        val request = request()
        val created = create(request = request).transaction
        val id = Uuid.parse(created.id)

        val updated =
            transactionService.updateTransaction(
                testUserId,
                id,
                UpdateTransactionRequest(
                    assetName = "New Name",
                    quantity = 200.0,
                    amount = 360000.0,
                    tradeDate = 1737041400000L,
                ),
            )

        assertEquals("New Name", updated.assetName)
        assertEquals(200.0, updated.quantity)
        assertEquals(360000.0, updated.amount)
        assertEquals(1737041400000L, updated.tradeDate)
        assertEquals(created.createdAt, updated.createdAt)
        assertTrue(updated.updatedAt > created.updatedAt)

        val row = transactionRow(id)
        assertEquals(
            Instant.fromEpochMilliseconds(1737041400000L),
            row[Transactions.tradeDate].toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE),
        )
    }

    @Test
    fun `updateTransaction advances updatedAt monotonically even when the clock is behind`() {
        val future = Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds() + 1.hours.inWholeMilliseconds)
        val id = insertTransaction(updatedAt = future)

        val updated =
            transactionService.updateTransaction(
                testUserId,
                id,
                UpdateTransactionRequest(quantity = 250.0),
            )

        val stored =
            transactionRow(
                id,
            )[Transactions.updatedAt].toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
        assertEquals(future.plus(1.milliseconds), stored)
        assertEquals(stored.toEpochMilliseconds(), updated.updatedAt)
    }

    @Test
    fun `concurrent updates keep updatedAt monotonic`() {
        val created = create(request = request())
        val id = Uuid.parse(created.transaction.id)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                (1..2).map { attempt ->
                    executor.submit<Result<TransactionResponse>> {
                        start.await()
                        runCatching {
                            transactionService.updateTransaction(
                                testUserId,
                                id,
                                UpdateTransactionRequest(quantity = attempt * 10.0),
                            )
                        }
                    }
                }
            start.countDown()
            val results = futures.map { it.get(15, TimeUnit.SECONDS) }

            assertTrue(results.all { it.isSuccess })
            val initial = Instant.fromEpochMilliseconds(created.transaction.updatedAt)
            assertTrue(
                transactionRow(
                    id,
                )[Transactions.updatedAt].toInstant(
                    TimeZoneContext.System.currentTimeZone(),
                    TransitionHandler.USE_OFFSET_BEFORE,
                ) > initial,
            )
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `concurrent update and delete keep the tombstone updatedAt monotonic`() {
        val created = create(request = request())
        val id = Uuid.parse(created.transaction.id)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val updateFuture =
                executor.submit<Result<TransactionResponse>> {
                    start.await()
                    runCatching {
                        transactionService.updateTransaction(
                            testUserId,
                            id,
                            UpdateTransactionRequest(quantity = 250.0),
                        )
                    }
                }
            val deleteFuture =
                executor.submit<Result<Unit>> {
                    start.await()
                    runCatching { transactionService.deleteTransaction(testUserId, id) }
                }
            start.countDown()
            val updateResult = updateFuture.get(15, TimeUnit.SECONDS)
            val deleteResult = deleteFuture.get(15, TimeUnit.SECONDS)

            assertTrue(deleteResult.isSuccess)
            val row = transactionRow(id)
            assertNotNull(row[Transactions.deletedAt])
            val initial = Instant.fromEpochMilliseconds(created.transaction.updatedAt)
            val storedUpdatedAt =
                row[Transactions.updatedAt].toInstant(
                    TimeZoneContext.System.currentTimeZone(),
                    TransitionHandler.USE_OFFSET_BEFORE,
                )
            assertTrue(storedUpdatedAt > initial)
            updateResult.getOrNull()?.let { updated ->
                assertTrue(storedUpdatedAt >= Instant.fromEpochMilliseconds(updated.updatedAt))
            }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `updateTransaction rejects missing foreign and deleted records`() {
        val foreignId = insertTransaction(userId = otherUserId, updatedAt = Instant.parse("2026-01-01T00:00:01Z"))
        val deletedId =
            insertTransaction(
                updatedAt = Instant.parse("2026-01-01T00:00:02Z"),
                deletedAt = Instant.parse("2026-01-01T00:00:02Z"),
            )

        assertFailsWith<NotFoundException> {
            transactionService.updateTransaction(testUserId, Uuid.random(), UpdateTransactionRequest(quantity = 1.0))
        }
        assertFailsWith<NotFoundException> {
            transactionService.updateTransaction(testUserId, foreignId, UpdateTransactionRequest(quantity = 1.0))
        }
        assertFailsWith<NotFoundException> {
            transactionService.updateTransaction(testUserId, deletedId, UpdateTransactionRequest(quantity = 1.0))
        }
        assertNull(transactionRow(foreignId)[Transactions.deletedAt])
        assertEquals(100.0, transactionRow(foreignId)[Transactions.quantity])
    }

    @Test
    fun `deleteTransaction sets tombstone timestamps and is idempotent`() {
        val created = create().transaction
        val id = Uuid.parse(created.id)
        val beforeDelete = Clock.System.now()

        transactionService.deleteTransaction(testUserId, id)
        val firstDelete = transactionRow(id)
        val tz = TimeZoneContext.System.currentTimeZone()
        val deletedAt = firstDelete[Transactions.deletedAt]?.toInstant(tz, TransitionHandler.USE_OFFSET_BEFORE)
        assertNotNull(deletedAt)
        assertTrue(deletedAt.toEpochMilliseconds() >= beforeDelete.toEpochMilliseconds())
        assertTrue(
            firstDelete[Transactions.updatedAt].toInstant(
                tz,
                TransitionHandler.USE_OFFSET_BEFORE,
            ) > Instant.fromEpochMilliseconds(created.updatedAt),
        )
        assertTrue(deletedAt.toEpochMilliseconds() >= created.updatedAt)

        transactionService.deleteTransaction(testUserId, id)
        val secondDelete = transactionRow(id)
        assertEquals(firstDelete[Transactions.deletedAt], secondDelete[Transactions.deletedAt])
        assertEquals(firstDelete[Transactions.updatedAt], secondDelete[Transactions.updatedAt])

        val page = transactionService.getTransactions(testUserId, cursor = null, limit = null)
        assertEquals(1, page.items.size)
        assertEquals(deletedAt.toEpochMilliseconds(), page.items.single().deletedAt)
    }

    @Test
    fun `deleteTransaction rejects missing and foreign records`() {
        val foreignId = insertTransaction(userId = otherUserId, updatedAt = Instant.parse("2026-01-01T00:00:01Z"))

        assertFailsWith<NotFoundException> {
            transactionService.deleteTransaction(testUserId, Uuid.random())
        }
        assertFailsWith<NotFoundException> {
            transactionService.deleteTransaction(testUserId, foreignId)
        }
        assertNull(transactionRow(foreignId)[Transactions.deletedAt])
    }

    private fun encodeCursorPayload(payload: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray(Charsets.UTF_8))
}
