# Gainful

> Track every growth, trace every gain.

[中文版](README.md) · [Changelog](docs/CHANGELOG_EN.md)

Gainful is a revenue tracking and financial analysis tool for personal users, built with Kotlin Multiplatform + Compose Multiplatform, targeting Android, iOS, and Desktop (JVM), with a Ktor backend providing RESTful API and JWT authentication.

## Architecture

**MVI (Model-View-Intent)** pattern with unidirectional data flow.

```
User Action → Intent → ViewModel → State → UI
     ↑                                    │
     └────────────────────────────────────┘
```

### Project Structure

**Clean Architecture** following [Now in Android](https://github.com/android/nowinandroid) patterns:

```
Gainful/
├── shared/                    # Shared KMP module
│   └── src/
│       ├── commonMain/        # Platform-agnostic code
│       ├── androidMain/       # Android platform implementation
│       ├── iosMain/           # iOS platform implementation
│       └── jvmMain/           # Desktop platform implementation
├── core/                      # Core modules
│   ├── common/                # Utilities, extensions, constants
│   ├── model/                 # Data models (DTOs, Entities)
│   ├── ui/                    # Charts, date/time pickers, and business UI components
│   ├── designsystem/          # Design system components, Material 3 theme, and color palette
│   ├── data/                  # Repository interfaces and offline implementations
│   ├── database/              # Local data source (Room + BundledSQLiteDriver)
│   ├── datastore/             # Preferences and Proto DataStore
│   ├── network/               # Remote data source (Ktor)
│   ├── domain/                # UseCases (organized by business domain)
│   │   ├── asset/             # Asset search
│   │   ├── dashboard/         # Dashboard (PnL calculation)
│   │   ├── holding/           # Holding-related
│   │   ├── quote/             # Quote hydration and caching
│   │   ├── transaction/       # Transaction-related
│   │   └── watchlist/         # Watchlist
│   ├── sync/                  # Background data sync (price fetching, KLine caching)
│   ├── file/                  # File I/O utilities
│   ├── navigation/            # Navigation config (Navigation3)
│   ├── ksafe/                 # Secure storage (platform-native keychain)
│   ├── widget/                # Widget data bridge (iOS/Android home screen widgets)
│   └── proto/                 # Protobuf data models (Wire)
├── feature/                   # Feature modules (per business)
│   ├── dashboard/             # Dashboard (assets, P&L, holdings trend)
│   ├── watchlist/             # Watchlist (full search, drag reorder, unfollow confirmation)
│   ├── holdings/              # Holdings (overview, detail, daily line/Daily K/weekly/monthly charts, allocation)
│   ├── transactions/          # Transactions (filters, add, detail)
│   ├── settings/              # Settings (preferences, CSV import/export)
│   └── account/               # Account (login/ + register/ + avatar/ + di/)
├── api/                       # API contracts
│   └── contract/              # Shared DTOs, API path constants
├── androidApp/                # Android application entry
├── desktopApp/                # Desktop application entry
├── iosApp/                    # iOS application (Xcode project)
└── server/                    # Ktor backend server
```

### Tech Stack

| Category | Technology | Purpose |
|----------|------------|---------|
| Network | Ktor | HTTP client, multi-platform with platform-specific User-Agent |
| Storage | Room + DataStore | Cross-platform database, preferences, and Proto local data |
| DI | Koin | Lightweight dependency injection |
| Navigation | Navigation3 | Compose cross-platform navigation |
| DateTime | kotlinx-datetime | Cross-platform date/time handling |
| UI | Compose Multiplatform | Declarative cross-platform UI |
| i18n | Compose Resources | Multi-module string localization (Chinese/English) |
| Backend | Ktor + Exposed | RESTful API, JWT auth, database operations |

### Key Versions

| Component | Version |
|-----------|---------|
| Gainful | 1.3.5 |
| Kotlin | 2.4.21 |
| Compose Multiplatform | 1.13.0 |
| Material3 | 1.13.0 |
| Gradle | 9.6.1 |
| AGP | 9.5.3 |
| Ktor | 3.6.2 |
| Room | 2.8.5 |
| Koin | 4.2.2 |
| Exposed | 1.6.1 |
| kotlinx-datetime | 0.8.0 |

### Platform Support

- **Android**: minSdk 26, targetSdk 37, compileSdk 37.1
- **iOS**: iOS 18.2+, arm64 (device + Apple Silicon simulator)
- **Desktop**: JVM 11+, supports macOS/Windows/Linux

## Quick Start

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
# Standard run
./gradlew :desktopApp:run

# Hot reload (recommended for development)
./gradlew :desktopApp:hotRun --auto

# macOS DMG build (with Applications shortcut)
./gradlew :desktopApp:packageDmg
```

### iOS

1. Open `iosApp/iosApp.xcodeproj`
2. Select simulator or device in Xcode
3. Click Run (first build triggers Gradle to compile shared module automatically)

> ⚠️ iOS build requires setting `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`

### Server

Backend server providing RESTful API, JWT authentication, and data management.

```bash
# Local development: apply Flyway migrations first (see server/README.md)
APP_ENV=development ./gradlew :server:run
```

> Production defaults to `APP_ENV=production` and requires an explicit `JWT_SECRET`; apply database migrations before deploying.

**Tech Stack**: Kotlin + Ktor (Netty) + Exposed 1.6.1 (DSL) + PostgreSQL

| Category | Technology |
|----------|------------|
| HTTP Framework | Ktor (Netty engine) |
| ORM | Exposed 1.6.1 (DSL) |
| Database | PostgreSQL (production) / H2 (testing) |
| Auth | JWT + server-side session management |
| Docs | Swagger UI (`/swagger`, development only; disabled in production) |

**API Endpoints**:

| Endpoint | Description |
|----------|-------------|
| `GET /health` | Liveness check (`ok`, unauthenticated, not rate limited) |
| `POST /api/auth/register` | Register |
| `POST /api/auth/login` | Login (returns JWT) |
| `POST /api/auth/refresh` | Refresh and rotate tokens |
| `GET /api/users/me` | Get user profile |
| `PUT /api/users/me` | Update user profile |
| `POST /api/users/avatar` | Upload avatar (multipart) |
| `GET /api/users/sessions` | List sessions |
| `DELETE /api/users/sessions/{sessionId}` | Revoke a specific session |
| `DELETE /api/users/sessions` | Revoke the current session (sign out) |
| `GET /api/transactions` | List transactions by cursor page (`?cursor=&limit=`, includes soft-delete tombstones) |
| `GET /api/transactions/{id}` | Get a single transaction |
| `POST /api/transactions` | Create transaction |
| `PUT /api/transactions/{id}` | Update transaction |
| `DELETE /api/transactions/{id}` | Delete transaction |

> Swagger UI and the OpenAPI document are disabled in production; use `GET /health` for readiness checks.

> **Time Fields**: API timestamps (transaction `tradeDate`/`createdAt`/`updatedAt`/`deletedAt` and user/session `createdAt`) use **Long (epoch millis)**. The server stores them as database timestamps; clients only use the device zone for display. See [`docs/api-contract.md`](docs/api-contract.md) for the full contract.

**Project Structure**:

```
server/
├── src/main/kotlin/com/yoke/gainful/server/
│   ├── Application.kt          # Entry point
│   ├── config/                 # AppConfig, DatabaseFactory, KoinModule
│   ├── db/                     # Exposed table definitions
│   ├── model/dto/              # Request/Response DTOs
│   ├── plugins/                # Ktor plugins (Security, Routing, Serialization)
│   ├── routes/                 # Route handlers (Auth, User, Transaction)
│   ├── security/token/         # JWT (TokenConfig, TokenService)
│   ├── service/                # Business logic (Auth, User, Session, Transaction, Avatar)
│   └── util/                   # Password hashing and helpers
├── src/main/resources/
│   ├── application.conf        # HOCON config
│   ├── db/migration/           # Flyway migrations
│   └── openapi/documentation.yaml
└── src/test/                   # Unit tests (H2)
```

## Development Guide

### Project Conventions

- **Package**: `com.yoke.gainful`
- **Dependency management**: Gradle Version Catalog (`gradle/libs.versions.toml`)
- **Project references**: Use `projects.shared` instead of `:shared` (`TYPESAFE_PROJECT_ACCESSORS` enabled)
- **iOS framework**: Static framework named `Shared`
- **Compose resources**: Each module maintains its own `src/commonMain/composeResources/values/strings.xml` (Chinese) and `values-en/strings.xml` (English)
- **Generated resource IDs**: `gainful.<module>.generated.resources.*` (e.g., `gainful.feature.dashboard.generated.resources.*`)
- **Format strings**: Use positional args: `%1$d`, `%2$s` (CMP requirement)
- **Time zones and date/time**: UI reads the device zone observed by `TimeZoneMonitor` through `LocalTimeZone.current`. Pure formatting/parsing lives in `core/common`; localized date display helpers live in `core/ui`; relative time labels live in `core/timeago`. Do not assemble date/time strings manually in feature code
- **Responsive navigation**: Compact windows use `BottomBar` (top-level only); widths ≥ 840dp always show `NavigationRail` (including secondary destinations). Top-level destinations are defined in `shared/src/commonMain/kotlin/com/yoke/gainful/navigation/NavItem.kt`
- **Bottom spacing**: Pages use a 16dp bottom tail; `Modifier.pageBottomPadding()` handles the 80dp bottom bar (compact top-level only) and the platform bottom inset; IME pages use `Modifier.platformImePadding()`
- **Wide content width**: All pages cap at 960dp, centered via `GainfulScaffold(contentMaxWidth = PageContentMaxWidth)`
- **Network**: `publicHttpClient` includes platform-specific User-Agent (Android/iOS/Desktop), other clients don't

### Shared UI Components

Design-system components live in `core/designsystem`; charts, pickers, and business components live in `core/ui`; relative time labels live in `core/timeago`.

#### Design System (`core/designsystem`)

| Component | File | Description |
|-----------|------|-------------|
| `GainfulScaffold` | `components/Scaffold.kt` | Common screen layout container (optional top bar) |
| `GainfulTheme` | `theme/Theme.kt` | Material 3 dark theme (colorScheme / typography / shapes) |
| `NavIconButton` | `components/Button.kt` | Circular icon button |
| `PrimaryButton` / `SecondaryButton` | `components/Button.kt` | Filled / outlined button |
| `SelectChip` | `components/Button.kt` | Selectable chip with icon + label |
| `SquareIconButton` | `components/Button.kt` | Square icon button |
| `GainfulDialog` / `ConfirmDialog` | `components/Dialog.kt` | Generic / confirmation dialog |
| `GainfulTopAppBar` / `BackNavigationIcon` | `components/TopAppBar.kt` | Top app bar / back icon |
| `BottomBar` / `BottomBarItem` / `Modifier.pageBottomPadding()` | `components/BottomBar.kt` | Bottom navigation bar / item / page bottom padding modifier |
| `NavigationRail` / `NavigationRailItem` | `components/NavigationRail.kt` | Large-screen navigation rail |
| `GainfulBottomSheet` | `components/BottomSheet.kt` | Unified bottom-sheet shell (safe area + 12dp bottom inset) |
| `GainfulExpandableSheet` | `components/ExpandableSheet.kt` | Content-sized entry sheet that expands into a full-height workspace |
| `Modifier.platformImePadding()` | `components/PlatformImePadding.kt` | Bottom IME and platform safe-area spacing for keyboard pages |
| `GainfulFilterChip` | `components/FilterChip.kt` | Compact pill filter with optional count, used by transaction filters and stock-detail trade filters |
| `GainfulSectionHeading` | `components/SectionHeading.kt` | Section title and divider with optional metadata |
| `GainfulTextField` / `LabeledTextField` / `LabeledPasswordField` | `components/TextField.kt` | State-based and labeled text fields |
| `LoadingDots` / `LoadingSpinner` | `components/Loading.kt` | Loading indicators |
| `DashboardIcon` / `HoldingsIcon` / `WatchlistIcon` / `RecordsIcon` / `SettingsIcon` | `components/NavIcons.kt` | Navigation icons driven by a single progress value |

#### Theme and Styling

- `GainfulTheme` provides a complete Material 3 `colorScheme`, `typography`, and `shapes`; screens consume them through `MaterialTheme.*` instead of hardcoding colors, font sizes, weights, line heights, or page-level corner radii.
- `Color.kt` uses color-based names: `Midnight950`–`Midnight700` (dark surfaces), `CloudWhite`/`SlateGray`, `Green`/`Red` (market), `Gold*`, and the chart palette. Semantic role mapping lives in `Theme.kt`.
- Spacing follows a 4/8dp grid: 16dp page margins, 16dp section gaps, 16dp card padding, 12dp nested gaps, 8dp inline gaps, and 24dp sheet/dialog padding.
- Exceptions: chart palette and dense chart typography, fixed success color `Green`, market gain/loss colors in `LocalGainLossColors`, dense import preview typography, brand icon radius, and the Glance widget.
See [docs/design-system.html](docs/design-system.html) for the visual reference (English by default, Chinese toggle).

#### Charts and Pickers (`core/ui`)

| Component | File | Description |
|-----------|------|-------------|
| `DatePickerField` / `DatePickerSheet` | `DatePicker.kt` | Date picker |
| `DateRangePickerField` / `DateRangePickerSheet` | `DateRangePicker.kt` | Date-range picker |
| `TimePickerField` / `TimePickerSheet` | `TimePicker.kt` | Time picker |
| `DateTimePickerField` / `DateTimePickerSheet` | `DateTimePicker.kt` | Date-time picker |
| `PickerSheet` | `PickerSheet.kt` | Shared sheet shell for all three picker modes (internal) |
| `MonthPickerPanel` | `MonthPicker.kt` | Shared month picker panel (internal) |
| `PickerQuickChip` / `PickerNavButton` / `PickerSectionLabel` / `PickerHintDot` | `PickerControls.kt` | Shared picker controls (internal) |
| `WeekdayHeader` / `SwipeMonthHint` | `CalendarComponents.kt` | Shared calendar header and swipe hint (internal) |
| `Sparkline` | `Sparkline.kt` | Compact intraday trend line for holdings and watchlist rows |
| `StockRow` | `StockRow.kt` | Stock item shared by dashboard, holdings and watchlist (sparkline, badge and drag slots) |
| `LineChart` | `LineChart.kt` | Reusable line chart (trend lines, baseline, touch interaction) |
| `KLineChart` | `KLineChart.kt` | K-line candlestick chart (MA lines, volume bars, crosshair, tooltip) |
| `DailyPriceChart` | `DailyPriceChart.kt` | Daily close line chart (trade markers, pan, pinch/wheel zoom, visible-range stats) |
| `ChartPlaceholder` | `ChartPlaceholder.kt` | Loading/empty placeholder that reserves the chart header and plot height |
| `ChartRangeStatsRow` | `ChartRangeStatsRow.kt` | Visible-range change/high/low stats row (internal) |
| `MarketCapTreemap` | `MarketCapTreemap.kt` | Holdings weight treemap (investment weight) |
| `TransactionCard` | `TransactionCard.kt` | Transaction card |
| `TransactionTypeBadge` | `TransactionTypeUi.kt` | Transaction type badge and display helpers |
| `GainfulSnackbar` / `ObserveSnackbarEvents` | `Snackbar.kt` | Unified snackbar and event bridge |
| `GainfulErrorPage` | `ErrorPage.kt` | Error page |
| `AutoSizeText` | `AutoSizeText.kt` | Auto-sizing text with a MaterialTheme style |
| `ProvideGainLossColors` | `GainLossColors.kt` | Gain/loss color context |

#### Relative Time (`core/timeago`)

| Component | File | Description |
|-----------|------|-------------|
| `rememberTimeAgoText` / `rememberTimeAgoLabel` / `formatTimeAgoLabel` | `TimeAgoText.kt` | Social-style relative time (just now / X seconds ago / ... / fixed date) with automatic refresh |

### Testing

```bash
./gradlew allTests
```

## License

This project is licensed under the [Apache License 2.0](../LICENSE).
