package com.yoke.gainful.feature.holdings.detail.components

import kotlin.test.Test
import kotlin.test.assertEquals

class PeriodLabelTest {
    @Test
    fun splitsChineseMinuteLabels() {
        assertEquals("1" to "分钟", splitPeriodLabel("1分钟"))
        assertEquals("15" to "分钟", splitPeriodLabel("15分钟"))
        assertEquals("60" to "分钟", splitPeriodLabel("60分钟"))
    }

    @Test
    fun splitsEnglishMinuteLabels() {
        assertEquals("5" to "min", splitPeriodLabel("5min"))
        assertEquals("30" to "min", splitPeriodLabel("30min"))
    }

    @Test
    fun labelsWithoutNumbersStayWhole() {
        assertEquals("" to "分钟", splitPeriodLabel("分钟"))
        assertEquals("" to "日线", splitPeriodLabel("日线"))
    }
}
