# Gainful

> Track every growth, trace every gain.

[中文版](README.md) · [Documentation](docs/README.md) · [Changelog](docs/CHANGELOG_EN.md)

![Gainful icon](docs/assets/app-icon.png)

Gainful is a personal portfolio tracking and P&L analysis app built with Kotlin Multiplatform
and Compose Multiplatform, targeting Android, iOS, and Desktop (JVM), with a Ktor backend.

Kotlin Multiplatform · Compose Multiplatform · Ktor · Room · DataStore

![Android device screenshots: portfolio value and intraday performance on the dashboard, alongside allocation and individual holdings.](docs/assets/portfolio-en.png)

## Features

- Portfolio dashboard with daily and period P&L
- Holdings, closed positions, and allocation breakdown
- Watchlist with drag reordering and server sync
- Transactions with filters, CSV import, and CSV export
- Local multi-account data isolation
- Background sync for quotes, transactions, and watchlist
- Ktor server with JWT auth, email verification, and session management

### Portfolio allocation

Tap the allocation bar to compare holdings by area in a full-screen treemap. Collapse it to return to the holdings list.

![Android recording of the allocation bar expanding into a treemap and collapsing back into the holdings page.](docs/assets/allocation-en.gif)

## Platforms

- Android 26+
- iOS 18.2+
- Desktop (macOS, Windows, Linux)
- Server (Ktor + PostgreSQL)

## Quick Start

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
./gradlew :desktopApp:run
```

Use `./gradlew :desktopApp:hotRun --auto` for hot reload.

### iOS

Open `iosApp/iosApp.xcodeproj`, set `TEAM_ID` in
`iosApp/Configuration/Config.xcconfig`, then run from Xcode.

### Server

```bash
APP_ENV=development ./gradlew :server:run
```

Apply Flyway migrations first. See [server/README.md](server/README.md) for database and
deployment setup.

See the [development guide](docs/development.md) for prerequisites, tests, and conventions.

## Documentation

- [Architecture](docs/architecture.md)
- [Development guide](docs/development.md)
- [API contract](docs/api-contract.md)
- [UI components](docs/ui-components.md)
- [Design system](docs/design-system.html)
- [Full documentation index](docs/README.md)

## License

Apache License 2.0. See <https://www.apache.org/licenses/LICENSE-2.0>.
