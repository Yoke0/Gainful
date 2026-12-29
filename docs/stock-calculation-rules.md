# Gainful Stock Calculation Rules

This document describes all stock-related calculation formulas and business logic in the Gainful project.

---

## 1. Data Models

### Transaction

| Field | Type | Description |
|-------|------|-------------|
| `assetId` | String | Asset identifier (unifiedCode) |
| `type` | TransactionType | BUY / SELL / DIVIDEND |
| `quantity` | Double | Number of shares |
| `price` | Double | Execution price |
| `amount` | Double | Total cash amount (includes fees for BUY) |
| `tradeDate` | Long | Trade date (epoch ms) |
| `fee` | Double | Computed property, not persisted |

**Fee formula** (`Transaction.kt`):

```
BUY:      fee = amount - price × quantity
SELL:     fee = price × quantity - amount
DIVIDEND: fee = 0.0
```

> For BUY, `amount` includes the commission. For SELL, `amount` excludes the commission.

### KLine

| Field | Description |
|-------|-------------|
| `date` | Date string (yyyy-MM-dd) |
| `close` | Closing price |
| `changeAmount` | Price change (today close − previous close) |
| `changePercent` | Price change percentage (%) |

---

## 2. Holdings Calculation

### 2.1 Basic Holdings (GetHoldingsUseCase)

Grouped by `assetId`, sorted by `timestamp`, processed chronologically:

```
BUY:      totalBuys += amount;  quantity += quantity
SELL:     totalSells += amount;  quantity -= quantity
DIVIDEND: totalDividends += amount
```

Result: returns `Holding(quantity, averageCost = (totalBuys - totalDividends - totalSells) / quantity)` when `quantity > 0`.

### 2.2 Display Holdings (GetHoldingsDisplayUseCase)

Same cost-basis logic, additionally accumulates `totalBuys`, `totalSells`, `totalDividends`:

```
BUY:      totalBuys += amount;  quantity += quantity
SELL:     totalSells += amount;  quantity -= quantity
DIVIDEND: totalDividends += amount
```

Average cost: `averageCost = (totalBuys - totalDividends - totalSells) / quantity`

### 2.3 HoldingDisplay Computed Properties (`HoldingDisplay.kt`)

```
totalMarketValue = currentPrice × quantity
totalCost        = averageCost × quantity = totalBuys - totalDividends - totalSells
totalGain        = totalMarketValue - totalCost = -totalBuys + totalSells + totalDividends + totalMarketValue
```

The holdings page's **today PnL** uses current quotes and same-day transactions (dates use the system time zone, consistent with dashboard calculations):

```
todayNetQuantity = todayBuyQuantity - todaySellQuantity
todayCashFlow    = todaySellAmounts - todayBuyAmounts
dayPnl           = changeAmount × currentQuantity + preClose × todayNetQuantity + todayCashFlow
```

Transaction amounts already include BUY fees and exclude SELL fees, so fees must not be subtracted again. Same-day dividends are retained for display but excluded from `dayPnl`. Cumulative `totalCost`, `totalGain`, and closed-position realized gain still include dividend cash flows; they are not the sum of dividend-excluding daily PnL. Without a quote, `dayPnl` is zero and the detail UI displays `--`. This holding-level metric covers currently held assets, not realized daily PnL for assets that are already fully closed.

### 2.4 Closed Positions (GetClosedPositionsUseCase)

Returned when `quantity == 0` AND `totalSells > 0`:

```
realizedGain        = -totalBuys + totalSells + totalDividends
realizedGainPercent = (realizedGain / totalBuys) × 100    // when totalBuys > 0
```

Closed-position realised gains are included in the portfolio's historical P&L; they are not part of daily P&L or the holdings overview's holding P&L.

### 2.5 Stock Detail Insights (`GetStockDetailUseCase` / `StockDetailUiState`)

- `holdingDays`: for `HOLDING`, the number of days from the first BUY date to the latest cached daily K-line date not after today (falling back to today); for `CLOSED`, from the first BUY date to the last sell date. Returns `null` without BUY transactions or for `NONE`. Dates use the app time zone.
- `breakEvenPercent = (averageCost / currentPrice - 1) × 100`: positive when the price is below the diluted cost, shown as distance to break-even (距回本); negative when the price is above cost, shown as safety cushion (安全垫) using the absolute value.
- `peDynamic` comes from EastMoney single-quote field `f162` and displays `--` when unavailable.

---

## 3. Daily PnL Calculation

### 3.1 Position Snapshots (ComputePnlUseCase)

Algorithm: `computeDailyPositions()` backfills from the first transaction date:

1. Sort all transactions by `tradeDate`
2. At each new date boundary, snapshot current holdings as that date's **start-of-day position**
3. Apply that day's transactions (BUY +quantity, SELL −quantity, DIVIDEND does not affect holdings)
4. For dates with no transactions between first trade date and today, carry forward previous position

Output: `Map<LocalDate, Map<String, Double>>` — date → (assetId → start-of-day share count)

### 3.2 Daily Total PnL (calculateDayPnl)

