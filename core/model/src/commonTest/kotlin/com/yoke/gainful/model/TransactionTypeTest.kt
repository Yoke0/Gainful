package com.yoke.gainful.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class TransactionTypeTest {
    @Test
    fun `fromCode maps known transaction type codes`() {
        assertEquals(TransactionType.BUY, TransactionType.fromCode(0))
        assertEquals(TransactionType.SELL, TransactionType.fromCode(1))
        assertEquals(TransactionType.DIVIDEND, TransactionType.fromCode(2))
    }

    @Test
    fun `fromCode rejects unknown transaction type codes`() {
        assertFailsWith<IllegalArgumentException> { TransactionType.fromCode(3) }
        assertFailsWith<IllegalArgumentException> { TransactionType.fromCode(-1) }
        assertNull(TransactionType.fromCodeOrNull(3))
        assertNull(TransactionType.fromCodeOrNull(-1))
    }
}
