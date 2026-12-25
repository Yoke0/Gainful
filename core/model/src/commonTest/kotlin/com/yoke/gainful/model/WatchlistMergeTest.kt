package com.yoke.gainful.model

import kotlin.test.Test
import kotlin.test.assertEquals

class WatchlistMergeTest {
    @Test
    fun `local reorder wins and server additions append`() {
        val result =
            mergeWatchlist(
                base = entries("a", "b"),
                local = entries("b", "a"),
                server = entries("a", "b", "c"),
            )

        assertEquals(listOf("b", "a", "c"), result.map { it.quoteId })
    }

    @Test
    fun `server reorder wins when local did not reorder`() {
        val result =
            mergeWatchlist(
                base = entries("a", "b", "c"),
                local = entries("a", "b", "c"),
                server = entries("c", "b", "a"),
            )

        assertEquals(listOf("c", "b", "a"), result.map { it.quoteId })
    }

    @Test
    fun `removal on either side wins`() {
        val result =
            mergeWatchlist(
                base = entries("a", "b"),
                local = entries("a"),
                server = entries("a", "b", "c"),
            )

        assertEquals(listOf("a", "c"), result.map { it.quoteId })
    }

    @Test
    fun `both sides adding different entries keeps both`() {
        val result =
            mergeWatchlist(
                base = emptyList(),
                local = entries("x"),
                server = entries("y"),
            )

        assertEquals(listOf("x", "y"), result.map { it.quoteId })
    }

    @Test
    fun `first sync prefers local order and appends server-only entries`() {
        val result =
            mergeWatchlist(
                base = emptyList(),
                local = entries("b", "a"),
                server = entries("a", "b", "c"),
            )

        assertEquals(listOf("b", "a", "c"), result.map { it.quoteId })
    }

    @Test
    fun `follow time takes the later value`() {
        val result =
            mergeWatchlist(
                base = listOf(entry("a", 100L)),
                local = listOf(entry("a", 300L)),
                server = listOf(entry("a", 200L)),
            )

        assertEquals(300L, result.single().followedAt)
    }

    @Test
    fun `unknown follow time yields to a known value`() {
        val result =
            mergeWatchlist(
                base = emptyList(),
                local = listOf(entry("a", 0L)),
                server = listOf(entry("a", 500L)),
            )

        assertEquals(500L, result.single().followedAt)
    }

    @Test
    fun `moving an added entry before a base entry counts as local reorder`() {
        val result =
            mergeWatchlist(
                base = entries("a", "b"),
                local = entries("a", "x", "b"),
                server = entries("a", "b"),
            )

        assertEquals(listOf("a", "x", "b"), result.map { it.quoteId })
    }

    @Test
    fun `both reordering prefers local order`() {
        val result =
            mergeWatchlist(
                base = entries("a", "b", "c"),
                local = entries("b", "a", "c"),
                server = entries("c", "a", "b"),
            )

        assertEquals(listOf("b", "a", "c"), result.map { it.quoteId })
    }

    @Test
    fun `duplicate entries are deduplicated and keep the maximum time`() {
        val result =
            mergeWatchlist(
                base = emptyList(),
                local = listOf(entry("a", 100L), entry("a", 200L)),
                server = listOf(entry("a", 50L)),
            )

        assertEquals(listOf("a"), result.map { it.quoteId })
        assertEquals(200L, result.single().followedAt)
    }

    private fun entry(
        quoteId: String,
        followedAt: Long = 0L,
    ) = WatchlistEntry(quoteId = quoteId, followedAt = followedAt)

    private fun entries(vararg quoteIds: String): List<WatchlistEntry> =
        quoteIds.map { WatchlistEntry(it) }
}