**Part 1 — Unrealized position PnL** (market movement):

```
for each asset where startOfDayQuantity > 0:
    heldQuantity = startOfDayQuantity - sameDaySellQuantity
    if heldQuantity > 0:
        totalPnl += kline.changeAmount × heldQuantity
```

**Part 2 — Realized trade PnL** (execution quality):

```
BUY:      totalPnl += (todayClose - execPrice) × quantity;  totalPnl -= fee
SELL:     totalPnl += (execPrice - yesterdayClose) × quantity;  totalPnl -= fee
DIVIDEND: no contribution (display-only)
```

> `yesterdayClose` = the most recent KLine entry whose date is strictly before today.

---

## 4. Per-Stock PnL Detail (StockPnlDetail)

### 4.1 Stocks with Position (held at start of day)

```
heldQuantity  = startOfDayQuantity - sameDaySellQuantity
positionPnl   = kline.changeAmount × heldQuantity
tradePnl      = (kline.close - buyPrice) × buyQuantity          // BUY
               (sellPrice - yesterdayClose) × sellQuantity       // SELL
dailyPnl      = positionPnl + tradePnl
pnl           = positionPnl + tradePnl - fee
```

### 4.2 Trade-Only Stocks (no position, traded that day)

```
tradePnl = (kline.close - buyPrice) × quantity                  // BUY
           (sellPrice - yesterdayClose) × quantity               // SELL
           0.0                                                   // DIVIDEND
dailyPnl = tradePnl
pnl      = tradePnl - fee
```

For both held and trade-only stocks, aggregate all BUY and SELL transactions and their embedded fees for each asset and date. Dividend amounts are summed separately into `dividend`, including dividend-only assets with zero PnL. A date-range detail sums each day's components; a prior dividend record must not suppress later trades or held-position PnL.

### 4.3 Field Reference

| Field | Description |
|-------|-------------|
| `positionPnl` | Unrealized PnL (price change × held shares) |
| `positionQuantity` | Held shares (start-of-day − same-day sells) |
| `tradePnl` | Realized trade PnL (execution price vs reference price × quantity) |
| `fee` | Commission (BUY or SELL) |
| `buyFee` | BUY commission (non-zero only for BUY) |
| `sellFee` | SELL commission (non-zero only for SELL) |
| `dividend` | Dividend amount, display-only and excluded from PnL |
| `dailyPnl` | Gross daily total = positionPnl + tradePnl, excluding dividends |
| `pnl` | Net daily total = dailyPnl − fee, excluding dividends |

---

## 5. Portfolio Aggregation (DashboardUiState)

```
totalMarketValue = SUM(holding.totalMarketValue)
totalCost        = totalBuys - totalSells - totalDividends
totalGain        = totalMarketValue - totalCost
totalGainPercent = (totalGain / totalBuys) × 100              // when totalBuys > 0
```

`totalGain` is the dashboard's **historical P&L**: it covers open positions plus realised gains from positions that are already fully closed. The holdings overview's **holding P&L** covers only currently open positions:

```
holdingPnl    = SUM(open holding.totalGain)
holdingPnlPct = holdingPnl / SUM(open holding.totalBuys) × 100   // when totalBuys > 0
```

The dashboard's historical P&L aggregates cash flows from all transactions, not from the open/closed display lists. This includes dividend-only assets and prevents closed-position list refreshes from double-counting historical gains.

**Daily gain display**:

```
totalDailyGain        = SUM(daily PnL values)
previousDayValue      = totalMarketValue - totalDailyGain
totalDailyGainPercent = (totalDailyGain / previousDayValue) × 100
```

---

## 6. Stock Code & Asset Matching

The project does not parse SH/SZ/HK prefixes locally. It relies entirely on structured fields returned by the East Money API.

| Field | Description | Example |
|-------|-------------|---------|
| `code` | Stock ticker | `600519` |
| `unifiedCode` | Unified identifier | `600519` |
| `innerCode` | Internal numeric ID | `46077278941243` |
| `quoteId` | secId for API calls | `1.600519` (SH), `0.000858` (SZ) |
| `mktNum` | Market number | `1`=SH, `0`=SZ |

**Asset matching key**: `asset.unifiedCode.ifBlank { asset.code }`

**Stock detail matching** (`GetStockDetailUseCase`): triple match — `code == stockCode || unifiedCode == stockCode || innerCode == stockCode`

---

## 7. Market Data Fetching & Caching

### 7.1 API Endpoints

| Endpoint | Purpose |
|----------|---------|
| `push2.eastmoney.com/api/qt/stock/get` | Single stock real-time quote |
| `push2.eastmoney.com/api/qt/ulist.np/get` | Batch quotes |
| `push2.eastmoney.com/api/qt/stock/trends/get` | Intraday trends |
| `push2his.eastmoney.com/api/qt/stock/kline/get` | Historical KLine |
| `searchapi.eastmoney.com/api/suggest/get` | Stock search |

### 7.2 Caching

