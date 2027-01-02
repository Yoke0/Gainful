# Changelog

All notable changes to the Gainful application are documented in this file. Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [1.4.3] - 2027-01-02

### Added

#### Web Client
- Added the wasmJs web client under `web/app` with Room OPFS, DataStore, Ktor cookie authentication, and a server-side market proxy
- Added same-origin web auth cookies, public origin, and trusted proxy configuration; browser sessions commit cookies only after an account switch is confirmed
- Hardened WebSocket auth, logout, market proxy timeouts, and browser runtime checks
- Reported structured browser and OS device info with two-line session rows; web clients now resolve snackbar copy in the current language when events fire

#### Admin Console
- Added an internal admin console restricted to allowlisted, email-verified admins reusing existing web sessions
- Added admin APIs for overview, users, sessions, transactions, email outbox, audit logs, and system status, plus same-origin static admin pages
- Added the admin audit log table, migration, and query indexes; audited admin login/logout, user detail views, and session revocations with required reasons
- Served embedded admin assets with a strict CSP and no-store headers, and updated OpenAPI, the server README, and web docs

### Improvements

- Persisted the quote refresh countdown in account settings so it resumes from the last refresh time after restart; removed the manual refresh action from the holdings page

### Build & Release
- Allowed tag releases to publish unsigned macOS/Windows packages when signing secrets are missing while keeping signing and verification when they are configured
- Triggered production server deployment from `v*` tag pushes and kept `workflow_dispatch` for manual emergency deployments
- Added version metadata to server images: validate release tags, publish versioned and commit-addressed images, pass OCI version/revision/source labels, label manual builds as snapshots, and deploy by image digest
- Applied Gradle best-practice fixes: lazy-load local properties, resolve desktop packaging providers at execution time, add toolchains/attributes/repository filtering, and remove redundant repository and task dependency wiring
- Cleaned up compiler warnings in account UI and push protocol tests
- Increase Android versionCode to 16 and app version to 1.4.3
- Increase iOS MARKETING_VERSION to 1.4.3 and CURRENT_PROJECT_VERSION to 16

## [1.4.2] - 2026-12-30

### Added

#### Accounts & Authentication
- Added a confirmation flow after registration when guest transactions exist, copying guest transactions into the new empty account with a fresh outbox while keeping guest data on the device
- Added real-time field validation and inline errors across login, registration, forgot password, change password, change email, and verify email forms; six-digit OTPs auto-submit with duplicate-submit guards; usernames are restricted to ASCII characters
- Added server-side avatar history retention, listing, and restore APIs, plus server-side image normalization and file metadata on avatar uploads; added an adaptive avatar history sheet in the client for switching to recent avatars
- Unified session lifecycle and login entry for login, registration, sign-out, and password reset; added add-account mode and current-account guards

#### Sync
- Added reliable WebSocket sync push with a transactional outbox, heartbeats, multi-instance session revocation delivery, persistent sync status UI, and local retries
- Broadcast profile changes over sync push so other devices refresh avatars and nicknames

#### Desktop
- Added desktop release packaging and single-instance support with macOS/Windows/Linux installers, signing and notarization configuration, Linux desktop menu localization, and SVG icon generation
- Moved desktop Room and DataStore files to the user application-data directory and migrated legacy temporary-directory data on first launch; added a single-instance lock that activates the existing window
- Added Windows installer install-directory selection, same-version maintenance prompts, localized Start menu/desktop shortcuts, and safe uninstall; fixed Windows 10/11 window corners, title-bar dragging, double-click maximize, and maximize bounds
- Updated the desktop title bar to 44dp with a brand header and 46×32 vector window controls; kept native macOS traffic lights and system window radius

#### Shared UI
- Unified snackbars with tone-aware icons and action/dismiss buttons; transient operation failures now use structured Failure payloads and localized messages, sheets provide local feedback slots, and watchlist search supports retry
- Added an immersive edge-to-edge mobile allocation fullscreen view with a hidden status bar while keeping the desktop panel within the content max width; removed the weight list and added an exit-fullscreen icon

### Improvements

- Batched stock quote refreshes by deduplicating bought, sold, and followed symbols into one request universe, decoupling price and trend updates, and sharing a single-flight quote coordinator while preserving cached snapshots
- Moved desktop image-picker and CSV import/export dialogs to the Swing main dispatcher to avoid blocking the UI and running coroutines twice
- Centralized desktop OS detection in `DesktopOs`; fixed Linux deb desktop entry lookup and added localized Name/Comment entries
- Fixed desktop keyboard focus restoration, hover tooltips, and drag cursor feedback so inactive tooltips dismiss and focus is not taken from inputs
- Reorganized design system packages: flattened components under `designsystem.components`, split icon buttons, chips, overlay width, and shared sheet content into focused files, and moved platform, haptics, and transitions into dedicated packages

