# Architecture

Gainful is a Kotlin Multiplatform and Compose Multiplatform application targeting Android, iOS,
and Desktop (JVM), with a Ktor backend. The client uses MVI for screen state and Clean
Architecture layering for domain and data access.

## Data flow

```
User action → Intent → ViewModel → State → UI
      ↑                                │
      └────────────────────────────────┘
```

## Project structure

The project follows a [Now in Android](https://github.com/android/nowinandroid)-style module
layout:

```
Gainful/
├── shared/                    # Shared KMP library and app assembly
│   └── src/
│       ├── commonMain/        # Platform-agnostic code
│       ├── androidMain/       # Android platform implementation
│       ├── iosMain/           # iOS platform implementation
│       └── jvmMain/           # Desktop platform implementation
├── core/                      # Core modules
│   ├── common/                # Utilities, extensions, constants
│   ├── model/                 # Data models (DTOs, entities)
│   ├── ui/                    # Charts, date/time pickers, business UI components
│   ├── timeago/               # Localized relative-time labels and Compose ticker
│   ├── designsystem/          # Design system components, Material 3 theme, color palette
│   ├── data/                  # Repository interfaces and offline implementations
│   ├── database/              # Local data source (Room + BundledSQLiteDriver)
│   ├── datastore/             # Preferences and Proto DataStore
│   ├── network/               # Remote data source (Ktor)
│   ├── domain/                # Use cases, organized by business domain
│   │   ├── asset/             # Asset search
│   │   ├── dashboard/         # Dashboard (PnL calculation)
│   │   ├── holding/           # Holdings
│   │   ├── quote/             # Quote hydration and caching
│   │   ├── transaction/       # Transactions
│   │   └── watchlist/         # Watchlist
│   ├── sync/                  # SyncScheduler, push hints, local outbox retries, quotes/K-lines
│   ├── file/                  # File I/O utilities
│   ├── navigation/            # Navigation config (Navigation3)
│   ├── ksafe/                 # Secure storage (platform-native keychain/keystore)
│   ├── widget/                # Widget data bridge (iOS/Android home screen widgets)
│   └── proto/                 # Protobuf data models (Wire)
├── feature/                   # Feature modules, one per business area
│   ├── dashboard/             # Dashboard (assets, PnL, holdings trend)
│   ├── watchlist/             # Watchlist (search, drag reorder, unfollow confirmation)
│   ├── holdings/              # Holdings (overview, detail, charts, allocation)
│   ├── transactions/          # Transactions (filters, add, detail)
│   ├── settings/              # Settings (preferences, CSV import/export)
│   ├── account/               # Account (login, registration, profile, security)
│   └── legal/                 # Legal documents (terms of service, privacy policy)
├── api/                       # API contracts
│   ├── rest/                  # Shared REST DTOs, API path constants, failure types
│   └── push/                  # Shared WebSocket push protobuf protocol
├── androidApp/                # Android application entry point
├── desktopApp/                # Desktop application entry point
├── iosApp/                    # iOS application (Xcode project)
└── server/                    # Ktor backend server
    ├── app/                   # Deployable app, composition root, HTTP features
    └── sync/                  # WebSocket push hub and handler
```

## Module boundaries

- `feature/` primarily depends on `core/domain/`, `core/model/`, `core/ui/`, and
  `core/designsystem/`. Feature ViewModels may use narrowly scoped `core/data/` or `core/sync/`
  services when no domain wrapper exists. Features may depend on shared feature modules such as
  `feature/legal/` for cross-cutting content.
- `core/domain/` depends on `core/data/` and `core/model/`.
- `core/data/` defines repository interfaces and offline implementations; `core/database/` and
  `core/network/` provide lower-level storage and network implementations.
- `core/timeago/` depends on `core/ui/` for `LocalTimeZone` and localized date helpers. Features
  that display relative time add it explicitly.
- `shared/` is the aggregator. It depends on all `core/` and `feature/` modules.
- `api/rest/` is the shared client/server protocol layer. It must not depend on client UI or
  server implementation modules.
- `api/push/` is the shared WebSocket push protocol. `:server:sync` owns the connection hub and
  handler and must not depend on `:server:app`, the database, or Koin. `:server:app` wires auth,
  session validation, Koin, and the route to the sync handler.
- Client sync is coordinated by `SyncScheduler`: per-domain single-flight workers with trailing
  requests, push-event debouncing, heartbeat watermark checks, a five-minute fallback only
  when push is not heartbeat-capable, and an independent local-outbox timer. `SyncMetrics`
  exposes trigger/run/trailing/queue/heartbeat counters, and `SyncStatusService` combines
  durable local state with those metrics for the Settings sync status entry.
- Transaction/watchlist changes and session revocations are recorded in `sync_outbox` inside
  the same database transaction. Each server instance polls the shared outbox and sends hints
  or revocation closes to its local connections; heartbeats carry the latest transaction
  cursor and watchlist version so clients can verify completeness without a fixed polling
  tick. Transaction pagination reads `limit + 1` rows so `nextCursor` is only returned when
  another page exists.

## Tech stack

| Area | Technology | Purpose |
|---|---|---|
| UI | Compose Multiplatform | Declarative cross-platform UI |
| Platform | Kotlin Multiplatform | Shared code for Android, iOS, and Desktop |
| Navigation | Navigation3 | Compose cross-platform navigation |
| Networking | Ktor | HTTP client and server |
| Local storage | Room + DataStore | Cross-platform database, preferences, and Proto data |
| DI | Koin | Dependency injection |
| Date/time | kotlinx-datetime | Cross-platform date and time handling |
| i18n | Compose Resources | Multi-module Chinese/English strings |
| Server data | Exposed | SQL DSL for PostgreSQL and H2 |
| Server auth | JWT + server sessions | Access tokens, refresh rotation, session management |
| Realtime sync | WebSocket + Protobuf/Wire | Foreground push hints and session revocation |

Versions are managed in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml).

## Platform support

- **Android**: minSdk 26, targetSdk 37, compileSdk 37.1.
- **iOS**: iOS 18.2+, arm64 device and Apple Silicon simulator.
- **Desktop**: JVM app for macOS 13+ (Apple Silicon), Windows 10+ (x64), and Ubuntu 22.04+
  (x64); packaged distributions include a runtime.
- **Server**: Ktor on the JVM with PostgreSQL in production and H2 for tests.

## Related documents

- [Development guide](development.md) — build, test, and project conventions.
- [API contract](api-contract.md) — stable client/server protocol.
- [Sync push](sync-push.md) — WebSocket push protocol and module boundaries.
- [Local account data](local-account-data.md) — multi-account ownership and lifecycle.
- [UI components](ui-components.md) — component index and design-system rules.