- **Quote snapshots**: Room database table `quote_snapshots`. A successful stock-detail refresh atomically writes only the live quote while preserving the intraday trends present at write time. Batch refreshes use the same quote-only merge and compare request-start timestamps inside the database transaction, so a slower older request cannot overwrite a newer snapshot. Trend updates replace only `trendData` and preserve the current quote and its timestamp. Quote-only snapshots with empty trends remain eligible for a later trend refresh without refetching the quote.
- **KLine data**: Room database table `kline_cache`, keyed by `(asset_id, fq_type, period, date)`, so daily, weekly, monthly and minute charts share one cache. Adjustment type is part of the key: the background sync keeps `QFQ` bars for PnL, while the stock-detail chart uses `NONE` (raw) bars so trade markers line up with execution prices. Raw daily/minute queries start at the latest cached bar's date (inclusive); weekly/monthly queries start at the beginning of the latest bar's calendar bucket and replace overlapping buckets atomically, including changed dates on unfinished bars. Adjusted series refresh the entire cached range because corporate actions can reprice old bars; mixing adjustment bases would corrupt historical PnL. Network failures return cached bars.
- **Initial-history marker**: Room database table `kline_cache_meta` remembers per asset, adjustment type and period that the initial provider-available history fetch (`beg = 0`) has succeeded and been persisted. Later raw-price requests are incremental. This marker does not guarantee lifetime coverage: the provider may cap responses or retain only recent minute history. Existing caches written by background sync are still shown immediately and get backfilled on the first online detail open. Deleting an asset's bars also deletes its metadata atomically.
- **Stock detail cache-first**: the detail screen renders cached quote + daily K-lines immediately, then refreshes in the background; a failed refresh keeps the cached screen instead of blocking on network timeouts. Period switches show the cached bars for that period before the incremental refresh finishes. When the raw (`NONE`) chart cache is still empty, the chart falls back to the `QFQ` bars written by the background sync until the first raw fetch succeeds.
- **Daily PnL**: Room database table `pnl_cache`, with dividends excluded. Each recomputation atomically replaces the whole table, so removed dates do not linger; an empty transaction set clears the cache. The dashboard recomputes when transactions change. On read, dividend dates are recalculated from the current transaction/KLine detail formula instead of trusting legacy cached amounts; this is safe for both old and newly computed caches and requires no database schema migration.
- **Polling**: Dashboard and Watchlist ViewModels keep their own polling loops while alive, using the configured 1 / 3 / 10 minute interval. `StockPriceFetchService` refreshes the active quote universe (bought/sold assets plus watchlist, deduplicated) through batch quote requests; the first refresh only fetches quotes, and trends are refreshed again at most every 9 minutes. Automatic and initial refreshes reuse quotes updated within the last 5 seconds, so a page-triggered refresh and the periodic refresh do not issue duplicate batches. Widget synchronization uses `GetHoldingsDisplayUseCase(awaitQuotes = true, refreshTrends = false)` so it only waits for prices.
- **Reactive holdings**: observe cached positions immediately while missing quotes load through the shared `EnsureQuotesUseCase`; a quote-only snapshot triggers only the missing trend requests. One-shot widget reads wait for the best-effort quote load before reading the first result.
- **Manual refresh**: bypasses the freshness grace and forces both quotes and trends even for cached IDs; `EnsureQuotesUseCase` is the shared single-flight coordinator, batches quotes (50 per request by default) and treats trends as an independent, optional follow-up for automatic refreshes.

### 7.3 Field Priority

Single-quote fields (f43+) take precedence over batch fields (f2+), unified via `resolved*` computed properties:

```kotlin
val resolvedLatestPrice: Double get() = latestPriceSingle ?: latestPrice ?: 0.0
```

---

## 8. PnL Period Display

PnL data is aggregated into four periods (calendar/week/month/year):

| Period | Granularity | Description |
|--------|-------------|-------------|
| DAY | Daily | Calendar view, daily PnL per month |
| WEEK | Weekly | Weekly cumulative PnL per month |
| MONTH | Monthly | Monthly cumulative PnL per year |
| YEAR | Yearly | Annual cumulative PnL |

All periods: `totalPnl` = sum of cell `value`s. Saturday and Sunday cells are empty and excluded from DAY/WEEK/MONTH/YEAR aggregates. All daily and period PnL values exclude dividends, which remain visible separately in stock details. Holding sparklines cover the last three calendar months (today minus three months) and use the same net daily PnL formula (market movement + BUY/SELL execution PnL − fees), excluding dividends.

---

## 9. Important Constraints

- **No multi-currency support**: All amounts are in a single implicit currency (CNY). No exchange rate conversion.
- **No lot size validation**: No enforcement of market-specific lot sizes (e.g., HK 100-share lots). Quantities are user-entered as-is.
- **Commission embedded in amount**: BUY `amount = price × quantity + fee`, SELL `amount = price × quantity − fee`.
- **Dividends do not affect share count**: DIVIDEND transactions adjust `totalCost` only, not `quantity`.
- **Adjustment basis**: the background sync caches QFQ bars for PnL, while stock-detail charts use raw (`NONE`) bars so markers align with execution prices. The two series are cached separately and must not be mixed.
