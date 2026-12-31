# Gainful

> Track every growth, trace every gain.

[中文版](README.md) · [Documentation](docs/README.md) · [Changelog](docs/CHANGELOG_EN.md)

![Platforms](https://img.shields.io/badge/platforms-Android%20%7C%20iOS%20%7C%20Desktop-2F81F7?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Compose-Multiplatform-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/license-Apache%202.0-3FB950?style=flat-square)](https://www.apache.org/licenses/LICENSE-2.0)

![Gainful across desktop and mobile: the desktop dashboard beside the mobile holdings screen.](docs/assets/hero-en.png)

Gainful is a personal portfolio tracking and P&L analysis app built with Kotlin Multiplatform and
Compose Multiplatform for Android, iOS, and Desktop (macOS, Windows, Linux). Data stays local by
default; signing in adds cross-device transaction and watchlist sync through the Ktor server.

Kotlin Multiplatform · Compose Multiplatform · Ktor · Room · DataStore

## Features

- **Portfolio overview** — total assets, daily P&L, and historical P&L, with day/week/month/year
  breakdowns.
- **Holdings analysis** — open and closed positions, allocation weights, an expandable treemap, and
  stock K-lines with trade markers.
- **Watchlist and transactions** — drag-to-reorder watchlist with sync; filters, CSV import, and
  CSV export.
- **Multi-account and sync** — isolated local accounts; signing in syncs transactions and
  watchlist across devices with session management.
- **Local-first** — cached quotes and K-lines remain available on weak or offline connections.
- **Server** — Ktor + PostgreSQL with JWT auth, email verification, session management, rate
  limits, and Flyway migrations.
- **Desktop experience** — collapsible and resizable sidebar, remembered window state, native file
  pickers, and platform title-bar support.

## Platforms

| Platform | Version | Highlights |
| --- | --- | --- |
| Android | 26+ | Phones and tablets; bottom navigation, wide-screen rail, home-screen widget |
| iOS | 18.2+ | iPhone and iPad; home-screen widget |
| Desktop | macOS 13+ / Windows 10+ / Ubuntu 22.04+ | Collapsible sidebar, remembered window state, native file pickers |
| Web | Desktop browsers with WebAssembly GC and OPFS | Compose Web, browser-local data, cookie sessions |
| Server | Ktor + PostgreSQL | JWT auth, session management, transaction and watchlist sync APIs |

Desktop is a dedicated sidebar workspace rather than a stretched phone UI: the sidebar resizes
between 180–320dp, collapses to an icon rail, and the window remembers its size, position, and
maximized state. macOS keeps the native window controls, while Windows and Linux use an app-drawn
title bar.

## Interface Preview

### Mobile

The same UI uses bottom navigation on phones and switches to a navigation rail at expanded widths.

![Android device screenshots: portfolio value and intraday performance on the dashboard, alongside allocation and individual holdings.](docs/assets/portfolio-en.png)

Open the allocation bar on the holdings page to compare positions by area; collapse it to return to
the holdings list.

![Android recording of the allocation bar expanding into a treemap and collapsing back into the holdings page.](docs/assets/allocation-en.gif)

### Desktop

The desktop app adds a collapsible, resizable sidebar, a wider card grid, and end-anchored side
sheets for large windows.

<p align="center">
  <img src="docs/assets/desktop-en.png" width="49%" alt="Desktop dashboard with the sidebar expanded">
  <img src="docs/assets/desktop-en-collapsed.png" width="49%" alt="Desktop dashboard with the sidebar collapsed">
</p>

<p align="center"><sub>Left: expanded sidebar · Right: collapsed sidebar</sub></p>

## Quick Start

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:hotRun --auto
```

`hotRun --auto` enables hot reload. Package the desktop app with `packageDmg`, `packageMsi`, or
`packageDeb` for macOS, Windows, and Linux respectively.

Desktop supports macOS 13+ (Apple Silicon), Windows 10+ (x64), and Ubuntu 22.04+ (x64). See the
[desktop release guide](docs/desktop-release.md) for data locations, signing, and release steps.

### Web

```bash
./gradlew :web:app:wasmJsBrowserDistribution
```

See the [Web client guide](docs/web.md) for the build, required cross-origin isolation headers,
same-origin deployment, and browser session model.

### iOS

Open `iosApp/iosApp.xcodeproj`, set `TEAM_ID` in
`iosApp/Configuration/Config.xcconfig`, then run from Xcode.

### Server

```bash
APP_ENV=development ./gradlew :server:app:run
```

Apply Flyway migrations first. See [server/README.md](server/README.md) for database configuration
and deployment.

The client can be used in local mode without a server. To enable sign-in and multi-device sync, set
`SERVER_BASE_URL` in the repository root's `local.properties` and rebuild.

See the [development guide](docs/development.md) for prerequisites, tests, and conventions.

## Documentation

- [Architecture](docs/architecture.md)
- [Development guide](docs/development.md)
- [API contract](docs/api-contract.md)
- [Server](server/README.md)
- [UI components](docs/ui-components.md)
- [Design system](docs/design-system.html)
- [Full documentation index](docs/README.md)

## License

Apache License 2.0. See <https://www.apache.org/licenses/LICENSE-2.0>.