### Fixed

- Repaired avatar capture and cropping with account-scoped cache authorization, hardened iOS camera permissions, local avatar persistence under `cache/accounts` with local-file precedence, retake/confirm for camera crops, and a single confirm action for gallery crops
- Fixed the local avatar cache not refreshing when the avatar URL changes
- Fixed WebSocket event URL construction so sync push connections establish
- Fixed the server image pulling legacy `javax.mail` classes and a second `logback.xml` from an unused Ktor OpenAPI dependency, restoring Jakarta Mail delivery and INFO logging

### Build & Release

- Move desktop packaging configuration into the `gainful.desktop.application` convention plugin; `desktopApp/build.gradle.kts` now only applies the plugin
- Group desktop packaging helpers under the `com.yoke.gainful.desktop` package; keep the plugin entry point at the convention root
- Keep icon tooling dependencies under `scripts/icons/`; single-file scripts remain in the `scripts/` root
- Fix monochrome overlaying the full icon and vector conversion failing for 108 viewBox SVGs
- Replace the icon generator with `scripts/icons/generate-app-icons.py`, generating iOS, desktop, Android, and Compose icons from one SVG
- Add a stable Windows upgrade UUID, app icon, Start menu/desktop shortcuts, publisher, and copyright metadata
- Windows 1.4.1 and earlier did not include an upgrade UUID; the first upgrade may require manually uninstalling the old package
- Add localized macOS display names, the finance category, the macOS 13 minimum, signing, and notarization configuration
- Add Linux icons, application menu entry, package name, category, maintainer, and localized `.desktop` names
- Add desktop signing verification, architecture-specific artifact names, SHA-256 checksums, and GitHub Release publishing
- Add automated server deployment with a production Compose stack and Caddy configuration; GitHub Actions builds and publishes the server image and deploys it on a self-hosted runner
- Switch the server image to a dedicated GHCR package and disable default image attestations
- Add actionlint checks for all GitHub Actions workflows to CI and unsigned release validation when a pull request changes the release workflow
- Increase Android versionCode to 15 and app version to 1.4.2
- Increase iOS MARKETING_VERSION to 1.4.2 and CURRENT_PROJECT_VERSION to 15

## [1.4.1] - 2026-12-27

### Added

#### Desktop
- Added app-drawn title bars for Windows and Linux, with the brand and sidebar header on the left, window controls on the right, drag and double-click maximize support, and system window-control icons where available
- Kept the macOS immersive content panel and matched the Windows/Linux top bar height; title-bar double-click maximize is limited to the sidebar strip

#### Legal
- Added built-in Chinese and English Terms of Service and Privacy Policy pages with document version, last-updated date, effective date, and version history
- Registration terms/privacy links and the Settings → About entries now open in-app

#### Shared UI
- Added tooltip support for icon-only controls and metric definitions, including a rich historical P&L tooltip with a calculation rules action
- Added a shared interaction feedback system with consistent hover/pressed states and a keyboard-only focus ring, replacing Material 3 Ripple and manual interaction state

### Improvements

- Refined the desktop sidebar with a brand header, separate collapse/expand icons, an account row above Settings, and resizable 180–320dp width with a boundary resize cursor
- Moved account switching into an adaptive sheet from Profile and made the current account non-selectable; local account removal now uses a confirmation dialog instead of asking for the target account's password
- Sheets now choose between a bottom sheet and a 400dp end-anchored modal side sheet using the official window width classes; unified sheet footers and removed the centered and expandable sheet hosts
- Migrated CSV import to the general adaptive sheet with host-managed scrolling and pinned footer actions; import guides and leave confirmations use standard dialogs
- Kept watchlist search results in the keyboard focus loop and restored focus after clearing; removed long-press delete and press scale from transaction cards

### Fixed

- Devices without a camera now open the gallery picker directly instead of showing the avatar source sheet
- Fixed full-bleed list row focus rings being clipped by rounded corners or scroll containers by using inset rounded focus rings
- Restored accessibility labels for password visibility and back navigation
- Fixed the dashboard view-all row alignment with card content

### Build & Dependencies

- Increased Android versionCode to 14 and app version to 1.4.1
- Increased iOS MARKETING_VERSION to 1.4.1 and CURRENT_PROJECT_VERSION to 14

## [1.4.0] - 2026-12-26

### Added

