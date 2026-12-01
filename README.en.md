# Gainful

> Track every growth, trace every gain.

[中文版](../README.md)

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
│   ├── ui/                    # Common UI components, theme
│   ├── designsystem/          # Design system tokens, shared styling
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
│   ├── dashboard/             # Dashboard
│   ├── watchlist/             # Watchlist (search, drag reorder, unfollow confirmation)
│   ├── holdings/              # Holdings (overview/ + detail/ + di/)
│   ├── transactions/          # Transactions (overview/ + add/ + di/)
│   ├── settings/              # Settings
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
| Kotlin | 2.4.0 |
| Compose Multiplatform | 1.11.1 |
| Material3 | 1.12.0-alpha02 |
| Gradle | 9.6.1 |
| AGP | 9.2.1 |
| Ktor | 3.5.1 |
| Room | 2.8.4 |
| Koin | 4.2.2 |
| Exposed | 1.3.1 |
| kotlinx-datetime | 0.8.0 |

### Platform Support

- **Android**: minSdk 26, targetSdk 37, compileSdk 37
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

# macOS DMG build (with Applications symlink)
./gradlew :desktopApp:createDmg
```

### iOS

1. Open `iosApp/iosApp.xcodeproj`
2. Select simulator or device in Xcode
3. Click Run (first build triggers Gradle to compile shared module automatically)

> ⚠️ iOS build requires setting `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`

### Server

Backend server providing RESTful API, JWT authentication, and data management.

```bash
./gradlew :server:run
```

**Tech Stack**: Kotlin + Ktor (Netty) + Exposed 1.3.1 (DSL) + PostgreSQL

| Category | Technology |
|----------|------------|
| HTTP Framework | Ktor (Netty engine) |
| ORM | Exposed 1.3.1 (DSL) |
| Database | PostgreSQL (production) / H2 (testing) |
| Auth | JWT + server-side session management |
| Docs | Swagger UI (`/swagger`) |

**API Endpoints**:

| Endpoint | Description |
|----------|-------------|
| `POST /api/auth/register` | Register |
| `POST /api/auth/login` | Login (returns JWT) |
| `POST /api/auth/refresh` | Refresh token |
| `GET /api/users/me` | Get user profile |
| `PUT /api/users/me` | Update user profile |
| `POST /api/users/avatar` | Upload avatar (multipart) |
| `GET /api/users/sessions` | List sessions |
| `DELETE /api/users/sessions` | Revoke other sessions |
| `GET /api/transactions` | List transactions |
| `POST /api/transactions` | Create transaction |
| `DELETE /api/transactions/{id}` | Delete transaction |

> **Time Fields**: Transaction time fields (`tradeDate`, `createdAt`, `updatedAt`, `deletedAt`) use **Long (epoch millis)**. Client handles display format conversion.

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
│   └── service/                # Business logic (Auth, User, Session, Transaction)
├── src/main/resources/
│   ├── application.conf        # HOCON config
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
- **Network**: `publicHttpClient` includes platform-specific User-Agent (Android/iOS/Desktop), other clients don't

### Shared UI Components (`core/ui`)

| Component | File | Description |
|-----------|------|-------------|
| `GainfulScaffold` | `ScreenScaffold.kt` | Common screen layout container (optional top bar) |
| `NavButton` | `Button.kt` | Circular navigation button (‹ ›) |
| `PrimaryButton` | `Button.kt` | Filled button (customizable color) |
| `SecondaryButton` | `Button.kt` | Outlined button |
| `SelectChip` | `Button.kt` | Selectable chip with icon + label |
| `SquareIconButton` | `Button.kt` | Square icon toggle button |
| `GainfulDialog` | `Dialog.kt` | Generic dialog container (title + content + buttons) |
| `ConfirmDialog` | `Dialog.kt` | Confirm dialog (customizable confirm button color) |
| `GainfulTopAppBar` | `TopAppBar.kt` | Top navigation bar |
| `BottomBar` / `Modifier.bottomBarPadding()` | `BottomBar.kt` | Bottom navigation bar / bottom padding modifier |
| `DatePickerField` / `CalendarDialog` | `DatePicker.kt` | Date picker |
| `TimePickerField` / `TimePickerDialog` | `TimePicker.kt` | Time picker |
| `DateTimePickerField` / `DateTimePickerDialog` | `DateTimePicker.kt` | Date-time picker |
| `LoadingIndicator` | `Loading.kt` | Loading state indicator |
| `TransactionCard` | `TransactionCard.kt` | Transaction card |
| `Sparkline` | `Sparkline.kt` | Compact intraday trend line for holdings and watchlist rows |
| `LineChart` | `LineChart.kt` | Reusable line chart (trend lines, baseline, touch interaction) |
| `KLineChart` | `KLineChart.kt` | K-line candlestick chart (MA lines, volume bars, crosshair, tooltip) |
| `BackNavigationIcon` / `NavIcons` | `NavIcons.kt` | Navigation icons |

### Testing

```bash
./gradlew allTests
```

## License

This project is licensed under the [Apache License 2.0](../LICENSE).
