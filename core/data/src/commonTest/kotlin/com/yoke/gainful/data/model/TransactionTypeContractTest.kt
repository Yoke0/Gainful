package com.yoke.gainful.data.model

import com.yoke.gainful.api.rest.TransactionTypeCode
import com.yoke.gainful.model.TransactionType
import kotlin.test.Test
import kotlin.test.assertEquals

class TransactionTypeContractTest {
    @Test
    fun `domain transaction type values match the shared API codes`() {
        assertEquals(TransactionTypeCode.BUY, TransactionType.BUY.value)
        assertEquals(TransactionTypeCode.SELL, TransactionType.SELL.value)
        assertEquals(TransactionTypeCode.DIVIDEND, TransactionType.DIVIDEND.value)
    }
}