#### Accounts & Authentication
- Added email registration and verification, with login by username or email; registration checks email/username conflicts before submitting and offers conflict recovery
- Added forgot password, change password, dual-OTP email change, current-email verification, and account security pages; changing password, resetting password, or changing email signs out other sessions
- Redesigned login and registration screens with swipeable recent accounts (up to 8), cached avatars, field-level errors, loading states, and generic conflict handling
- Added profile page with inline nickname editing, gallery/camera avatar picker, gesture crop and upload, registration date, session list, and sign out; new accounts default their nickname to the username
- Sessions report structured device metadata (platform, model, OS version, app version, installation ID), and the device list shows platform, model, OS version, a current-device badge, last sign-in and last active times, with revocation for other sessions
- Added multi-account local data isolation: transactions, sync queue, P&L cache, settings, watchlist, sync cursors, and import summaries are stored per account; the app can be used locally without signing in
- Added local account switching and management; switching keeps each account's data, signing out deletes the current account's local business data while keeping its account entry, and removing an account requires the password
- Added a client session state machine for startup restoration, session expiry, sign out, account switching, keep/clear prompts for unowned local data, and sync lifecycle

#### Sync
- Transaction sync now uses server-issued `(updatedAt, id)` cursors, soft-delete tombstones, and per-account cursors; transactions use client-generated UUIDs with idempotent creates and server-authoritative `updatedAt`
- Added an atomic local outbox, per-transaction serialized writes, bounded retries, and a one-time local transaction migration with backup, confirmation, verification, and recovery
- Transaction sync is now foreground-aware: foreground, screen entry, and 5-minute fallback triggers, 30-second freshness checks, paused background polling, and exponential backoff on pull failures
- Added watchlist server sync with versioned optimistic concurrency, a 100-item limit, three-way merge, and follow times
- Sync errors, invalid cursors, and migration decisions now surface retry/confirm/cancel actions in the UI, plus a sync-error snackbar

#### Server & Security
- Unified API error responses as `code`/`message`/`requestId`, with `X-Request-Id` generated per request and carried through logs
- Added rate limits for registration, refresh, and general API calls; persistent login-failure lockout; JSON and avatar request-body limits; and in-process serialization of concurrent logins from the same IP
- Production startup now requires an explicit `JWT_SECRET`, and `APP_ENV` defaults to production; Swagger/OpenAPI are disabled in production; CORS denies by default with explicit allowlists and trusted-proxy configuration; added `/health`
- Added refresh-token rotation with reuse detection, absolute session expiry, and last-active tracking; password policy of 8–128 characters, 600,000 PBKDF2 iterations, anti-enumeration login, username/email normalization, and avatar MIME/magic-byte validation
- Added Flyway V1–V12 versioned migrations and removed startup schema mutation; added branded verification emails (SMTP outbox) and production email configuration validation
- Unified the client `Failure` model and shared error copy, with request timeouts, idempotent GET retries, 429 `Retry-After` handling, and a single refresh for concurrent 401s

#### Desktop
- Added a collapsible immersive sidebar; macOS keeps native traffic lights while extending content to the window top, and Windows/Linux keep native title bars
- Persisted window size, position, and floating/maximized/fullscreen placement; macOS title-bar double-click toggles maximize/restore
- Replaced file pickers with native AWT `FileDialog`, unified CSV import/export/template results and failure feedback, and declared macOS Chinese/English localizations
- Desktop session device label and User-Agent now use the account name, falling back to `Desktop` when it cannot be encoded safely

#### Shared UI
- Added `GainfulAdaptiveSheet`/`GainfulCenteredSheet`: bottom sheet below 840dp and centered dialog above it; expandable workspaces use a large centered dialog on wide windows
- Added shared `GainfulDropdownMenu`; holdings sorting and stock minute-period menus now use it
- Reworked snackbar visuals with tone icons, action/dismiss buttons, and consistent avoidance of bottom bars, IME, wide layouts, and side navigation
- Unified page, form, auth, and overlay widths: page 960dp, form 560dp, auth 420dp, overlay 640dp; top bar and content center independently
- Unified dashboard P&L grids to a 3/4-column rule, changed the expanded month grid to 4 columns, and made the expanded allocation panel follow content width
- Added the `core/timeago` relative-time module and used relative labels for login-device times
- Kept the Android gesture bar dark under system light mode

### UX Improvements

- Splash now restores the session only and no longer waits for quote/K-line warmup; the dashboard refreshes quotes after first content and warms K-lines, with concurrent refreshes serialized
- Holdings total-assets card now shows holding P&L; transaction forms and CSV import share the server's transaction validation rules
- Profile refresh now has a 5-minute freshness window, refreshes on page entry when stale, and retries after failures; avatar, nickname, and profile-refresh writes are serialized
- Removed the follow-time badge from watchlist rows while keeping follow-time data and the unfollow confirmation timestamp
- Desktop now uses a compact top bar with the title aligned to the native title-bar area and unified content/overlay widths
- Added localized copy, loading/error states, retries, and accessibility semantics across login, registration, profile, device list, and sync flows

