package com.yoke.gainful.domain.usecase.dashboard

import com.yoke.gainful.common.extensions.toLocalDate
import com.yoke.gainful.common.time.TimeProvider
import com.yoke.gainful.data.repository.KLineCacheRepository
import com.yoke.gainful.data.repository.PnlCacheRepository
import com.yoke.gainful.model.KLine
import com.yoke.gainful.model.PnlCell
import com.yoke.gainful.model.PnlData
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import com.yoke.gainful.model.StockPnlDetail
import com.yoke.gainful.model.Transaction
import com.yoke.gainful.model.TransactionType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

class GetPnlDataUseCase(
    private val pnlCacheRepository: PnlCacheRepository,
    private val kLineCacheRepository: KLineCacheRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        transactions: List<Transaction>,
        periodType: PnlPeriodType,
        year: Int,
        month: Int,
    ): PnlData {
        val time = timeContext()
        val dailyPnl = getDailyPnlFromCache(transactions, time)
        val firstTxDate = getFirstTransactionDate(transactions, time.timeZone)

        return when (periodType) {
            PnlPeriodType.DAY -> getDayPnl(dailyPnl, year, month, firstTxDate, time)
            PnlPeriodType.WEEK -> getWeekPnl(dailyPnl, year, month, time)
            PnlPeriodType.MONTH -> getMonthPnl(dailyPnl, year, time)
            PnlPeriodType.YEAR -> getYearPnl(dailyPnl, time)
        }
    }

    suspend fun getStockPnlDetails(
        transactions: List<Transaction>,
        date: LocalDate,
        endDate: LocalDate = date,
        stockNames: Map<String, String> = emptyMap(),
    ): List<StockPnlDetail> =
        getStockPnlDetailsInternal(transactions, date, endDate, stockNames, timeContext())

    private suspend fun getStockPnlDetailsInternal(
        transactions: List<Transaction>,
        date: LocalDate,
        endDate: LocalDate,
        stockNames: Map<String, String>,
        time: TimeContext,
    ): List<StockPnlDetail> {
        val dailyPositions = computeDailyPositions(transactions, time)
        val klineData = fetchKlineData(transactions)
        val transactionsByDate = transactions.groupBy { it.tradeDate.toLocalDate(time.timeZone) }

        // Aggregate details across date range
        val aggregated = mutableMapOf<String, StockPnlDetail>()

        var currentDate = date
        while (currentDate <= endDate) {
            val positions = dailyPositions[currentDate] ?: emptyMap()
            val dayTransactions = transactionsByDate[currentDate].orEmpty().groupBy { it.assetId }
            val assetIds = positions.filterValues { it > 0.0 }.keys + dayTransactions.keys

            // Process every asset once per day, regardless of earlier dates or dividend records.
            for (assetId in assetIds) {
                val assetTransactions = dayTransactions[assetId].orEmpty()
                val buys = assetTransactions.filter { it.type == TransactionType.BUY }
                val sells = assetTransactions.filter { it.type == TransactionType.SELL }
                val heldQuantity = ((positions[assetId] ?: 0.0) - sells.sumOf { it.quantity }).coerceAtLeast(0.0)
                val dateStr = currentDate.toString()
                val klines = klineData[assetId].orEmpty()
                val kline = klines.find { it.date == dateStr }
                val yesterdayClose = klines.filter { it.date < dateStr }.maxByOrNull { it.date }?.close
                val positionPnl = (kline?.changeAmount ?: 0.0) * heldQuantity
                val tradePnl =
                    buys.sumOf { tx -> if (kline != null) (kline.close - tx.price) * tx.quantity else 0.0 } +
                        sells.sumOf { tx -> if (yesterdayClose != null) (tx.price - yesterdayClose) * tx.quantity else 0.0 }
                val buyFee = buys.sumOf { it.fee }
                val sellFee = sells.sumOf { it.fee }
                val dividend = assetTransactions.filter { it.type == TransactionType.DIVIDEND }.sumOf { it.amount }
                val trades = buys + sells
                val existing = aggregated[assetId] ?: StockPnlDetail(assetId = assetId, stockName = stockNames[assetId] ?: assetId)

                aggregated[assetId] =
                    existing.copy(
                        positionPnl = existing.positionPnl + positionPnl,
                        positionQuantity = existing.positionQuantity + heldQuantity,
                        tradePnl = existing.tradePnl + tradePnl,
                        tradeType = existing.tradeType ?: trades.firstOrNull()?.type,
                        tradePrice = existing.tradePrice ?: trades.firstOrNull()?.price,
                        tradeQuantity = existing.tradeQuantity + trades.sumOf { it.quantity },
                        fee = existing.fee + buyFee + sellFee,
                        buyFee = existing.buyFee + buyFee,
                        sellFee = existing.sellFee + sellFee,
                        dividend = existing.dividend + dividend,
                        dailyPnl = existing.dailyPnl + positionPnl + tradePnl,
                    )
            }

            currentDate = currentDate.plus(1, DateTimeUnit.DAY)
        }

        return aggregated.values.sortedByDescending { it.pnl }
    }

    /**
     * Returns the net PnL for each trading day from [startDate] through today.
     *
     * Daily PnL is market movement + intraday trade PnL - fees. Dividends are intentionally
     * excluded: they are displayed separately in the P&L detail sheet and never affect PnL.
     */
    suspend fun getHoldingDailyPnl(
        transactions: List<Transaction>,
        assetIds: List<String>,
        startDate: LocalDate,
    ): Map<String, List<Double>> {
        val time = timeContext()
        if (assetIds.isEmpty() || startDate > time.today) return emptyMap()

        val dailyPositions = computeDailyPositions(transactions, time)
        val today = time.today
        val transactionsByAsset = transactions.groupBy { it.assetId }

        return assetIds.distinct().associateWith { assetId ->
            val assetTransactions = transactionsByAsset[assetId].orEmpty()
            val firstTradeDate =
                assetTransactions.minOfOrNull { it.tradeDate.toLocalDate(time.timeZone) } ?: return@associateWith emptyList()
            val klines =
                kLineCacheRepository
                    .getByAssetId(assetId)
                    .mapNotNull { kline ->
                        runCatching { LocalDate.parse(kline.date) }.getOrNull()?.let { date -> date to kline }
                    }.filter { (date, _) -> date <= today && date >= firstTradeDate }
                    .sortedBy { (date, _) -> date }

            if (klines.isEmpty()) return@associateWith emptyList()

            // Keep the full series for previous-close lookups; only the output range is clipped.
            klines.filter { (date, _) -> date >= startDate }.map { (date, kline) ->
                val dayTransactions = assetTransactions.filter { it.tradeDate.toLocalDate(time.timeZone) == date }
                val startQuantity = dailyPositions[date]?.get(assetId) ?: 0.0
                val sellQuantity =
                    dayTransactions
                        .filter { it.type == TransactionType.SELL }
                        .sumOf { it.quantity }
                val positionQuantity = (startQuantity - sellQuantity).coerceAtLeast(0.0)
                val positionPnl = kline.changeAmount * positionQuantity
                val previousClose =
                    klines.lastOrNull { (previousDate, _) -> previousDate < date }?.second?.close
                        ?: (kline.close - kline.changeAmount)
                val tradePnl =
                    dayTransactions.sumOf { tx ->
                        when (tx.type) {
                            TransactionType.BUY -> (kline.close - tx.price) * tx.quantity
                            TransactionType.SELL -> (tx.price - previousClose) * tx.quantity
                            TransactionType.DIVIDEND -> 0.0
                        }
                    }
                val fee =
                    dayTransactions
                        .filter { it.type == TransactionType.BUY || it.type == TransactionType.SELL }
                        .sumOf { it.fee }
                positionPnl + tradePnl - fee
            }
        }
    }

    // region Cache reading

    private suspend fun getDailyPnlFromCache(
        transactions: List<Transaction>,
        time: TimeContext,
    ): Map<LocalDate, Double> {
        val firstTxDate = getFirstTransactionDate(transactions, time.timeZone) ?: return emptyMap()
        val currentDate = time.today
        val cached = pnlCacheRepository.getDailyPnl(firstTxDate.toString(), currentDate.toString())
        val dailyPnl = cached.mapKeys { LocalDate.parse(it.key) }.toMutableMap()
        // Older caches included dividends. Recalculate affected dates instead of subtracting an
        // amount that may already have been excluded by a newer cache writer.
        val dividendDates =
            transactions
                .filter { it.type == TransactionType.DIVIDEND }
                .map { it.tradeDate.toLocalDate(time.timeZone) }
                .filter { it <= currentDate }
                .distinct()
        for (date in dividendDates) {
            dailyPnl[date] = getStockPnlDetailsInternal(transactions, date, date, emptyMap(), time).sumOf { it.pnl }
        }
        return dailyPnl
    }

    private fun getFirstTransactionDate(
        transactions: List<Transaction>,
        timeZone: TimeZone,
    ): LocalDate? {
        if (transactions.isEmpty()) return null
        return transactions.minOfOrNull { it.tradeDate.toLocalDate(timeZone) }
    }

    // endregion

    // region Period rendering

    private fun getDayPnl(
        dailyPnl: Map<LocalDate, Double>,
        year: Int,
        month: Int,
        firstTxDate: LocalDate? = null,
        time: TimeContext,
    ): PnlData {
        val today = time.today
        val daysInMonth = daysInMonth(year, month)
        val cells = mutableListOf<PnlCell>()

        val firstDayOfMonth = LocalDate(year, month, 1)
        val firstDayOfWeek = (firstDayOfMonth.dayOfWeek.ordinal + 1) % 7

        for (i in 0 until firstDayOfWeek) {
            cells.add(PnlCell(year = year, month = month, day = 0, dayOfWeek = i, value = null, isEmpty = true, isPadding = true))
        }

        for (day in 1..daysInMonth) {
            val date = LocalDate(year, month, day)
            val isFuture = date > today
            val isBeforeTransaction = firstTxDate != null && date < firstTxDate
            val dayPnl = if (isFuture || date.isWeekend()) null else dailyPnl[date]

            cells.add(
                PnlCell(
                    year = year,
                    month = month,
                    day = day,
                    dayOfWeek = (date.dayOfWeek.ordinal + 1) % 7,
                    value = dayPnl,
                    isCurrent = date == today,
                    isEmpty = dayPnl == null || dayPnl == 0.0,
                    isFuture = isFuture,
                    isBeforeTransaction = isBeforeTransaction,
                ),
            )
        }

        return PnlData(
            period = PnlPeriod(type = PnlPeriodType.DAY, year = year, month = month),
            totalPnl = cells.mapNotNull { it.value }.sum(),
            cells = cells,
        )
    }

    private fun getWeekPnl(
        dailyPnl: Map<LocalDate, Double>,
        year: Int,
        month: Int,
        time: TimeContext,
    ): PnlData {
        val today = time.today
        val firstDayOfMonth = LocalDate(year, month, 1)
        val lastDayOfMonth = firstDayOfMonth.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)

        // Find the first Monday on or before the first day of the month
        var currentWeekStart = firstDayOfMonth
        while (currentWeekStart.dayOfWeek != DayOfWeek.MONDAY) {
            currentWeekStart = currentWeekStart.minus(1, DateTimeUnit.DAY)
        }

        val weeksInMonth = mutableListOf<List<LocalDate>>()
        while (currentWeekStart <= lastDayOfMonth) {
            val week =
                (0..6).mapNotNull { offset ->
                    val date = currentWeekStart.plus(offset.toLong(), DateTimeUnit.DAY)
                    if (date in firstDayOfMonth..lastDayOfMonth) date else null
                }
            if (week.isNotEmpty()) {
                weeksInMonth.add(week)
            }
            currentWeekStart = currentWeekStart.plus(7, DateTimeUnit.DAY)
        }

        val cells = mutableListOf<PnlCell>()
        var weekNumber = getWeekNumber(firstDayOfMonth)

        for (week in weeksInMonth) {
            // Calculate PnL only for elapsed trading days.
            val pastTradingDays = week.filter { it <= today && !it.isWeekend() }
            val weekPnl = pastTradingDays.sumOf { dailyPnl[it] ?: 0.0 }
            val hasPastDays = pastTradingDays.isNotEmpty()

            cells.add(
                PnlCell(
                    year = year,
                    month = month,
                    week = weekNumber,
                    weekStartDay = week.first().day,
                    weekEndDay = week.last().day,
                    value = if (hasPastDays) weekPnl else null,
                    isCurrent = week.any { it == today },
                    isEmpty = !hasPastDays || weekPnl == 0.0,
                ),
            )
            weekNumber++
        }

        return PnlData(
            period =
                PnlPeriod(
                    type = PnlPeriodType.WEEK,
                    year = year,
                    month = month,
                    startDay = firstDayOfMonth.day,
                    endDay = lastDayOfMonth.day,
                ),
            totalPnl = cells.mapNotNull { it.value }.sum(),
            cells = cells,
        )
    }

    private fun getMonthPnl(
        dailyPnl: Map<LocalDate, Double>,
        year: Int,
        time: TimeContext,
    ): PnlData {
        val today = time.today
        val cells = mutableListOf<PnlCell>()

        for (month in 1..12) {
            val isFuture = LocalDate(year, month, 1) > today
            val monthPnl =
                if (isFuture) {
                    0.0
                } else {
                    (1..daysInMonth(year, month)).sumOf { day ->
                        val date = LocalDate(year, month, day)
                        if (date.isWeekend()) 0.0 else dailyPnl[date] ?: 0.0
                    }
                }

            cells.add(
                PnlCell(
                    year = year,
                    month = month,
                    value = if (isFuture) null else monthPnl,
                    isCurrent = year == today.year && month == today.month.ordinal + 1,
                    isEmpty = isFuture || monthPnl == 0.0,
                ),
            )
        }

        return PnlData(
            period = PnlPeriod(type = PnlPeriodType.MONTH, year = year),
            totalPnl = cells.mapNotNull { it.value }.sum(),
            cells = cells,
        )
    }

    private fun getYearPnl(
        dailyPnl: Map<LocalDate, Double>,
        time: TimeContext,
    ): PnlData {
        val today = time.today
        val cells = mutableListOf<PnlCell>()
        val firstYear = dailyPnl.keys.minOfOrNull { it.year } ?: today.year

        for (year in firstYear..today.year) {
            val isFuture = year > today.year
            val yearPnl =
                if (isFuture) {
                    0.0
                } else {
                    (1..12).sumOf { month ->
                        (1..daysInMonth(year, month)).sumOf { day ->
                            val date = LocalDate(year, month, day)
                            if (date.isWeekend()) 0.0 else dailyPnl[date] ?: 0.0
                        }
                    }
                }

            cells.add(
                PnlCell(
                    year = year,
                    value = if (isFuture) null else yearPnl,
                    isCurrent = year == today.year,
                    isEmpty = isFuture || yearPnl == 0.0,
                ),
            )
        }

        return PnlData(
            period = PnlPeriod(type = PnlPeriodType.YEAR, year = today.year),
            totalPnl = cells.mapNotNull { it.value }.sum(),
            cells = cells,
        )
    }

    // endregion

    // region Stock detail helpers

    private suspend fun fetchKlineData(transactions: List<Transaction>): Map<String, List<KLine>> {
        val assetIds = transactions.map { it.assetId }.distinct()
        return assetIds.associateWith { kLineCacheRepository.getByAssetId(it) }
    }

    suspend fun hasKLineDataForDate(date: LocalDate, transactions: List<Transaction>): Boolean {
        val klineData = fetchKlineData(transactions)
        val dateStr = date.toString()
        return klineData.values.any { klines -> klines.any { it.date == dateStr } }
    }

    private fun computeDailyPositions(
        transactions: List<Transaction>,
        time: TimeContext,
    ): Map<LocalDate, Map<String, Double>> {
        if (transactions.isEmpty()) return emptyMap()

        val sortedTransactions = transactions.sortedBy { it.tradeDate }
        val positions = mutableMapOf<String, Double>()
        val startOfDayPositions = mutableMapOf<LocalDate, Map<String, Double>>()

        var currentDate: LocalDate? = null

        for (tx in sortedTransactions) {
            val txDate = tx.tradeDate.toLocalDate(time.timeZone)

            if (currentDate != txDate) {
                if (currentDate != null) {
                    startOfDayPositions[txDate] = positions.toMap()
                } else {
                    startOfDayPositions[txDate] = emptyMap()
                }
                currentDate = txDate
            } else if (txDate !in startOfDayPositions) {
                startOfDayPositions[txDate] = positions.toMap()
            }

            when (tx.type) {
                TransactionType.BUY -> {
                    positions[tx.assetId] = (positions[tx.assetId] ?: 0.0) + tx.quantity
                }

                TransactionType.SELL -> {
                    positions[tx.assetId] = (positions[tx.assetId] ?: 0.0) - tx.quantity
                }

                TransactionType.DIVIDEND -> {}
            }
        }

        val firstDate = startOfDayPositions.keys.minOrNull() ?: return startOfDayPositions
        val today = time.today
        var lastPosition = emptyMap<String, Double>()

        var currentDateIter = firstDate
        while (currentDateIter <= today) {
            if (startOfDayPositions.containsKey(currentDateIter)) {
                lastPosition = startOfDayPositions.getValue(currentDateIter).toMutableMap()
                sortedTransactions
                    .filter { it.tradeDate.toLocalDate(time.timeZone) == currentDateIter }
                    .forEach { tx ->
                        when (tx.type) {
                            TransactionType.BUY -> {
                                lastPosition[tx.assetId] = (lastPosition[tx.assetId] ?: 0.0) + tx.quantity
                            }

                            TransactionType.SELL -> {
                                lastPosition[tx.assetId] = (lastPosition[tx.assetId] ?: 0.0) - tx.quantity
                            }

                            TransactionType.DIVIDEND -> {}
                        }
                    }
            } else if (lastPosition.isNotEmpty()) {
                startOfDayPositions[currentDateIter] = lastPosition.toMap()
            }
            currentDateIter = currentDateIter.plus(1, DateTimeUnit.DAY)
        }

        return startOfDayPositions
    }

    // endregion

    // region Utilities

    private fun LocalDate.isWeekend(): Boolean =
        dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

    private fun timeContext(): TimeContext {
        val timeZone = timeProvider.timeZone()
        return TimeContext(
            today = timeProvider.now().toLocalDateTime(timeZone).date,
            timeZone = timeZone,
        )
    }

    private fun getWeekNumber(date: LocalDate): Int {
        val firstDayOfYear = LocalDate(date.year, 1, 1)
        return (date.dayOfYear - firstDayOfYear.dayOfYear) / 7 + 1
    }

    private fun daysInMonth(year: Int, month: Int): Int =
        when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            else -> 30
        }

    private data class TimeContext(
        val today: LocalDate,
        val timeZone: TimeZone,
    )

    // endregion
}
