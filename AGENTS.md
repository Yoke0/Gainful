# Gainful — Agent Guide

## Project

Kotlin Multiplatform + Compose Multiplatform app targeting Android, iOS, and Desktop (JVM), with a Ktor backend server.
Architecture: **MVI** (Model-View-Intent), Clean Architecture layering.
UI copy is localized in Chinese (default) and English. Dark-only Material 3 theme (`GainfulTheme` provides colorScheme, typography, and shapes).

## Modules

- `shared/` — KMP library. Shared UI and logic live here.
  - `commonMain/` — platform-agnostic code (all targets)
  - `androidMain/` — Android platform implementation
  - `iosMain/` — iOS platform implementation
  - `jvmMain/` — Desktop platform implementation
- `core/` — Core modules (Clean Architecture)
  - `common/` — Utilities, extensions, constants
  - `model/` — Data models (DTOs, Entities)
  - `ui/` — Charts (including shared chart shell/stats), date/time pickers, transaction card, snackbar (see [UI Components](#ui-components) below)
  - `timeago/` — Social-style relative time labels, Compose renderer/ticker, and localized strings
  - `designsystem/` — Design system: Material 3 theme (color, type, shape), scaffold, buttons, dialogs, bottom sheets, navigation
  - `data/` — Repository interfaces, offline implementations, and device time-zone monitoring
  - `database/` — Room with BundledSQLiteDriver (cross-platform)
  - `datastore/` — Preferences and Proto DataStore (settings and watchlist order)
  - `network/` — Ktor HTTP client (expect/actual per platform, platform-specific User-Agent)
  - `domain/` — UseCases (see [Domain UseCases](#domain-usecases) below)
  - `sync/` — Background data sync (stock price fetching, KLine caching)
  - `file/` — File I/O utilities
  - `navigation/` — Navigation config (Navigation3)
  - `ksafe/` — Secure storage (platform-native keychain/keystore)
  - `widget/` — Widget data bridge (iOS/Android home screen widgets)
  - `proto/` — Protobuf data models (Wire)

- `feature/` — Feature modules (per business)
  - `dashboard/`, `watchlist/`, `holdings/`, `transactions/`, `settings/`, `account/`
  - Sub-packages: `overview/` (main list), `add/` / `detail/` / `import/` (secondary screens), `components/` (screen-local UI), `di/` (Koin modules)
- `androidApp/` — Android entry point (`MainActivity`)
- `desktopApp/` — Desktop entry point (`main.kt`, main class `com.yoke.gainful.MainKt`)
- `iosApp/` — iOS project (Xcode, Swift). Uses `MainViewController.kt` from `shared/iosMain`
- `api/` — API contracts (shared DTOs, path constants)
- `contract/` — `AuthDto`, `UserDto`, `TransactionDto`, `ApiPaths`, `Failure`, `FailureResponse`, `TransactionRules`
- `server/` — Ktor backend server (see [Server](#server) below)

## Build & Run

```bash
# Android
./gradlew :androidApp:assembleDebug

# Desktop
./gradlew :desktopApp:run                  # standard
./gradlew :desktopApp:hotRun --auto        # hot reload

# iOS — open in Xcode (requires TEAM_ID in iosApp/Configuration/Config.xcconfig)
open iosApp/iosApp.xcodeproj

# Server — local development (apply Flyway migrations first; see server/README.md)
APP_ENV=development ./gradlew :server:run
```

## Tests

```bash
./gradlew allTests                         # All platform tests
```

Run tests after making changes. CI runs `./gradlew allTests`.

## Key Versions

- Gainful 1.3.5
- Kotlin 2.4.21
- Gradle 9.6.1
- AGP 9.5.3
- Compose Multiplatform 1.13.0
- Material3 1.13.0
- JVM target: 11
- compileSdk: 37.1, targetSdk: 37, minSdk: 26
- Ktor 3.6.2
- Room 2.8.5
- Koin 4.2.2
- Exposed 1.6.1
- kotlinx-datetime 0.8.0

## Conventions

- Package: `com.yoke.gainful`
- Dependencies managed via Gradle version catalog (`gradle/libs.versions.toml`)
- `TYPESAFE_PROJECT_ACCESSORS` enabled — use `projects.shared` (not `:shared`)
- iOS framework name: `Shared` (static)
- Compose resources in each module's `src/commonMain/composeResources/`
- Generated resource IDs: `gainful.<module>.generated.resources.*`
- **No fully-qualified references** — always import then use directly. E.g. `delay(1000)` not `kotlinx.coroutines.delay(1000)`, `Clock.System.now()` not `kotlin.time.Clock.System.now()`
- **English-only source code and comments** — use English for identifiers, comments, docstrings, and developer-facing text. Keep localized UI copy in `composeResources/`; do not hardcode Chinese text in source files. Preserve Chinese UI translations in `values/strings.xml` and provide English translations in `values-en/strings.xml`.
- **Shared API failures** — use `Failure` in `api/contract` (`Failure.Http` carries Ktor `HttpStatusCode`; `Failure.Transport` covers client transport failures) and `FailureResponse` on the wire. Feature UI keeps only local validation errors and uses `FailureMessage` from `core/ui`; do not reintroduce `ApiError`/`ApiFailure` or duplicate generic API error enums.

## Dependency Rules

- `feature/` primarily depends on `core/domain/`, `core/model/`, `core/ui/`, and `core/designsystem/`; feature ViewModels may use narrowly scoped `core/data/` or `core/sync/` services when no domain wrapper exists
- `core/domain/` depends on `core/data/` and `core/model/`
- `core/data/` defines repository interfaces and offline implementations; `core/database/` and `core/network/` provide lower-level storage and network implementations
- `core/timeago/` depends on `core/ui/` for `LocalTimeZone` and localized date helpers; features that display relative time add it explicitly

- `shared/` is the aggregator — depends on all `core/` and `feature/` modules

## Domain UseCases

Located in `core/domain/src/commonMain/kotlin/com/yoke/gainful/domain/usecase/`:

- **`asset/`** — `SearchAssetsUseCase`, `InsertAssetUseCase`
- **`dashboard/`** — `ComputePnlUseCase` (daily PnL calculation), `GetPnlDataUseCase` (period PnL aggregation + stock detail)
- **`holding/`** — `GetHoldingsUseCase`, `GetHoldingsDisplayUseCase` (with live quotes), `GetClosedPositionsUseCase`, `GetStockDetailUseCase`
- **`quote/`** — `EnsureQuotesUseCase` (fetch and cache missing quotes/trends), `EnsureKLinesUseCase` (cache-first K-line hydration and incremental refresh)
- **`transaction/`** — `GetTransactionsUseCase`, `GetTransactionsByAssetUseCase`, `GetTransactionsWithAssetsUseCase`, `GetTransactionsWithAssetsOnceUseCase`, `AddTransactionUseCase`, `DeleteTransactionUseCase`
- **`watchlist/`** — `GetWatchlistUseCase`, `AddToWatchlistUseCase`, `RemoveFromWatchlistUseCase`, `ReorderWatchlistUseCase`

Key calculation formulas are documented in [`docs/stock-calculation-rules.md`](docs/stock-calculation-rules.md).

## Documentation

- `docs/stock-calculation-rules.md` — Stock calculation rules and formulas (PnL, holdings, fees, aggregation)
- `docs/api-contract.md` — Stable server/client API contract (errors, auth/refresh, epoch-millis time, cursor/tombstone sync, idempotent IDs)
- `docs/CHANGELOG.md` / `docs/CHANGELOG_EN.md` — Release changelogs
- `docs/design-system.html` — Bilingual design system reference (English default; Chinese toggle)
- `README.md` / `README.en.md` — Project overview, architecture, and UI component index

Design prototypes and screenshots live in `.tmp/<task>/` and are not project documentation.

## Temporary Files

- All temporary artifacts (mockups, screenshots, scripts, exports) go in the gitignored repo-root `.tmp/`, one folder per task.
- Test/verification screenshots (including `android screen capture`) also go under `.tmp/<task>/`, not the system `/tmp`.
- Never commit or push `.tmp/`; design prototypes, screenshots, and plans stay in `.tmp/<task>/`. Durable project docs belong in `docs/` and are tracked.

## Git Commit Convention

Strictly adhere to the **Conventional Commits** format for all code diffs or task descriptions.

### 1. Format
`<type>(<scope>): <description>`

### 2. Allowed Types & Scopes
- **Types**: `feat` (feature), `fix` (bug fix), `refactor` (code rewrite), `chore` (build/deps), `test`, `docs`, `perf`, `style`.
- **Scopes**: `ui`, `compose`, `auth`, `network`, `database`, `viewmodel`, `gradle`, `deps`, `navigation`, `di`
  - `dashboard`, `holdings`, `transactions`, `settings`, `shared`, `core`, `feature`

### 3. Rules
- **Imperative Mood**: Use present tense (e.g., "add", not "added").
- **Casing**: Lowercase `<type>`, `<scope>`, and the first letter of `<description>`.
- **No Period**: Do not end the description line with a period.
- **Output Only**: Return **only** the raw commit message text. No explanations, no markdown blocks.

### 4. Quick Examples
- `feat(dashboard): add portfolio summary card`
- `fix(network): handle timeout on East Money API`
- `chore(deps): bump AGP version to 9.2.1`

## Localization (i18n)

Each module has its own `composeResources/` with localized strings:
- `values/strings.xml` — Chinese (default)
- `values-en/strings.xml` — English

### Adding new strings
1. Add `<string name="key">文本</string>` to the module's `values/strings.xml`
2. Add English translation to `values-en/strings.xml`
3. Use positional format args: `%1$d`, `%2$s` (not `%d`, `%s`)
4. Import: `import gainful.<module>.generated.resources.<key>`
5. Usage: `stringResource(Res.string.key)` in @Composable functions

### Gotchas
- `import xxx.generated.resources.string` does NOT work — use individual imports
- ViewModels can't use `stringResource()` — resolve strings in UI layer
- Enums with display labels: use `@Composable` extension function to resolve labels

## Android Verification

After making changes, verify on Android device using this workflow:

> **Prerequisites**: `android` CLI installed (`curl -fsSL https://dl.google.com/android/cli/latest/darwin_arm64/install.sh | bash`), `adb` at `~/Library/Android/sdk/platform-tools/adb`, wireless ADB connected.

```bash
# 1. Delete stale build artifact, then build and install (overwrite-install on device — no uninstall needed)
rm -f androidApp/build/outputs/apk/debug/*.apk
./gradlew :androidApp:installDebug

# 2. Launch app
adb shell am force-stop com.yoke.gainful
adb shell am start -n com.yoke.gainful/.MainActivity

# 3. Inspect UI (structured JSON with center coords)
android layout

# 4. Tap element (use center from layout output)
adb shell input tap <x> <y>

# 5. Check what changed after an action
android layout --diff

# 6. Screenshot (only when visual inspection needed)
android screen capture -o .tmp/<task>/screen.png
```

- `android layout` returns JSON with `text`, `center`, `bounds`, `interactions` — no grep needed.
- `adb shell input tap` may fail with SecurityException on first wireless ADB attempt; retry works.
- Verification screenshots belong under `.tmp/<task>/`; remove them when no longer useful. Never write them to the system `/tmp`.

## UI Components

Design-system composables live in `core/designsystem/src/commonMain/kotlin/com/yoke/gainful/designsystem/components/`; charts, pickers, and business UI live in `core/ui/src/commonMain/kotlin/com/yoke/gainful/ui/`; relative time labels live in `core/timeago/src/commonMain/kotlin/com/yoke/gainful/timeago/`.

**Design system** (`designsystem/components/`):

- **Scaffold.kt** — `GainfulScaffold` (common screen layout with optional top bar and wide-screen content max width)
- **Button.kt** — `NavIconButton`, `PrimaryButton`, `SecondaryButton`, `SelectChip`, `SquareIconButton`
- **Dialog.kt** — `GainfulDialog`, `ConfirmDialog`
- **TopAppBar.kt** — `GainfulTopAppBar`, `BackNavigationIcon`
- **BottomBar.kt** — `BottomBar`, `BottomBarItem`, `Modifier.pageBottomPadding()`, `LocalBottomBarVisible`
- **NavigationRail.kt** — `NavigationRail`, `NavigationRailItem` (width ≥ 840dp)
- **BottomSheet.kt** — `GainfulBottomSheet` (unified sheet shell with header/content/footer; 12dp bottom inset above the safe area; horizontal safe insets apply only when the panel fills the window width)
- **ExpandableSheet.kt** — `GainfulExpandableSheet` (content-sized entry sheet that expands into a full-height workspace)
- **PlatformImePadding.kt** — `Modifier.platformImePadding()` (bottom IME and platform safe-area padding for keyboard pages)
- **FilterChip.kt** — `GainfulFilterChip` (compact pill filter with optional count, used by transaction filters and stock-detail trade filters)
- **SectionHeading.kt** — `GainfulSectionHeading` (section title and divider with optional metadata)
- **TextField.kt** — `GainfulTextField`, `LabeledTextField`, `LabeledPasswordField`
- **Loading.kt** — `LoadingDots`, `LoadingSpinner`
- **NavIcons.kt** — `DashboardIcon`, `HoldingsIcon`, `WatchlistIcon`, `RecordsIcon`, `SettingsIcon` (single progress value drives fill and morph)
- **theme/** — `GainfulTheme`, `Color.kt` palette, `Type.kt` typography, `Shape.kt` shapes

**Charts, pickers, and business UI** (`core/ui/`):

- **DatePicker.kt** — `DatePickerField`, `DatePickerSheet`
- **DateRangePicker.kt** — `DateRangePickerField`, `DateRangePickerSheet`
- **MonthPicker.kt** — `MonthPickerPanel` (shared month picker, internal)
- **CalendarComponents.kt** — `WeekdayHeader`, `SwipeMonthHint` (shared calendar pieces, internal)
- **TimePicker.kt** — `TimePickerField`, `TimePickerSheet`
- **DateTimePicker.kt** — `DateTimePickerField`, `DateTimePickerSheet`
- **PickerSheet.kt** — shared sheet shell for the three picker modes (internal)
- **PickerControls.kt** — `PickerQuickChip`, `PickerNavButton`, `PickerSectionLabel`, `PickerHintDot` (internal)
- **DateTimeText.kt** — localized date text helpers (`formatDateText`, `formatMonthDayText`, `formatYearMonthText`, `pickerDateMeta`; internal)
- **DateRangeSelection.kt** — date range model and selection logic (internal)
- **Sparkline.kt** — `Sparkline` (compact intraday trend line for holdings and watchlist rows)
- **StockRow.kt** — `StockRow` (stock item shared by dashboard, holdings and watchlist; holdings-style layout with leading/badge/trailing slots)
- **LineChart.kt** — `LineChart` (reusable line chart with trend lines, baseline, touch interaction)
- **KLineChart.kt** — `KLineChart` (candlestick chart with MA lines, volume bars, crosshair, tooltip)
- **DailyPriceChart.kt** — `DailyPriceChart` (daily close line chart with trade/dividend markers, pan, pinch/wheel zoom, visible-range stats)
- **ChartPlaceholder.kt** — `ChartPlaceholder` (reserves stable chart header and plot height during loading or empty states)
- **ChartRangeStatsRow.kt** — `ChartRangeStatsRow` (visible-range change/high/low stats row; internal)
- **MarketCapTreemap.kt** — `MarketCapTreemap` (holdings weight treemap / investment weight)
- **TransactionCard.kt** — `TransactionCard`
- **TransactionTypeUi.kt** — `TransactionTypeBadge`, transaction display helpers
- **Snackbar.kt** — `GainfulSnackbar`, `ObserveSnackbarEvents`
- **ErrorPage.kt** — `GainfulErrorPage`
- **FailureMessage.kt** — shared failure text renderer and localized copy for `Failure`
- **AutoSizeText.kt** — `AutoSizeText`
- **GainLossColors.kt** — `ProvideGainLossColors`, `GainLossColorScheme`

**Relative time** (`core/timeago/`):

- **TimeAgo.kt** — `TimeAgoLabel`, `resolveTimeAgo`, `nextTimeAgoChange` (pure Social-style logic)
- **TimeAgoText.kt** — `rememberTimeAgoText`, `rememberTimeAgoLabel`, `formatTimeAgoLabel`; localized labels and automatic refresh

Button naming follows Material3 conventions: `PrimaryButton` (filled), `SecondaryButton` (outlined), `NavIconButton` (circular icon), `SelectChip` (toggleable chip), `SquareIconButton` (square icon).

## Theme & Styling

- `GainfulTheme` (`core/designsystem/theme/Theme.kt`) wraps `MaterialTheme` with a dark-only color scheme, `GainfulTypography`, and `GainfulShapes`.
- Use `MaterialTheme.colorScheme`, `MaterialTheme.typography`, and `MaterialTheme.shapes` in UI. Do not hardcode colors, font sizes, font weights, line heights, or page-level corner radii.
- `Color.kt` names describe the color, not the UI role: `Midnight950`–`Midnight700` (dark surfaces), `CloudWhite`, `SlateGray`, `Green`/`Red` (market), `Gold*`, chart palette (`Blue`, `Teal`, `Orange`, `Purple`, `SkyBlue`, `Emerald`, `Coral`, `Amber`, `Pink`), `WhiteAlpha3`.
- Map palette colors to Material 3 roles in `Theme.kt`; UI code should use the role (e.g. `surfaceContainer`, `onSurfaceVariant`, `outlineVariant`), not the palette constant.
- Keep market gain/loss colors in `LocalGainLossColors` (`GainLossColors.kt`); do not map them to `error`.
- Deliberate exceptions that may keep raw palette/chart values: chart series colors and chart-internal typography/shapes, fixed success color `Green`, dense import preview typography, brand icon 22dp radius, Glance widget colors, and non-composable `ChartPrimitives` defaults.
- Spacing uses a 4/8dp grid: page horizontal padding 16dp, section spacing 16dp, card padding 16dp, nested gaps 12dp, inline gaps 8dp, sheet/dialog padding 24dp, bottom sheet bottom inset 12dp. Do not add spacing token objects.
- `AutoSizeText` takes a `style` (default `bodyMedium`); for large numeric values use `MaterialTheme.typography.displaySmall`/`displayMedium` and `fontFamily = FontFamily.Monospace` where the slot is not numeric.
- `PrimaryButton` / `SecondaryButton` use `labelLarge`; they expose `height` (40dp standard, 48dp large) but not `fontSize`/`fontWeight`. Use `color`/`contentColor` for variants such as danger.

## Screen Composition

### Structure: Two Overloaded Methods

Each screen has two composable functions with the same name:

```kotlin
// 1. Data handling — collects state, binds ViewModel
@Composable
fun XxxScreen(viewModel: XxxViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()
    // LaunchedEffect, callbacks...
    XxxScreen(uiState = uiState, onIntent = viewModel::onIntent, onBack = onBack)
}

// 2. Pure layout — no ViewModel dependency
@Composable
private fun XxxScreen(uiState: XxxUiState, onIntent: (XxxIntent) -> Unit, onBack: () -> Unit) {
    GainfulScaffold(appTopBar = { ... }) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // content blocks
        }
    }
}
```

### Outer Container: GainfulScaffold

```kotlin
GainfulScaffold(
    modifier = Modifier,            // default: Modifier.padding(horizontal = 16.dp)
    appTopBar = { GainfulTopAppBar(title = "...", navigationIcon = { ... }, actions = { ... }) },
    content: @Composable ColumnScope.() -> Unit,
)
```

- `appTopBar` is optional — omit when no top bar needed (e.g., Loading/Error states)
- `modifier` defaults to horizontal padding; callers override for additional modifiers
- `GainfulScaffold` already applies 16dp horizontal padding by default; do not add another horizontal 16dp inside the screen
- Wide layouts center the top bar and content with `contentMaxWidth = PageContentMaxWidth` (960dp) on every page, including Dashboard, forms, and auth.
- Located in `core/designsystem/components/Scaffold.kt`

### Inner Column

- Use `verticalArrangement = Arrangement.spacedBy(16.dp)` for spacing between sections
- Do NOT use `Spacer` for inter-section spacing — use `spacedBy` only
- Use `Modifier.verticalScroll(rememberScrollState())` for scrollable content

### Bottom Bar Padding

- Use `Modifier.pageBottomPadding()` on the last content element: 16dp page tail + 80dp floating bar only when `LocalBottomBarVisible` is true + platform bottom inset.
- IME-aware pages: apply `Modifier.platformImePadding()` to the viewport and keep the 16dp tail inside the scroll content.
- Never hardcode `BottomBarHeight`; detail screens do not reserve the bar.

## Gotchas

- **NEVER use `java.time.*` in commonMain** — use `kotlin.time.Instant`/`Clock` + `kotlinx.datetime.toLocalDateTime()` + `kotlinx.datetime.TimeZone` instead. Add `libs.kotlinx.datetime` dependency if needed.
- **Time zone observation** — UI date/time formatting reads `LocalTimeZone.current`; pass it to date/time helpers. Observe system time zone changes through `TimeZoneMonitor`; do not add a separate clock abstraction or call `TimeZone.currentSystemDefault()` directly in UI.
- **Date/time formatting** — pure formatting/parsing helpers live in `core/common/.../DateTimeFormatting.kt`; `stringResource`-based localized date display helpers live in `core/ui/.../DateTimeText.kt`; relative time labels live in `core/timeago/.../TimeAgoText.kt`. Do not rebuild date/time strings manually in feature code.
- `local.properties` is gitignored — SDK path must be set per machine
- Tests live in each module's `commonTest` (shared logic) or `jvmTest` (Compose/desktop); server tests use `server/src/test` with H2
- Top-level navigation destinations are defined in `shared/src/commonMain/kotlin/com/yoke/gainful/navigation/NavItem.kt`; compact windows use `BottomBar` (top-level only), widths ≥ 840dp always show `NavigationRail` (including secondary destinations)
- Configuration cache is enabled — Gradle will re-run if scripts change
- Room schemas stored in `core/database/schemas/` — checked in for migration tracking
- Ktor HTTP client uses `expect`/`actual` — platform engines: OkHttp (Android), Darwin (iOS), Java (JVM)
- `initKoin()` runs in platform entry points (`MainActivity`, Android widget entry points, desktop `main`, iOS `MainViewController`), not `App.kt` — don't add another call there
- `publicHttpClient` includes platform-specific User-Agent; other HTTP clients do not

## Server

Ktor backend server for API, authentication, and data management.

### Tech Stack
- Kotlin + Ktor (Netty engine) + Exposed 1.6.1 (DSL) + PostgreSQL
- Koin (DI), JWT (auth), `kotlin.uuid.Uuid` (IDs)
- H2 for testing, PostgreSQL for production
- Swagger UI at `/swagger` (development only; disabled in production)

### Security Architecture
- `TokenConfig` — JWT configuration (issuer, audience, secret, expiry)
- `TokenService` / `JwtTokenService` — JWT generation and validation
- `UserPrincipal` — Authenticated user context (userId, sessionId, username)
- `SessionService` — Refresh-session management with absolute expiry, rotation version, and revocation
- `Security.kt` — Stateless Ktor JWT authentication (signature, issuer/audience, `type=access`, `sid`); does not query sessions
- `RateLimit.kt` / `LoginAttemptService` — Route-level in-process rate limits, persistent login failure lockouts, trusted-proxy client IP handling, CORS/security headers, and request body limits
- `GET /health` — Lightweight liveness endpoint (unauthenticated, not rate limited); Swagger and OpenAPI are disabled in production
- `PasswordUtils` / `UserValidation` — PBKDF2-HMAC-SHA256 password hashing (configurable iterations, dummy verification, rehash on login), shared username/email normalization and validation
- `AvatarService` — Accepts exactly one multipart file part named `file`, validates JPEG/PNG/WebP magic bytes against the declared `Content-Type`, generates UUID filenames/extensions from the detected type, and confines old-avatar cleanup to the upload directory

### API Endpoints
- `GET /health` — Liveness check (`ok`)
- `POST /api/auth/register` — Register
- `POST /api/auth/login` — Login (returns JWT)
- `POST /api/auth/refresh` — Rotate the refresh token and return a new token pair
- `GET /api/users/me` — Get profile
- `PUT /api/users/me` — Update profile
- `POST /api/users/avatar` — Upload avatar (multipart, single file part named `file`)
- `GET /api/users/sessions` — List sessions
- `DELETE /api/users/sessions/{sessionId}` — Revoke a specific session
- `DELETE /api/users/sessions` — Revoke the current session (sign out)
- `GET /api/transactions` — Cursor-paginated list (`?cursor=&limit=`), includes soft-delete tombstones
- `GET /api/transactions/{id}` — Get a single transaction
- `POST /api/transactions` — Create transaction
- `PUT /api/transactions/{id}` — Update transaction
- `DELETE /api/transactions/{id}` — Delete transaction
- `GET /avatars/{filename}` — Static file serving for avatars

### Transaction Time Fields
All API time fields use **Long (epoch millis)**: transaction `tradeDate`, `createdAt`, `updatedAt`, and `deletedAt`, plus user/session `createdAt`. The server stores timestamps as `timestamp without time zone` and converts them to epoch milliseconds using the JVM time zone of the server runtime environment; clients use the device time zone only for display and use server cursors (not device clocks) for sync boundaries.

### Transaction Sync and IDs
- `GET /api/transactions` returns `{ items, nextCursor }` ordered by `(updatedAt, id)` ascending; soft-deleted records are tombstones (`deletedAt` non-null). A non-empty page returns a continuation `nextCursor`; an empty page returns `null`. Invalid cursors return `400 VALIDATION_ERROR`.
- Transaction fields are validated server-side; invalid values return `400 VALIDATION_ERROR`. Updates validate the merged final record before writing.
- Clients generate the transaction UUID and send it as `CreateTransactionRequest.id`; the server uses it as the primary key. Replaying the same ID with identical content is idempotent; mismatched content, a soft-deleted record, or another user's ID returns `409`. The client writes the server-returned `updatedAt` back to local storage.
- See [`docs/api-contract.md`](docs/api-contract.md) for the stable API contract, and [`server/README.md`](server/README.md) for backup/migration (`flywayMigrate`) instructions.

### Project Structure
```
server/
├── src/main/kotlin/com/yoke/gainful/server/
│   ├── Application.kt          # Entry point (module())
│   ├── config/                 # AppConfig, DatabaseFactory, KoinModule
│   ├── db/                     # Exposed table definitions (Users, Transactions, UserSessions, LoginAttempts)
│   ├── model/dto/              # Request/Response DTOs
│   ├── plugins/                # Ktor plugins (Security, Routing, Serialization, StatusPages, RequestId, RateLimit)
│   ├── routes/                 # Route handlers (AuthRoutes, UserRoutes, TransactionRoutes)
│   ├── security/token/         # TokenConfig, TokenClaim, TokenService, JwtTokenService
│   ├── service/                # Business logic (Auth, User, Session, Transaction, Avatar, LoginAttempt)
│   └── util/                   # PasswordUtils, UserValidation, IpAddress
├── src/main/resources/
│   ├── application.conf        # HOCON config (database, jwt, upload, password, rateLimit, cors, proxy, requestBody, transactions)
│   ├── db/migration/           # Versioned Flyway migrations
│   └── openapi/documentation.yaml
└── src/test/                   # Unit tests (service + route tests with H2)
```

### Exposed 1.x Migration Notes
- Package: `org.jetbrains.exposed.v1.core` / `org.jetbrains.exposed.v1.jdbc`
- Time columns: Exposed `datetime` (`kotlinx.datetime.LocalDateTime`) with `CurrentDateTime` defaults; convert to/from `kotlin.time.Instant` at database boundaries
- UUID columns: `kotlin.uuid.Uuid` (not `java.util.UUID`)
- `eq`/`and`/`or`/`neq` are member functions of `SqlExpressionBuilder` — import from `org.jetbrains.exposed.v1.core.eq` etc.
- `Clock.System` is in `kotlin.time.Clock` (not `kotlinx.datetime.Clock` in 0.8.0)