### Fixed

- Fixed unowned local data being silently cleared on first sign-in by offering keep-and-sign-in, clear-and-sign-in, and cancel
- Fixed the sign-out sheet being dismissible while in progress, concurrent writes leaving orphaned or unqueued rows, and stale refreshes writing back under the wrong account
- Fixed transaction sync cursors being cleared by startup migration, which caused a full pull on every cold start
- Fixed returning to protected pages after session expiry and stale refresh tokens being reused with a new account
- Fixed redundant profile refreshes, profile width constraints, and session load/revocation races
- Fixed the light contrast scrim behind the Android gesture bar in system light mode
- Fixed desktop file dialogs blocking the UI and system dialogs not following app localization
- Replaced deprecated `BackHandler` calls and fixed unused-return warnings introduced by Kotlin 2.5

### Upgrade & Deployment

- Run Flyway migrations V1–V12 as described in `server/README.md`; databases without Flyway history are baselined at V1 before later migrations apply
- Production must set `JWT_SECRET` and email delivery settings (`EMAIL_FROM`, SMTP, and related values), and configure `CORS_ALLOWED_ORIGINS` and `TRUSTED_PROXIES` as needed; use `/health` for health checks
- Email login and early registration conflict detection require a server-first upgrade
- Server transaction validation is stricter; audit existing data as described in `server/README.md` before deploying
- The client database upgrades to Room v10; legacy local transactions prompt for a one-time migration on the next sync

### Build & Dependencies

- Increased Android versionCode to 13 and app version to 1.4.0
- Increased iOS MARKETING_VERSION to 1.4.0 and CURRENT_PROJECT_VERSION to 13
- Upgraded Gradle to 9.9.4, Kotlin to 2.5.0, KSP to 2.3.16, JVM toolchain to 17, and kotlinx-datetime to 0.9.1
- Updated AndroidX, Coil, Exposed, H2, Jakarta Mail, Ktor, Logback, SnakeYAML, SQLite JDBC, and other dependencies
- Added Flyway migration and build configuration; Flyway is used only for migrations and is not bundled in the server runtime
- Updated project docs and READMEs, adding architecture, development, UI component, account data, and security references

## [1.3.5] - 2026-12-21

### Added

#### Transactions
- Replaced the page-level transaction search with a filter sheet for type, time range (including custom date ranges), and stock, with removable active-filter chips, a filter-button badge, and a zero-result empty state
- The summary card and monthly groups now follow the filtered results, with gain/loss colors for monthly net inflow/outflow and the summary net amount
- Aligned the transaction detail sheet with the holding detail layout: kicker/name/code header, amount hero with a type pill, responsive metric grid, and pinned footer; removed the fabricated dividend status and redundant cash-dividend copy

#### Holdings
- Added a Daily K candlestick tab to stock detail that shares the daily data with the Daily tab and does not refetch when switching
- Regrouped quote metrics into trading and valuation sections and added EastMoney f162 dynamic P/E, volume units, and an industry badge
- Added holding days and break-even/safety-cushion insights to the position card; compacted trade rows with expandable details and P&L percentages, and renamed dividends to Dividend credited
- Extracted range stats and MA/close legends into shared chart components, keeping the chart header height stable while loading and switching chart types
- Kept cached K-lines visible during refresh and delayed the first-load placeholder indicator by 200ms to avoid tab-switch flashes

#### Shared UI
- Unified the date, time, and date-time pickers as `*PickerSheet` and extracted shared sheet, calendar, and control components; added an inclusive date-range picker with quick presets, month/year navigation, and range-band rendering
- The transaction filter uses the date-range picker, preserves future dates, and removes the old invalid-range path
- Added IME next/done actions to text fields, with focus chains and submission for login, registration, add-transaction, and search inputs
- Wide layouts keep `NavigationRail` visible on secondary destinations; all pages use a 960dp content width, `pageBottomPadding()` handles the bottom spacing, and `platformImePadding()` is available for IME pages
- Added `TimeZoneMonitor` to observe system time-zone changes; UI dates, pickers, and display text follow the device zone through `LocalTimeZone`, with centralized formatting and localized display helpers

#### Settings
- Reworked the CSV import entry, preview, result, and guide flow: importable and skipped rows are grouped, problem rows are collapsed by default, and only importable rows can be removed with undo
- Added dedicated error cards for missing columns, invalid files, and failed reads of existing history, plus an in-sheet CSV guide; full-screen preview/result keeps a top grab handle
- Preserved the parsed CSV column map so invalid-row fallbacks stay correct when columns are reordered
- Removed filter chips and bulk removal from import preview

