# Gainful — Agent Guide

## Project

Kotlin Multiplatform + Compose Multiplatform app targeting Android, iOS, and Desktop (JVM), with a Ktor backend server.
Architecture: **MVI** (Model-View-Intent), Clean Architecture layering.
UI copy is localized in Chinese (default) and English. Dark-only Material 3 theme (`GainfulTheme` provides colorScheme, typography, and shapes).

## References

- Project overview: [`README.md`](README.md) / [`README.en.md`](README.en.md)
- Architecture and project structure: [`docs/architecture.md`](docs/architecture.md)
- Development guide: [`docs/development.md`](docs/development.md)
- Desktop release guide: [`docs/desktop-release.md`](docs/desktop-release.md)
- Documentation index: [`docs/README.md`](docs/README.md)
- Server API, security, project structure, environment, deployment, migrations: [`server/README.md`](server/README.md)
- Stable client/server API contract: [`docs/api-contract.md`](docs/api-contract.md)
- Local account data ownership and lifecycle: [`docs/local-account-data.md`](docs/local-account-data.md)
- Security model and known hardening follow-ups: [`docs/security.md`](docs/security.md)
- UI component index: [`docs/ui-components.md`](docs/ui-components.md)
- Design system: [`docs/design-system.html`](docs/design-system.html)
- Stock calculation rules: [`docs/stock-calculation-rules.md`](docs/stock-calculation-rules.md)
- Release changelogs: [`docs/CHANGELOG.md`](docs/CHANGELOG.md) / [`docs/CHANGELOG_EN.md`](docs/CHANGELOG_EN.md)
- Versions and dependencies: [`gradle/libs.versions.toml`](gradle/libs.versions.toml)

## Modules

- `shared/` — KMP library. Shared UI and logic live here.
  - `commonMain/` — platform-agnostic code (all targets)
  - `androidMain/` — Android platform implementation
  - `iosMain/` — iOS platform implementation
  - `jvmMain/` — Desktop platform implementation
- `core/` — Core modules (Clean Architecture)
  - `common/` — Utilities, extensions, constants
  - `model/` — Data models (DTOs, Entities)
  - `ui/` — Charts (including shared chart shell/stats), date/time pickers, transaction card, snackbar (component index in `docs/ui-components.md`)
  - `timeago/` — Social-style relative time labels, Compose renderer/ticker, and localized strings
  - `designsystem/` — Design system: Material 3 theme (color, type, shape), scaffold, buttons, dialogs, bottom sheets, navigation
  - `data/` — Repository interfaces, offline implementations, and device time-zone monitoring
  - `database/` — Room with BundledSQLiteDriver (cross-platform)
  - `datastore/` — Preferences and Proto DataStore (settings and watchlist order)
  - `network/` — Ktor HTTP client (expect/actual per platform, platform-specific User-Agent)
  - `domain/` — UseCases (asset, dashboard, holding, quote, transaction, watchlist)
  - `sync/` — Background data sync (quotes, K-lines, transactions, watchlist)
  - `file/` — File I/O utilities
  - `navigation/` — Navigation config (Navigation3)
  - `ksafe/` — Secure storage (platform-native keychain/keystore)
  - `widget/` — Widget data bridge (iOS/Android home screen widgets)
  - `proto/` — Protobuf data models (Wire)

- `feature/` — Feature modules (per business or shared flow)
  - `dashboard/`, `watchlist/`, `holdings/`, `transactions/`, `settings/`, `account/`, `legal/`
  - Sub-packages: `overview/` (main list), `add/` / `detail/` / `import/` (secondary screens), `components/` (screen-local UI), `di/` (Koin modules)
