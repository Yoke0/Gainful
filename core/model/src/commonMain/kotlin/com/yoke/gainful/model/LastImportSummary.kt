package com.yoke.gainful.model

data class LastImportSummary(
    val at: Long = 0L,
    val fileName: String = "",
    val imported: Int = 0,
    val skipped: Int = 0,
)