#### Watchlist
- Watchlist search now shows all results in a scrollable panel instead of truncating them, with top/bottom scroll fades, an empty state, disabled followed rows, and a scroll reset for new queries

### UX Improvements

- Quote, price, and chart-stat rows wrap safely on narrow screens, so four-digit prices no longer clip at 320dp
- Centered bottom sheets apply horizontal safe insets only when they fill the window width; panel input is blocked during the exit animation
- Picker sheets size to content with a pinned footer, highlight overlapping quick presets correctly, and improve date-range accessibility semantics

### Fixed

- Fixed the dashboard P&L overview not refreshing after adding or deleting transactions: the P&L cache is no longer cleared; it is recomputed from current transactions and `pnl_cache` is replaced atomically (cleared when empty)
- Formatted investment weights with two decimal places everywhere
- Aligned stock-detail daily-chart trade/dividend markers with close points and removed the vertical connector line

### Build & Dependencies

- Increased Android versionCode to 12 and app version to 1.3.5
- Increased iOS MARKETING_VERSION to 1.3.5 and CURRENT_PROJECT_VERSION to 12

## [1.3.4] - 2026-12-17

### Added

#### Holdings
- Stock detail is now cache-first: cached quotes and daily/weekly/monthly/minute K-lines render immediately, then refresh incrementally in the background, keeping cached data on network failure
- K-lines are cached per asset, adjustment type, and period; raw-price bars refresh incrementally after the initial available history fetch, and weekly/monthly bars refresh from calendar-period starts with atomic overlap replacement
- Quote snapshot writes are ordered by request start time and preserve existing intraday trends so slower requests cannot overwrite newer data
- Added the Room v7 → v8 migration, preserving existing daily QFQ bars and falling back to QFQ data until raw bars are available
- Unified stock detail candlestick charts with the daily chart: fixed candle widths, horizontal pan only, left-aligned short histories, and shared grid, date-span, progress-rail, and tooltip components
- Tooltips now sit near the selected point while avoiding plotted points and safe screen bounds, and moving-average legend values moved into the chart card

#### Shared UI
- Extracted the shared `StockRow` component; dashboard, holdings, and watchlist now share one name/price and code/change grid with inset dividers and auto-sized values
- The dashboard holding P&L sparkline now covers the last three months instead of 22 trading days

#### Design System
- `GainfulTheme` now provides a complete Material 3 color scheme, typography, and shape tokens; design-system components, date/time pickers, charts, and feature screens use `MaterialTheme` roles
- Added a bilingual design-system reference at `docs/design-system.html` and synced the README and AGENTS theme and styling guidance

### UX Improvements

- Holding detail sheet: long names wrap, quotes wrap and the metrics grid drops to two columns on narrow screens or large fonts, and notes align with consistent section spacing
- Dashboard cards: unified radius, padding, and section spacing; adaptive metric stacking; larger P&L tabs, paging, and calendar typography; fixed footer wrapping and P&L truncation at large font scales

### Performance

- Compose hot paths: deferred animation reads to the layout/draw phases, added lazy keys/contentTypes, and cached text measurements and chart resources
- `AutoSizeText` now uses built-in `TextAutoSize`, removing per-cell `BoxWithConstraints` and binary-search measurement
- Allocation shared-element transitions, K-line chart sizing and panning, `ExpandableSheet` content height, and dashboard row heights now compute in layout/draw phases to cut recomposition and layout overhead
- Moved `initKoin` to platform entry points, pushed the settings minute ticker into leaf composables, and read watchlist highlights and summary-card decorations in the draw phase

### Fixed

- Fixed quote and K-line cache races so canceled or failed refreshes no longer overwrite the current period and slower quote requests cannot overwrite newer snapshots
- Fixed weekly/monthly K-line dates drifting on unfinished periods

### Build & Dependencies

- Added macOS DMG, Windows MSI, and Linux DEB desktop packaging to the release workflow
- CI now installs `libasound2t64` on newer Ubuntu runners
- Increased Android versionCode to 11 and app version to 1.3.4
- Increased iOS MARKETING_VERSION to 1.3.4 and CURRENT_PROJECT_VERSION to 11

## [1.3.3] - 2026-12-11

### Added

#### Dashboard
- Redesigned the dashboard with total assets, today's P&L, and historical P&L summary cards alongside the holdings trend and holdings overview sections, using one responsive card layout for compact and expanded widths
- Redesigned the P&L overview with day/week/month/year tabs, previous/next period navigation, and swipe paging; the date grid keeps a fixed height with drag damping at the boundaries
- Added a P&L detail sheet with current period P&L, total P&L, fees, gains, and dividends, broken down by stock and date range, with explicit placeholders for non-trading days and missing quotes
- Added an empty state that links straight to adding the first transaction, plus a refresh-quotes action in the top bar

