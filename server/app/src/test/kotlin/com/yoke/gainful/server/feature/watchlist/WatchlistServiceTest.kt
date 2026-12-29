package com.yoke.gainful.server.feature.watchlist

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistItemDto
import com.yoke.gainful.api.rest.WatchlistResponse
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.ConflictException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.testPasswordHash
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.uuid.Uuid

class WatchlistServiceTest {
    private lateinit var database: Database
    private lateinit var service: WatchlistService
    private lateinit var testUserId: Uuid
    private lateinit var otherUserId: Uuid

    @BeforeTest
    fun setup() {
        database =
            Database.connect(
                "jdbc:h2:mem:watchlist_${Uuid.random()};DB_CLOSE_DELAY=-1",
                driver = "org.h2.Driver",
            )
        transaction(database) {
            SchemaUtils.create(Users, UserWatchlists)
        }
        service = WatchlistService()
        testUserId = Uuid.random()
        otherUserId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "watchlist-user"
                it[usernameNormalized] = "watchlist-user"
                it[email] = "watchlist@test.com"
                it[emailNormalized] = "watchlist@test.com"
                it[passwordHash] = testPasswordHash()
            }
            Users.insert {
                it[id] = otherUserId
                it[username] = "watchlist-other"
                it[usernameNormalized] = "watchlist-other"
                it[email] = "watchlist-other@test.com"
                it[emailNormalized] = "watchlist-other@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, UserWatchlists)
        }
    }

    private fun item(
        quoteId: String = "1.600519",
        followedAt: Long = 1_736_955_000_000L,
    ) = WatchlistItemDto(quoteId = quoteId, followedAt = followedAt)

    private fun put(
        baseVersion: Long = 0L,
        items: List<WatchlistItemDto> = listOf(item()),
        userId: Uuid = testUserId,
    ) = service.putWatchlist(userId, PutWatchlistRequest(baseVersion = baseVersion, items = items)).response

    private fun rowCount(): Long = transaction { UserWatchlists.selectAll().count() }

    @Test
    fun `empty account returns version zero without creating a row`() {
        val response = service.getWatchlist(testUserId)

        assertEquals(0L, response.version)
        assertTrue(response.items.isEmpty())
        assertEquals(0L, response.updatedAt)
        assertEquals(0L, rowCount())
    }

    @Test
    fun `first put creates version one and preserves order`() {
        val response = put(items = listOf(item("1.600519"), item("0.000001", 1_736_955_000_001L)))

        assertEquals(1L, response.version)
        assertEquals(listOf("1.600519", "0.000001"), response.items.map { it.quoteId })
        assertEquals(response, service.getWatchlist(testUserId))
        assertEquals(1L, rowCount())
    }

    @Test
    fun `identical put does not bump version`() {
        val first = put()
        val second = put(baseVersion = first.version, items = first.items)

        assertEquals(first.version, second.version)
        assertEquals(first, second)
    }

    @Test
    fun `stale base version with different items conflicts`() {
        put()

        assertFailsWith<ConflictException> {
            put(baseVersion = 0L, items = listOf(item("0.000001")))
        }
        assertEquals(listOf("1.600519"), service.getWatchlist(testUserId).items.map { it.quoteId })
    }

    @Test
    fun `stale base version with identical items returns current snapshot`() {
        val first = put()
        val second = put(baseVersion = 0L, items = first.items)

        assertEquals(first, second)
    }

    @Test
    fun `later follow time updates an existing item and bumps version`() {
        val first = put(items = listOf(item(followedAt = 1_736_955_000_000L)))
        val second =
            put(baseVersion = first.version, items = listOf(item(followedAt = 1_736_955_001_000L)))

        assertEquals(2L, second.version)
        assertEquals(1_736_955_001_000L, second.items.single().followedAt)
    }

    @Test
    fun `earlier or zero follow time preserves the stored value`() {
        val first = put(items = listOf(item(followedAt = 1_736_955_002_000L)))

        val zero = put(baseVersion = first.version, items = listOf(item(followedAt = 0L)))
        val earlier =
            put(baseVersion = zero.version, items = listOf(item(followedAt = 1_736_955_001_000L)))

        assertEquals(first.version, zero.version)
        assertEquals(first.version, earlier.version)
        assertEquals(
            1_736_955_002_000L,
            service.getWatchlist(testUserId).items.single().followedAt,
        )
    }

    @Test
    fun `duplicate quote ids keep first position and maximum follow time`() {
        val response =
            put(
                items =
                    listOf(
                        item("1.600519", 1_736_955_000_000L),
                        item("0.000001", 1_736_955_000_050L),
                        item("1.600519", 1_736_955_000_200L),
                    ),
            )

        assertEquals(listOf("1.600519", "0.000001"), response.items.map { it.quoteId })
        assertEquals(1_736_955_000_200L, response.items.first().followedAt)
    }

    @Test
    fun `rejects more than one hundred items and invalid quote ids`() {
        assertFailsWith<ValidationException> {
            put(items = (1..101).map { item("q-$it") })
        }
        assertFailsWith<ValidationException> {
            put(items = listOf(item("bad id")))
        }
        assertEquals(0L, rowCount())
    }

    @Test
    fun `rejects negative base version and negative follow time`() {
        assertFailsWith<ValidationException> {
            put(baseVersion = -1L)
        }
        assertFailsWith<ValidationException> {
            put(items = listOf(item(followedAt = -1L)))
        }
    }

    @Test
    fun `normalizes unknown follow times and accepts bounded future times`() {
        val response =
            put(
                items =
                    listOf(
                        item("1.600519", followedAt = 1L),
                        item("0.000001", followedAt = Clock.System.now().toEpochMilliseconds() + 60_000L),
                    ),
            )

        assertEquals(0L, response.items.first().followedAt)
        assertTrue(response.items.last().followedAt > 0L)
    }

    @Test
    fun `rejects follow times too far in the future`() {
        assertFailsWith<ValidationException> {
            put(
                items =
                    listOf(
                        item(
                            "1.600519",
                            followedAt = Clock.System.now().toEpochMilliseconds() + 10L * 86_400_000L,
                        ),
                    ),
            )
        }
    }

    @Test
    fun `users are isolated`() {
        val mine = put(items = listOf(item("1.600519", 1_736_955_000_100L)))
        val theirs =
            put(userId = otherUserId, items = listOf(item("0.000001", 1_736_955_000_200L)))

        assertEquals(listOf("1.600519"), service.getWatchlist(testUserId).items.map { it.quoteId })
        assertEquals(listOf("0.000001"), service.getWatchlist(otherUserId).items.map { it.quoteId })
        assertEquals(1L, mine.version)
        assertEquals(1L, theirs.version)
        assertEquals(2L, rowCount())
    }

    @Test
    fun `removing an item bumps version and keeps the row`() {
        val first = put(items = listOf(item("1.600519"), item("0.000001")))
        val second = put(baseVersion = first.version, items = listOf(item("1.600519")))

        assertEquals(2L, second.version)
        assertEquals(listOf("1.600519"), service.getWatchlist(testUserId).items.map { it.quoteId })
        assertEquals(1L, rowCount())
    }

    @Test
    fun `concurrent first puts resolve to one row`() {
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val futures =
                (1..2).map {
                    executor.submit<Result<WatchlistResponse>> {
                        start.await()
                        runCatching { put(baseVersion = 0L, items = listOf(item("1.600519"))) }
                    }
                }
            start.countDown()
            val results = futures.map { it.get(15, TimeUnit.SECONDS) }

            assertTrue(results.all { it.isSuccess })
            assertEquals(1L, rowCount())
            assertEquals(1L, service.getWatchlist(testUserId).version)
        } finally {
            executor.shutdownNow()
        }
    }
}
