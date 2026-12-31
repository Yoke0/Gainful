# Development

This guide covers local builds, tests, and project conventions. Agent-specific rules live in
[AGENTS.md](../AGENTS.md); server setup and deployment live in
[server/README.md](../server/README.md).

## Prerequisites

- JDK 17.
- Android SDK; set `sdk.dir` in `local.properties`.
- Xcode and an Apple development team for iOS builds.
- PostgreSQL for production-style server runs; H2 is used by server tests.

### Connect a client to the backend

Device-local mode does not need a server. To test sign-in or account sync, set `SERVER_BASE_URL`
in the repository root's gitignored `local.properties` before building the client:

```properties
SERVER_BASE_URL=https://api.example.com
```

Replace the example with your server's origin, reachable **from the target device**. On a
physical device, `localhost` refers to the device, not your development machine. The URL
defaults to an empty string and is compiled into the client; rebuild after changing it.

## Build and run

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:hotRun --auto
./gradlew :desktopApp:packageDmg
./gradlew :desktopApp:packageMsi
./gradlew :desktopApp:packageDeb
```

Desktop uses a persistent, collapsible sidebar shell. On macOS the window keeps the native
traffic lights and extends Compose content under the transparent title bar; the window outline
follows the system-provided macOS radius. On Windows the window keeps its native frame styles
while JBR's custom title bar removes the system caption, so Windows 11 can round the corners (the
system's maximum 8px) and draw the system shadow; Compose draws the same 44dp title bar with the
brand and sidebar header on the left and window controls on the right. Windows 10 keeps square
corners. Without JBR the window falls back to an undecorated square frame. On Linux the window
hides native decorations, keeps square corners, and draws the same 44dp title bar. On macOS,
Windows, and Linux, double-clicking the title bar toggles the window between its floating size
and a maximized window that fills the available screen area. The window remembers its size,
position, and floating, maximized, or fullscreen state across launches.
Platform-specific window chrome lives under `desktopApp/src/main/kotlin/com/yoke/gainful/window/`,
with dedicated macOS, Windows, and Linux implementations and a native-title-bar fallback for other
desktop OSes behind `WindowPlatform`. On macOS the content panel stays immersive under the native
title bar while page headers use the same top app bar height as Windows and Linux; the sidebar
header stays below the native traffic lights and uses the same 44dp brand row. App-drawn title
bars reserve their own row above the content, so page top bars and overlays keep their normal
metrics. Their drag area uses Compose's `WindowDraggableArea` and is layered inside the title bar
below the controls, so the app-wide pointer cursor host cannot hide it from hit testing. The title
bar controls are 46x32dp and use Compose-drawn 10dp vector glyphs, so they do not depend on Segoe
Fluent Icons, Segoe MDL2 Assets, or the Linux icon theme. The brand header uses a 28dp logo and a
30dp collapse button. On Windows the entry point enables
`skiko.rendering.windows.direct3DSynchronousLiveResize` so maximize and restore transitions render
smoothly.

Desktop packaging is configured by the `gainful.desktop.application` convention plugin, with the
desktop packaging helpers under `build-logic/convention/src/main/kotlin/com/yoke/gainful/desktop`.
macOS display names are
localized with `InfoPlist.strings`; Linux `.desktop` names are localized after `packageDeb`.
The supported desktop matrix is macOS 13+ Apple Silicon, Windows 10+ x64, and Ubuntu 22.04+ x64.

App icons are generated from `branding/app-icon.svg` with `scripts/icons/generate-app-icons.py`:

```bash
npm --prefix scripts/icons install
python3 -m pip install -r scripts/icons/requirements.txt
python3 scripts/icons/generate-app-icons.py
```

The script writes iOS, desktop, Android, and Compose assets under `build/icon-output` by default.
Pass `--install` to copy them into the iOS asset catalog, desktop resources, Android `res/`, and
the Compose design-system drawable. The SVG uses `background`, `android-background`,
`foreground`, and `monochrome` groups; `data-foreground-padding` on the root controls adaptive
foreground padding.

Desktop OS detection is centralized in `core/common/.../DesktopOs.kt`. Use `DesktopOs.current()`
and its platform flags for OS branching instead of parsing `os.name`. The desktop Gradle build
script uses Gradle's `OperatingSystem` for build-time conditions.

Desktop Room and DataStore files live under `~/Library/Application Support/Gainful` on macOS,
`%LOCALAPPDATA%\Gainful` on Windows, and `$XDG_DATA_HOME/gainful` (or
`~/.local/share/gainful`) on Linux. On first launch the app migrates legacy files from the old
temporary directory. A per-user lock in the same directory prevents a second instance from
opening the database. Signing, notarization, and release steps are in
[desktop-release.md](desktop-release.md).

### iOS

Open `iosApp/iosApp.xcodeproj`, select a simulator or device, and run. The first build invokes
Gradle to compile the shared module. Set `TEAM_ID` in
`iosApp/Configuration/Config.xcconfig` before building for a device.

### Server

Apply Flyway migrations first, then run the server:

```bash
APP_ENV=development ./gradlew :server:app:run
```

See [server/README.md](../server/README.md) for database configuration, migrations, and
production requirements. Production defaults to `APP_ENV=production` and requires an explicit
`JWT_SECRET`.

## Tests

```bash
./gradlew jvmTest        # multiplatform JVM tests
./gradlew :server:app:test   # server tests (H2)
./gradlew :server:sync:test  # WebSocket push hub tests
./gradlew spotlessCheck  # formatting check
```

CI runs `jvmTest`, the server tests, `spotlessCheck`, and `:androidApp:assembleDebug`. Tests live
in each module's `commonTest` or `jvmTest`; server tests use `server/app/src/test` with H2. The
Wasm test executables for library modules are disabled, so `allTests` is not used in CI.

## Project conventions

- **Package**: `com.yoke.gainful`.
- **Dependencies**: Gradle Version Catalog (`gradle/libs.versions.toml`).
- **Project references**: use `projects.shared`, not `:shared` (`TYPESAFE_PROJECT_ACCESSORS` is
  enabled).
- **iOS framework**: static framework named `Shared`.
- **Compose resources**: each UI module keeps `src/commonMain/composeResources/values/strings.xml`
  (Chinese) and `values-en/strings.xml` (English).
- **Generated resource IDs**: `gainful.<module>.generated.resources.*`.
- **Format strings**: use positional arguments such as `%1$d` and `%2$s`.
- **Time zones and date/time**: UI reads the device zone through `LocalTimeZone.current`,
  observed by `TimeZoneMonitor`. Pure formatting/parsing lives in `core/common`; localized date
  display helpers live in `core/ui`; relative time labels live in `core/timeago`. Do not assemble
  date/time strings manually in feature code.
- **Responsive navigation**: desktop entry points use the persistent sidebar shell
  (`DesktopSidebar`); mobile compact/medium windows use `BottomBar` for top-level destinations, and
  expanded-width windows use `NavigationRail`, including secondary destinations. Top-level
  destinations are defined in
  `shared/src/commonMain/kotlin/com/yoke/gainful/navigation/NavItem.kt`.
- **Bottom spacing**: pages use a 16dp tail. `Modifier.pageBottomPadding()` handles the 80dp
  bottom bar on compact top-level pages and the platform bottom inset. IME pages use
  `Modifier.platformImePadding()`.
- **Content width**: the top bar and content are centered independently. `GainfulScaffold`
  defaults both `topBarMaxWidth` and `contentMaxWidth` to `PageContentMaxWidth` (960dp);
  single-column forms use `FormContentMaxWidth` (560dp) for content, auth content uses
  `AuthContentMaxWidth` (420dp), the top bar keeps the page width, and intentional
  full-bleed regions pass `null`. On desktop the default 1120dp window leaves about 872dp
  after the sidebar, so ordinary pages fill that width until the window grows past 960dp.
- **Adaptive sheets**: modal sheets use `GainfulAdaptiveSheet` and follow the official window
  width size class from `currentWindowAdaptiveInfoV2()`: compact/medium widths use the bottom
  sheet, expanded and larger widths use the end-anchored `GainfulSideSheet`. Do not use a raw dp
  breakpoint or a centered dialog for a sheet. Use `contentScrollable = false` for lazy or custom
  scroll content and `onCloseRequest` when a sheet must intercept dismissal. Sheet bottom actions
  use `GainfulSheetFooter`; do not hand-roll footer button rows or widths.
- **Modal width**: dialogs and bottom sheets share `OverlayMaxWidth` (640dp). Side sheets use
  `SideSheetWidth` (400dp); do not add per-sheet width overrides.
- **Network clients**: `publicHttpClient` includes a platform-specific User-Agent
  (Android/iOS/Desktop); other clients do not.

## Localization

- Add new strings to the owning UI module's `values/strings.xml` (Chinese) and
  `values-en/strings.xml` (English).
- Use positional format arguments, not bare `%d` or `%s`.
- ViewModels cannot call `stringResource`; resolve strings in the UI layer.
- See [AGENTS.md](../AGENTS.md) for the full localization rules.

## Android verification

For Android UI changes, verify on a device using the `android` CLI and the workflow in
[AGENTS.md](../AGENTS.md). Keep verification screenshots under `.tmp/<task>/` and do not commit
them.

## UI and design

Use the component index in [ui-components.md](ui-components.md) and the visual reference in
[design-system.html](design-system.html). The design-system rules are summarized in
[ui-components.md](ui-components.md#theme-and-styling).

## Commit and PR conventions

Follow the Conventional Commits rules and PR guidance in
[AGENTS.md](../AGENTS.md#git-commit-convention).

## Documentation

See the [documentation index](README.md) for architecture, API, security, and operational
references.