#### Holdings
- Redesigned the holdings overview with total market value, holding count, today's P&L, and cumulative P&L, open and closed-position groups, and sorting by quantity, market value, today's P&L, or change
- Added a holding detail sheet and a per-trade P&L chart that prices each trade against the current quote including fees, newest first with year separators
- Redesigned the allocation treemap and added a fullscreen view with a shared-element transition between card and fullscreen, hiding background content from accessibility while open
- Redesigned stock detail with a price hero card, a daily close chart (trade and dividend markers, pan, pinch or wheel zoom, visible-range stats), quote data card, position card, and trades card
- Trades can be filtered by all/buy/sell/dividend and show price versus execution, fees, and amount

#### Settings
- Redesigned CSV import as an expandable sheet with a pick, validate, and done flow, header alias detection, template download, and format guidance
- Preview filters rows by valid, duplicate, and invalid status, supports bulk removal with undo, and explains each failure reason
- Added recent import history: settings shows the last import time and count, the done step can open transactions or import another file, and leaving mid-flow asks for confirmation

#### Design System
- Added `GainfulExpandableSheet`, `GainfulFilterChip`, and `GainfulSectionHeading`; transactions, add-transaction, and import now share these components
- The navigation graph now hosts shared-element transitions, and fullscreen overlays hide background content and intercept focus and keys

### Fixed

- Fixed the last holdings section sitting against the bottom bar inside its fade
- Hardened stock detail chart state so stale period, refresh, and retry results are discarded instead of overwriting the current period
- Fixed the P&L overview committing swipes while switching periods or loading; day/week paging is bounded by the first transaction month and the current month, month paging by the first transaction year and the current year, and the year view no longer pages
- Fixed vertical drags on the K-line chart being treated as horizontal scrolling, and tooltips now flip at viewport edges
- Fixed the Android CSV picker using the URI's last path segment instead of the real file name

### Refactored

- Unified P&L semantics: dividends are display-only and excluded from daily and period P&L, realized gains from closed positions count toward historical P&L, and the stock calculation rules were updated
- Extracted the shared filter chips and section headings and removed the duplicated implementations from the transactions and add-transaction screens
- Removed over 168,000 lines of accidental self project references from the Xcode project

### Build & Dependencies

- Added the `compose-uiBackhandler` dependency for back handling in the fullscreen allocation overlay
- Increased Android versionCode to 10 and app version to 1.3.3
- Increased iOS MARKETING_VERSION to 1.3.3 and CURRENT_PROJECT_VERSION to 10

## [1.3.2] - 2026-12-08

### Added

#### Transactions
- Redesigned the transactions page with search, type filters, trade summary, sticky month headers, and compact cards, plus transaction detail and delete actions
- Redesigned the add-transaction flow with a compact buy/sell/dividend switch, a unified asset picker sheet, automatic fees and amount summary, and added validation and accessibility labels
- Added the shared `GainfulBottomSheet`; transaction details and dashboard P&L details now use the unified sheet with content/full height, system insets, and swipe-to-dismiss

#### Settings
- Unified the settings page with consistent rows and typography across the account card, trading hours, preferences, data, and about sections
- Added gain/loss color and quote refresh interval options; export now has confirmation and result sheets and shows the record count, last export time, and cloud sync time
- Added a logout confirmation that clearly states local transactions and pending sync records will be cleared

#### Date & Time
- Added a shared `PickerSheet` shell used by date+time, date-only, and time-only modes
- The calendar supports vertical drag to switch months at a fixed height; the time wheel supports snap scrolling, selection haptics, and quick presets

#### Navigation
- Redrew the five navigation icons, unified bottom bar/rail switch motion, and added press feedback
- Reordered the tabs to Dashboard / Holdings / Watchlist / Transactions / Settings and renamed "Records" to "Transactions"

### Fixed

- Fixed focused inputs being covered by the keyboard: Android now uses `adjustResize`, and the login and registration screens scroll the full field into view based on IME insets
- Fixed the transactions month header summary not being right-aligned, with wrapping on narrow screens or large font sizes
- Fixed the navigation pill sliding in the wrong direction in RTL, spring velocity resetting on rapid switches, and enter delays ignoring the system animation scale

### Refactored

- Removed the "show holdings" filter from the watchlist; all followed stocks are shown with the in-row holdings badge preserved
- Unified the bottom sheet implementation; transaction details and P&L details no longer use Material3 `ModalBottomSheet`
- Removed the custom `createDmg` task on desktop and standardized on jpackage's `packageDmg`
- Synced the README, AGENTS, and stock calculation docs with the current architecture

### Build & Dependencies