- `androidApp/` — Android entry point (`MainActivity`)
- `desktopApp/` — Desktop entry point (`main.kt`, main class `com.yoke.gainful.MainKt`)
- `iosApp/` — iOS project (Xcode, Swift). Uses `MainViewController.kt` from `shared/iosMain`
- `api/rest/` — API contracts (shared DTOs, path constants, `Failure`, `FailureResponse`, `TransactionRules`)
- `api/push/` — shared WebSocket push protocol (Protobuf/Wire envelope and event types)
- `server/app/` — Ktor backend app and composition root (see [Server](#server) below)
- `server/sync/` — WebSocket push hub, handler, and protocol mapping

## Build & Run

```bash
# Android
./gradlew :androidApp:assembleDebug

# Desktop
./gradlew :desktopApp:run                  # standard
./gradlew :desktopApp:hotRun --auto        # hot reload
./gradlew :desktopApp:packageDmg           # macOS arm64 DMG
./gradlew :desktopApp:packageMsi           # Windows x64 MSI
./gradlew :desktopApp:packageDeb           # Linux x64 deb

# iOS — open in Xcode (requires TEAM_ID in iosApp/Configuration/Config.xcconfig)
open iosApp/iosApp.xcodeproj

# Server — local development (apply Flyway migrations first; see server/README.md)
APP_ENV=development ./gradlew :server:app:run
```

## Tests

```bash
./gradlew jvmTest                          # multiplatform JVM tests
./gradlew :server:app:test                 # server tests (H2)
./gradlew :server:sync:test                # push hub tests
./gradlew spotlessCheck                    # formatting
```

Run the relevant tests after changes. CI runs `jvmTest`, the server tests, `spotlessCheck`, and `:androidApp:assembleDebug`. Tests live in each module's `commonTest`/`jvmTest`; server tests use `server/app/src/test` with H2. Library Wasm test executables are disabled, so CI does not use `allTests`.

## Conventions

- Package: `com.yoke.gainful`
- Dependencies managed via Gradle version catalog (`gradle/libs.versions.toml`)
- `TYPESAFE_PROJECT_ACCESSORS` enabled — use `projects.shared` (not `:shared`)
- iOS framework name: `Shared` (static)
- Compose resources in each UI module's `src/commonMain/composeResources/`
- Generated resource IDs: `gainful.<module>.generated.resources.*`
- **No fully-qualified references** — always import then use directly. E.g. `delay(1000.milliseconds)` not `kotlinx.coroutines.delay(1000)`, `Clock.System.now()` not `kotlin.time.Clock.System.now()`
- **Duration overloads for time APIs** — use the `Duration` overloads for coroutine and flow timing APIs (`delay`, `withTimeout`, `withTimeoutOrNull`, `advanceTimeBy`, `debounce`, `sample`, `timeout`, etc.): `delay(1000.milliseconds)`, not `delay(1000)`. Keep `Long` constants and config fields as-is and convert at the call site.
- **English-only source code and comments** — use English for identifiers, comments, docstrings, and developer-facing text. Keep localized UI copy in `composeResources/`; do not hardcode Chinese text in source files. Preserve Chinese UI translations in `values/strings.xml` and provide English translations in `values-en/strings.xml`.
- **Desktop OS detection** — use `DesktopOs.current()` from `core/common` for OS branching instead of parsing `os.name`; the desktop build script uses Gradle's `OperatingSystem`.
- **Shared API failures** — use `Failure` in `api/rest` (`Failure.Http` carries Ktor `HttpStatusCode`; `Failure.Transport` covers client transport failures) and `FailureResponse` on the wire. Feature UI keeps only local validation errors and uses `FailureMessage` from `core/ui`; do not reintroduce `ApiError`/`ApiFailure` or duplicate generic API error enums.

## Dependency Rules

- `feature/` primarily depends on `core/domain/`, `core/model/`, `core/ui/`, and `core/designsystem/`; feature ViewModels may use narrowly scoped `core/data/` or `core/sync/` services when no domain wrapper exists; features may depend on shared feature modules such as `feature/legal/` for cross-cutting content
- `core/domain/` depends on `core/data/` and `core/model/`
- `core/data/` defines repository interfaces and offline implementations; `core/database/` and `core/network/` provide lower-level storage and network implementations
- `core/timeago/` depends on `core/ui/` for `LocalTimeZone` and localized date helpers; features that display relative time add it explicitly
- `shared/` is the aggregator — depends on all `core/` and `feature/` modules

## Temporary Files

- All temporary artifacts (mockups, screenshots, scripts, exports) go in the gitignored repo-root `.tmp/<task>/`; never commit or push `.tmp/`. Durable project docs belong in `docs/`.
- Test/verification screenshots (including `android screen capture`) also go under `.tmp/<task>/`, not the system `/tmp`; remove them when no longer useful.

## Git Commit Convention

Use **Conventional Commits** for commit messages and PR titles. PRs are squash-merged: the PR title (or the single commit title) becomes the commit subject, and the squash body is generated from the branch commit messages, not the PR description. GitHub appends ` (#<pr>)` to the subject automatically. Do not add the PR number yourself.

### 1. Format
`<type>(<scope>): <description>`, or `<type>: <description>` when no scope applies.

### 2. Types
- `feat` — user-visible feature or capability
- `fix` — bug fix
- `refactor` — behavior-preserving code restructuring
- `perf` — performance improvement
- `style` — formatting, whitespace, or purely visual polish with no behavior change
- `test` — tests only
- `docs` — documentation only
- `chore` — build, dependencies, CI, release, and other maintenance

### 3. Scopes
Scope is optional. Use one scope only, naming a concrete product area or subsystem, such as:
- Product areas: `dashboard`, `holdings`, `watchlist`, `transactions`, `settings`, `account`, `auth`
- Shared UI: `ui`, `navigation`, `widget`
- Subsystems: `sync`, `network`, `database`, `datastore`, `server`, `file`
- Platforms: `android`, `ios`, `desktop`
- Build and tooling: `build`, `deps`, `ci`, `release`
- Cross-cutting: `app`, `common`, `i18n`

Do not use a top-level directory or implementation layer as the scope (`feature`, `core`, `shared`, `compose`, `viewmodel`, `di`). Pick the area that owns the change instead. Use `auth` for login/register/session/token behavior and `account` for profile/avatar/account UI. If a change spans several areas, use the primary one or omit the scope.

### 4. Body
Optional for simple, self-explanatory changes. Add a body for complex changes, such as multiple user-visible changes, cross-module behavior, API/data/schema/migration changes, or non-obvious design decisions.

Separate the body from the subject with a blank line. Use a `- ` bullet list, one bullet per change, in the same imperative, lowercase style as the subject; no trailing period. Do not use `*` bullets or mix prose and bullets.

Keep each PR to one commit before merge: a single commit preserves the body as written, while GitHub renders multiple commits as a `*` list.

### 5. Rules
- Use imperative mood: `add`, not `added`.
- Lowercase `<type>`, `<scope>`, and the first letter of `<description>`; keep proper nouns and API names as-is.
- Do not end the subject with a period.
- Keep the subject concise; put details in the commit body (the PR description is not copied into the squash commit).
- When asked to draft a commit message, return only the raw message text, with no explanation or markdown fences.

### 6. Examples
- `feat(dashboard): add portfolio summary card`
- `fix(watchlist): remove follow time from watchlist rows`
- `docs: sync README and AGENTS with current architecture`

## Localization (i18n)

Each UI module has its own `composeResources/` with localized strings:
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

For Android UI changes, verify on a device. Requires the `android` CLI and wireless ADB (see the `android-cli` skill).

```bash
rm -f androidApp/build/outputs/apk/debug/*.apk
./gradlew :androidApp:installDebug
adb shell am force-stop com.yoke.gainful
adb shell am start -n com.yoke.gainful/.MainActivity
android layout
adb shell input tap <x> <y>
android layout --diff
android screen capture -o .tmp/<task>/screen.png
```

`android layout` returns structured JSON. `adb shell input tap` may fail with SecurityException on the first wireless ADB attempt; retry works. Screenshots belong in `.tmp/<task>/`, never `/tmp`.

## UI & Design

Design-system composables live flat in `core/designsystem/src/commonMain/kotlin/com/yoke/gainful/designsystem/components/`, with one file per component family like Material 3. Supporting concerns live in `designsystem/interaction/`, `designsystem/platform/`, `designsystem/theme/`, and `designsystem/transition/`. Charts, pickers, and business UI live in `core/ui/src/commonMain/kotlin/com/yoke/gainful/ui/`; relative time labels live in `core/timeago/src/commonMain/kotlin/com/yoke/gainful/timeago/`. The full component index is in `docs/ui-components.md`; the visual design reference is in `docs/design-system.html`.

- `GainfulTheme` (`core/designsystem/theme/Theme.kt`) wraps `MaterialTheme` with a dark-only color scheme, `GainfulTypography`, and `GainfulShapes`. Use `MaterialTheme.colorScheme`, `typography`, and `shapes`; do not hardcode colors, font sizes, font weights, line heights, or page-level corner radii.
- Interaction feedback uses the shared modifiers in `core/designsystem/src/commonMain/kotlin/com/yoke/gainful/designsystem/interaction/` (`gainfulClickable`, `gainfulListRowClickable`, `gainfulSelectable`, `gainfulToggleable`, `gainfulCombinedClickable`, `gainfulPressScale`, `gainfulScrimClickable`). Do not add raw `.clickable` / `.selectable` / `.toggleable` / `.combinedClickable` calls outside that package (the Glance widget is the only exception). `indication = null` is only allowed inside `gainfulScrimClickable`; `MutableInteractionSource` is only for press scale or visibility reveals. Keep the shared quiet indication and do not reintroduce Material 3 Ripple.
- Desktop pointer cursors use the shared design-system APIs (`gainfulPointerCursor`, `GainfulPointerCursorHost`, `GainfulPointerCursorEffect`). Do not add raw `pointerHoverIcon` or AWT `Cursor` calls outside the design system. Buttons and list rows keep the native arrow; text fields, Material 3 sliders, and text links keep Compose defaults; drag handles, custom sliders, and resize handles use semantic cursors. Drag cursors use system hand cursors (macOS open/closed hand, other platforms Hand/Move); do not bundle self-drawn cursor images. Active drag cursors must be published through the host/effect so they persist when the pointer leaves the handle; hover-only effects use `GainfulPointerCursorPriority.Hover` so they cannot override an active gesture.
- Full-bleed list rows inside clipped or scrollable containers use `gainfulListRowClickable`, whose inset rounded focus ring is not clipped by rounded corners or scroll viewports. Keep at least 6dp content padding on those rows.
- `Color.kt` names describe colors, not UI roles; map palette colors to Material 3 roles in `Theme.kt`. Keep market gain/loss colors in `LocalGainLossColors`, not `error`.
- Deliberate exceptions that may keep raw palette/chart values: chart series colors and chart-internal typography/shapes, fixed success color `Green`, dense import preview typography, brand icon 22dp radius, Glance widget colors, and non-composable `ChartPrimitives` defaults.
- Follow the 4/8dp spacing scale and page/section/card padding documented in `docs/ui-components.md` and `docs/design-system.html`; do not add spacing token objects.
- `AutoSizeText` takes a `style` (default `bodyMedium`); for large numeric values use `MaterialTheme.typography.displaySmall`/`displayMedium` and `fontFamily = FontFamily.Monospace` where the slot is not numeric.
- `PrimaryButton` / `SecondaryButton` use `labelLarge`; they expose `height` (40dp standard, 48dp large) but not `fontSize`/`fontWeight`. `GainfulTextButton` defaults to `labelLarge` with a 40dp minimum height and the shared interaction feedback. Use `color`/`contentColor` for variants such as danger.
- Button naming follows Material3 conventions: `PrimaryButton` (filled), `SecondaryButton` (outlined), `GainfulTextButton` (text-only), `NavIconButton` (circular icon), `SelectChip` (toggleable chip), `SquareIconButton` (square icon).
- Tooltips use `GainfulPlainTooltip` for icon-only controls and `GainfulRichTooltip` / `GainfulInfoTooltip` for metric definitions. Rich tooltip actions use `GainfulTextButton`. Keep chart data tooltips custom; do not use tooltips for critical information, reorder drag handles, or controls that already have visible labels. Tooltips do not replace `contentDescription`.
- Shared desktop hover and tooltip feedback is focus-gated: `GainfulIndication` suppresses hover/focus state layers and tooltips dismiss when the app window loses focus. On desktop, shared focusable controls restore the last keyboard focus when the window regains focus, so a focused tooltip anchor restores its tooltip; hover-only tooltips stay closed while the pointer remains over the anchor. Keep custom hover styling (handle colors, title-bar buttons) gated on `LocalWindowInfo.current.isWindowFocused`; do not special-case individual tooltip timings.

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
- The top bar and content are centered independently. `topBarMaxWidth` defaults to `PageContentMaxWidth` (960dp); `contentMaxWidth` defaults to 960dp. Single-column forms use `FormContentMaxWidth` (560dp) for content; auth content uses `AuthContentMaxWidth` (420dp); the top bar always keeps the page width. Pass `null` only for intentional full-bleed regions.
- `appTopBar` is for navigation chrome and shares `topBarMaxWidth`.
- Located in `core/designsystem/src/commonMain/kotlin/com/yoke/gainful/designsystem/components/Scaffold.kt`

### Inner Column

- Use `verticalArrangement = Arrangement.spacedBy(16.dp)` for spacing between sections
- Do NOT use `Spacer` for inter-section spacing — use `spacedBy` only
- Use `Modifier.verticalScroll(rememberScrollState())` for scrollable content

### Bottom Bar Padding

- Use `Modifier.pageBottomPadding()` on the last content element: 16dp page tail + 80dp floating bar only when `LocalBottomBarVisible` is true + platform bottom inset.
- IME-aware pages: apply `Modifier.platformImePadding()` to the viewport and keep the 16dp tail inside the scroll content.
- Never hardcode `BottomBarHeight`; detail screens do not reserve the bar.

### Sheets

- Modal sheets use `GainfulAdaptiveSheet`. Choose the host from the official Material 3 adaptive width size class (`currentWindowAdaptiveInfoV2().windowSizeClass`): compact/medium widths use the bottom sheet; expanded and larger widths use the end-anchored `GainfulSideSheet`. Do not use a raw dp breakpoint, device-type check, or centered dialog for a sheet. The host is fixed while the sheet is open.
- `GainfulSideSheet` is full-height, end-anchored, and 400dp wide. `OverlayMaxWidth` (640dp) applies to dialogs and bottom sheets; do not add per-sheet width overrides.
- Sheets with lazy or custom scrolling content pass `contentScrollable = false`; the content manages its own scroll and the header stays fixed. Use the normal scrollable body otherwise.
- Sheets that intercept close (unsaved work, multi-step flows) pass `onCloseRequest`; the host calls it for close button, scrim, back/escape, or drag, and waits for `dismissRequested` before running the exit animation. `onDismissRequest` runs after the exit animation. Do not add a sheet-specific host for this.
- Sheet bottom actions use `GainfulSheetFooter`: one action fills the footer width; with two actions the secondary keeps `SheetFooterSecondaryWidth` (96dp) and the primary fills the remaining width; both stack when the footer is narrow or the font scale is large. Use its supporting-content slot for notes or progress instead of hand-rolling footer button rows.
- True dialogs (confirmations, CSV guide/leave) use `GainfulDialog`/`ConfirmDialog`, not a sheet.
- CSV import uses the general `GainfulAdaptiveSheet` with header progress, a footer action bar, and entry/preview/result content states. The old expandable and centered sheet hosts are removed.

## Gotchas

- **NEVER use `java.time.*` in commonMain** — use `kotlin.time.Instant`/`Clock` + `kotlinx.datetime.toLocalDateTime()` + `kotlinx.datetime.TimeZone` instead. Add `libs.kotlinx.datetime` dependency if needed.
- **Time zone and date formatting** — use `LocalTimeZone.current`; observe changes through `TimeZoneMonitor`. Keep pure formatting in `core/common`, localized helpers in `core/ui`, and relative-time labels in `core/timeago`; do not rebuild date strings in feature code.
- **kotlinx-datetime 0.9.x** — get zones through `TimeZoneContext.System.currentTimeZone()` / `TimeZoneContext.System.get(id)`; pass `TransitionHandler.USE_OFFSET_BEFORE` to `LocalDateTime.toInstant` to keep the previous lenient DST behavior.
- `local.properties` is gitignored — SDK path must be set per machine.
- Configuration cache is enabled — Gradle will re-run if scripts change.
- Room schemas are checked in under `core/database/schemas/` for migration tracking.
- `initKoin()` runs in platform entry points (`MainActivity`, Android widget entry points, desktop `main`, iOS `MainViewController`), not `App.kt` — don't add another call there.

## Server

Ktor backend server. See [`server/README.md`](server/README.md) for API endpoints, security architecture, project structure, environment, deployment, and migration details. The stable client/server contract is in [`docs/api-contract.md`](docs/api-contract.md).

- Schema changes: update the Exposed tables, run `./gradlew :server:app:generateMigrations`, review the generated SQL, and apply it with Flyway; the app does not create or alter schema at startup.

### Exposed 1.x notes
- Package: `org.jetbrains.exposed.v1.core` / `org.jetbrains.exposed.v1.jdbc`
- Time columns: Exposed `datetime` (`kotlinx.datetime.LocalDateTime`) with `CurrentDateTime` defaults; convert to/from `kotlin.time.Instant` at database boundaries
- UUID columns: `kotlin.uuid.Uuid` (not `java.util.UUID`)
- `eq`/`and`/`or`/`neq` are member functions of `SqlExpressionBuilder` — import from `org.jetbrains.exposed.v1.core.eq` etc.
- `Clock.System` is in `kotlin.time.Clock` (not `kotlinx.datetime.Clock` in 0.8.0)