- Increased Android versionCode to 9 and app version to 1.3.2
- Increased iOS MARKETING_VERSION to 1.3.2 and CURRENT_PROJECT_VERSION to 9

## [1.3.1] - 2026-12-03

### Added

#### Watchlist
- Added haptic feedback when the drag slot changes during reordering
- Polished list interaction and edge covers: the page stays fixed while rows scroll, gold arc covers mask hidden rows, and auto-scroll only triggers inside an 84dp edge band
- The list card now shrinks to its last row when the list is shorter than the viewport, with the footnote following the list

### Fixed

- Line chart trend lines and grid/baseline hairlines are now density-independent dp values clamped to at least one physical pixel, fixing overly thin strokes on low-density displays
- Fixed missing zero-padding for months in the yearly P&L label
- Clipped watchlist row sparklines so the zero baseline cannot bleed into neighbouring rows

### Refactored

- Unified state-based input components and fixed their reset behavior

### Build & Dependencies

- Upgraded the Kotlin Multiplatform stack: Kotlin 2.4.21, AGP 9.5.3, Compose Multiplatform 1.13, Ktor 3.6.2, Room 2.8.5, Exposed 1.6.1
- Bounded avatar upload reads by the size limit and release multipart parts reliably
- Namespaced desktop KSafe storage and defaulted macOS to the software key vault
- Added desktop storage and avatar upload regression tests
- Increased Android versionCode to 8 and app version to 1.3.1
- Increased iOS MARKETING_VERSION to 1.3.1 and CURRENT_PROJECT_VERSION to 8

## [1.3.0] - 2026-12-01

### Added

#### Watchlist
- Added a watchlist page with stock search, watch actions, holdings filtering, and quote update time
- Added drag-and-drop reordering in edit mode, with a confirmation dialog before unfollowing a stock
- Persisted watchlist order in local DataStore; entries can be displayed offline while quotes refresh in the background

#### UI
- Added a watchlist destination to the bottom navigation with a star icon
- Extracted a shared Sparkline component for holdings cards and watchlist rows

### Fixed

- Fixed neighbour row jitter after dropping a drag, stale item selection on repeated drags from the same slot, and incorrect auto-scroll target updates
- Prevented stale quote emissions from overwriting a newer order and restored reliable state when ordering or removal fails
- Prevented watchlist reordering from accidentally removing newly added entries or restoring removed entries
- Made local watchlist membership and order visible without waiting for quote network requests

### Build & Dependencies

- Increased Android versionCode to 7 and app version to 1.3.0
- Increased iOS MARKETING_VERSION to 1.3.0 and CURRENT_PROJECT_VERSION to 7

## [1.2.1] - 2026-07-26

### Added

#### UI
- Improved holdings detail and P&L overview labels

#### Network
- Added platform-specific User-Agent to public HTTP client

#### Server
- Changed transaction time fields from String to Long (epoch millis)
- Changed tradeDate from date to datetime

### Fixed

- Execute database migration statements and fix tradeDate ISO format
- Handle startup API failures gracefully
- Upgrade upload-artifact to v5 for Node.js 24 compatibility
- Fix heredoc syntax in release workflow

### Refactored

- Server uses Long epoch millis for transaction time storage

### Build & Dependencies

- Added macOS DMG build task with Applications symlink
- Added update-docs skill for documentation updates

### Documentation

- Updated README and AGENTS documentation
- Added transaction time fields format documentation
- Added platform-specific User-Agent documentation

## [1.2.0] - 2026-07-21

### Added

#### UI
- Added tablet/large-screen navigation rail support

#### Server
- Added Ktor backend server with auth, transactions, and user management
- Optimized swagger spec and improved logging configuration

#### Auth
- Implemented access token + refresh token with KSafe encryption

#### Sync
- Added server sync with sync queue and login expiration handling

#### Account
- Added user authentication and account management

#### DataStore
- Migrated to Proto DataStore with Wire protobuf

#### Dashboard
- Added tab switch animation and pre-transaction date styling
- Optimized PnL overview navigation and detail clicks

#### Common
- Extracted server base URL to BuildConfig from local.properties

### Fixed

- Simplified token refresh and removed unused session expiresAt

### Refactored

- Simplified server session architecture with session ID as refresh token jti
- Moved stock price polling into dashboard with sync countdown
- Rewrote transaction sync with pull-first-then-push and DataStore timestamp
- Extracted api:contract module and restructured network layer

### Build & Dependencies

- Added GitHub Actions release workflow and simplified build script
- Added Docker containerization and Shadow fat JAR build

### Documentation

- Added server documentation and updated project structure

## [1.1.0] - 2026-07-12

### Added

#### UI
- Added KLineChart composable for candlestick visualization with MA lines, volume bars, crosshair, and tooltip
- Added reusable LineChart component, replacing all inline chart implementations
- Overhauled PnL overview section with key metrics grid layout

#### Dashboard
- Optimized chart display using aggregated intraday PnL data

### Fixed

- Fixed formatMinimumFractionDigits precision issue

### Refactored

- Optimized LineChart and HoldingCard for desktop display

### Build & Dependencies

- Upgraded Gradle to 9.6.1 and fixed deprecation warnings

## [1.0.2] - 2026-07-07

### Added

#### Dashboard
- PnL overview card
- Real PnL calculation based on K-line data, replacing simulated data
- Stock detail bottom sheet showing holdings and transaction info
- PnL detail now displayed via ModalBottomSheet

#### Holdings
- Replaced heatmap layout with squarify treemap for better readability

#### Widgets
- Android and iOS app widgets displaying today's P&L
- Optimized Android widget size to 2x2/2x4
- Widget support for immediate refresh and background sync

#### UI
- Replaced all text/emoji icons with vector XML drawables

### Fixed

- Unified bottom padding and screen spacing consistency across pages
- Disabled R8 full mode to fix Glance widget rendering in release builds

### Refactored

- Added PnL cache with compute/query separation

### Build & CI

- Added spotlessCheck to GitHub Actions for code formatting

### Documentation

- Added stock calculation rules documentation
- Updated project documentation

## [1.0.1] - 2026-06-30

Gainful v1.0.1 is the first official release. It is a Kotlin Multiplatform + Compose Multiplatform portfolio management application supporting Android, iOS, and Desktop.

### Added

#### Core Architecture
- Clean Architecture-based modular architecture with core, feature, and shared layers
- Navigation3 navigation framework for shared navigation across platforms
- DataStore user preferences storage module
- Koin dependency injection framework integration
- GitHub Actions CI/CD workflow for unit tests and build verification

#### Dashboard
- Real-time portfolio data display connected to database and network sources
- Daily PnL (Profit and Loss) card for intuitive daily returns visualization

#### Holdings
- Heatmap-style holdings display with compact card design
- Stock detail page with navigation support
- Closed positions list display
- Customizable gain/loss color scheme settings

#### Transactions
- Transaction history page with asset search
- Add transaction screen with quick holdings selection
- Calendar dialog date picker replacing text input
- Trade date field and UUID unique identifiers
- Sorting by trade date and holdings by quantity

#### Settings
- Frequency picker and time picker
- CSV import with duplicate check, delete dialog, and asset enrichment
- Gain/loss color scheme settings

#### UI Components
- TimePicker wheel picker component
- DateTimePicker combining calendar and wheel time picker
- GainfulTopAppBar component
- GainfulDialog component
- Reusable button components (NavButton, PrimaryButton, SecondaryButton, SelectChip, SquareIconButton)
- BottomBar component
- ScreenScaffold component
- Design system module (core/designsystem) for unified UI component management

#### Data Layer
- EastMoney API client for stock data fetching
- Room database with BundledSQLiteDriver for cross-platform support
- Stock price caching and background refresh
- iOS CsvFileUtil native UIKit implementation

#### Internationalization
- Multi-module string localization with Chinese and English support
- App name localized to "盈迹" across all platforms

#### Platform
- Android icon design
- Desktop build configuration
- Android core/common module with built-in android.icu

### Fixed

- Navigation ViewModel leak and TopLevelBackStack removeLast bug
- ViewModel loss during composition rebuild
- DatePicker month navigation crash across year boundary
- CalendarDialog height animation when switching months
- formatDecimal floating point precision error using integer arithmetic
- Transaction sorting and holdings chips sorting
- Holdings sparkline X-axis direction
- iOS RoomDatabaseConstructor issue
- Disabled predictive back gesture on Android
- Disabled global ripple effect (NoOpIndication)

### Refactored

- Reorganized project structure with feature sub-packages and Route abstraction
- Extracted GainfulScaffold to core/designsystem module
- Extracted BottomBar to core/ui module
- Extracted reusable button components to core/ui module
- Unified dialog patterns with GainfulDialog extraction
- Centralized number and date formatting into core/common
- Simplified TransactionCard component
- Redesigned settings page layout
- Refactored navigation to nowinandroid pattern with entry providers

### Build & Dependencies

- Added release build script with R8 minification and ProGuard obfuscation
- Simplified release signing configuration
- Added spotless and ktlint code formatting
- Replaced deprecated androidLibrary block
- Updated GitHub Actions to v7/v5/v6 for Node.js 24 compatibility

### Documentation

- Updated README and AGENTS.md
- Added UI components reference documentation
- Added ViewModel recreation fix writeup for MIUI home launch
- Added Screen Composition rules

## [1.0.0] - Unreleased

Initial version (internal development).
