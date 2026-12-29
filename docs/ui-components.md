# UI Components

Design-system components live in `core/designsystem`; charts, pickers, and business UI live in
`core/ui`; relative time labels live in `core/timeago`. See
[design-system.html](design-system.html) for the visual reference.

## Design system (`core/designsystem`)

Component files live flat under `components/`, with one file per component family like Material 3
(`Button.kt`, `IconButton.kt`, `Chip.kt`, `Dialog.kt`, `TopAppBar.kt`, `BottomSheet.kt`, and so
on). Supporting concerns live in `interaction/`, `platform/`, `theme/`, and `transition/`.

| Component | File | Description |
|---|---|---|
| `GainfulScaffold` | `components/Scaffold.kt` | Common screen layout container with centered top bar and content max widths |
| `GainfulTheme` | `theme/Theme.kt` | Material 3 dark theme (color scheme, typography, shapes) plus the shared quiet `LocalIndication` fallback |
| `NavIconButton` | `components/IconButton.kt` | Circular icon button with optional plain tooltip |
| `PrimaryButton` / `SecondaryButton` / `GainfulTextButton` | `components/Button.kt` | Filled / outlined / text-only buttons |
| `SelectChip` | `components/Chip.kt` | Selectable chip with icon and label |
| `SquareIconButton` | `components/IconButton.kt` | Square icon button |
| `GainfulDropdownMenu` / `GainfulDropdownMenuItem` | `components/DropdownMenu.kt` | Anchored menu with optional header, compact selectable rows (40dp minimum), gold selected state, and shared interaction feedback |
| `GainfulDialog` / `ConfirmDialog` | `components/Dialog.kt` | Generic / confirmation dialog with the shared 640dp overlay max width |
| `GainfulTopAppBar` / `BackNavigationIcon` | `components/TopAppBar.kt` | Top app bar / back icon |
| `GainfulPlainTooltip` / `GainfulRichTooltip` / `GainfulInfoTooltip` / `GainfulTooltipPlacement` | `components/Tooltip.kt` | Material 3 plain and rich tooltip wrappers; info icon trigger; placement enum |
| `BottomBar` / `BottomBarItem` / `Modifier.pageBottomPadding()` | `components/BottomBar.kt` | Bottom navigation bar, item, and page bottom padding modifier |
| `NavigationRail` / `NavigationRailItem` | `components/NavigationRail.kt` | Large-screen navigation rail |
| `SidebarItem` / `SidebarWidth` / `SidebarCollapsedWidth` / `SidebarMinWidth` / `SidebarMaxWidth` | `components/Sidebar.kt` | Persistent desktop sidebar item and width tokens; expanded width can be dragged between 180dp and 320dp with a resize cursor that persists during the drag, collapsed width is 80dp |
| `GainfulBottomSheet` | `components/BottomSheet.kt` | Unified bottom-sheet shell with safe area, 12dp bottom inset, and `OverlayMaxWidth` (640dp) |
| `OverlayMaxWidth` | `components/Overlay.kt` | Shared maximum width (640dp) for dialogs and bottom sheets |
| `GainfulAdaptiveSheet` / `GainfulSideSheet` | `components/AdaptiveSheet.kt` / `components/SideSheet.kt` | Adaptive sheet host: compact/medium widths use the bottom sheet, expanded and larger widths use the end-anchored 400dp modal side sheet. Supports `contentScrollable = false` for custom scroll bodies and `onCloseRequest` for close interception. |
| `GainfulSheetFooter` | `components/SheetFooter.kt` | Shared sheet bottom action bar: one action fills width; two actions use a fixed `SheetFooterSecondaryWidth` (96dp) secondary plus a filling primary; stacks at narrow widths or large font scale; optional supporting content for notes/progress. |
| `Modifier.platformImePadding()` | `platform/PlatformImePadding.kt` | Bottom IME and platform safe-area spacing for keyboard pages |
| `GainfulFilterChip` | `components/Chip.kt` | Compact pill filter with optional count |
| `GainfulSectionHeading` | `components/SectionHeading.kt` | Section title and divider with optional metadata |
| `GainfulTextField` / `LabeledTextField` / `LabeledPasswordField` | `components/TextField.kt` | State-based and labeled text fields |
| `LoadingDots` / `LoadingSpinner` | `components/Loading.kt` | Loading indicators |
| `DashboardIcon` / `HoldingsIcon` / `WatchlistIcon` / `RecordsIcon` / `SettingsIcon` | `components/NavIcons.kt` | Navigation icons driven by a single progress value |

## Interaction feedback

`GainfulTheme` provides a shared `GainfulIndication` fallback instead of Material 3 Ripple.
Interactive components should use the shared modifiers in
`core/designsystem/src/commonMain/kotlin/com/yoke/gainful/designsystem/interaction/`:

| API | Description |
|---|---|
| `Modifier.gainfulClickable` | Click target with hover 5% / press 10% state layer and a keyboard-only focus ring |
| `Modifier.gainfulListRowClickable` | Full-bleed list row click target with an inset rounded keyboard focus ring; keep at least 6dp content padding |
| `Modifier.gainfulSelectable` | Selectable target with the shared state layer and focus ring |
| `Modifier.gainfulToggleable` | Toggleable target with the shared state layer and focus ring |
| `Modifier.gainfulCombinedClickable` | Click + long-press target with the shared feedback |
| `Modifier.gainfulPressScale` | Optional press scale for navigation icons; apply before clip/background/border |
| `Modifier.gainfulScrimClickable` | Silent click target for scrims and click absorbers; the only supported `indication = null` entry point |
| `Modifier.gainfulPointerCursor` | Semantic desktop pointer cursor for drag handles, active drags, horizontal resizes, hand affordances, and chart crosshairs; no-op on non-desktop targets |
| `GainfulPointerCursorHost` / `GainfulPointerCursorEffect` | Window-root host and effect for cursors that must persist while the pointer leaves the handle; higher-priority `Gesture` entries outrank `Hover` entries, and the host keeps a Default cursor mounted so descendant icons restore when the gesture ends |
| `GainfulInteractionTokens` | Shared state-layer alphas, focus-ring dimensions, scale values, and timing |
| `rememberListIndexHaptic` | Light platform haptic tick for list index changes (`interaction/ListIndexHaptic.kt`) |

Rules:

- Use the shape already used by the component's clip/background for the state layer. Full-bleed
  rows inside clipped or scrollable containers use `gainfulListRowClickable`; its focus ring is
  inset and rounded so rounded corners and scroll viewports do not clip it. Keep at least 6dp
  content padding on those rows.
- Filled buttons pass their content color as `stateLayerColor` so press darkens instead of lightens.
- Press scale is limited to `NAV_PRESS_SCALE` (0.93) for navigation icons. Buttons, chips, cards,
  and rows do not scale.
- Selected, validation, and error states remain component-owned.
- Scrims and click absorbers have no feedback by design.
- Buttons, list rows, navigation items, menus, chips, switches, and tabs keep the native desktop
  arrow cursor. Text fields, sliders, and text links keep Compose's own pointer icons.
- Drag handles use `DragIdle`; active drags publish `DragActive` through
  `GainfulPointerCursorEffect` so the cursor stays active after the pointer leaves the handle.
  Custom sliders use `DragIdle` on hover and `DragActive` while dragging.
  Resize handles use `HorizontalResize`; clear the effect on release, cancellation, and disable.
  Hover-only effects use `GainfulPointerCursorPriority.Hover`; active gestures use the default
  `Gesture` priority so a hover cannot override a drag.
  Drag cursors use system hand cursors (macOS open/closed hand, other platforms Hand/Move); do not
  bundle self-drawn cursor images.
- Do not add raw `pointerHoverIcon` or AWT `Cursor` calls outside the design system.

## Theme and Styling

- `GainfulTheme` provides a complete Material 3 `colorScheme`, `typography`, and `shapes`.
  Screens consume them through `MaterialTheme.*` instead of hardcoding colors, font sizes,
  weights, line heights, or page-level corner radii.
- `Color.kt` uses color-based names: `Midnight950`–`Midnight700` (dark surfaces),
  `CloudWhite`/`SlateGray`, `Green`/`Red` (market), `Gold*`, and the chart palette. Semantic role
  mapping lives in `Theme.kt`.
- Spacing follows a 4/8dp grid: 16dp page margins, 16dp section gaps, 16dp card padding, 12dp
  nested gaps, 8dp inline gaps, and 24dp sheet/dialog padding.
- Exceptions: chart palette and dense chart typography, fixed success color `Green`, market
  gain/loss colors in `LocalGainLossColors`, dense import preview typography, brand icon radius,
  and the Glance widget.

## Tooltips

- `GainfulPlainTooltip` labels icon-only controls with no visible text. It uses the Material 3
  `inverseSurface` container, 4dp corners, 200dp max width, and no action. Keep the anchor's
  `contentDescription`; a tooltip is not an accessibility label.
- `GainfulRichTooltip` explains a metric's scope, formula, or follow-up. It uses
  a slightly lighter `surfaceContainerHigh` container with a neutral 1px border, 12dp corners,
  320dp max width, and stays visible while hovered or focused. Use `GainfulInfoTooltip` when the
  anchor should be an explicit info icon; tapping the icon opens the tooltip in addition to hover,
  focus, and long press.
- Rich tooltip actions use `GainfulTextButton` with `labelLarge`, primary color, and zero horizontal
  content padding so the label aligns with the tooltip body while still getting the shared state
  layer and keyboard focus ring.
- Placement: top-bar actions use `Below`; collapsed sidebar items use `End`; inline metrics default
  to `Above`. Material 3 handles edge flipping.
- Desktop tooltips dismiss when the app window loses focus. On desktop, shared focusable controls
  restore the last keyboard focus when the window regains focus, so a focused tooltip anchor
  restores its tooltip. Hover-only tooltips stay closed while the pointer remains over the anchor
  (the pointer must leave and re-enter). Hover and focus state layers in `GainfulIndication` follow
  the same focus rule; custom hover styles should check
  `LocalWindowInfo.current.isWindowFocused`.
- Do not use tooltips for critical information (fees, deletion consequences, sync conflicts),
  already-labeled controls, chart data that needs pointer tracking, or reorder drag handles. Keep the
  custom chart tooltips and inline/dialog copy for those cases.
- Add new strings to both `values/strings.xml` and `values-en/strings.xml`; reuse existing keys
  where possible.

## Charts and pickers (`core/ui`)

| Component | File | Description |
|---|---|---|
| `DatePickerField` / `DatePickerSheet` | `DatePicker.kt` | Date picker |
| `DateRangePickerField` / `DateRangePickerSheet` | `DateRangePicker.kt` | Date-range picker |
| `TimePickerField` / `TimePickerSheet` | `TimePicker.kt` | Time picker |
| `DateTimePickerField` / `DateTimePickerSheet` | `DateTimePicker.kt` | Date-time picker |
| `PickerSheet` | `PickerSheet.kt` | Shared sheet shell for all three picker modes (internal) |
| `MonthPickerPanel` | `MonthPicker.kt` | Shared month picker panel (internal) |
| `PickerQuickChip` / `PickerNavButton` / `PickerSectionLabel` / `PickerHintDot` | `PickerControls.kt` | Shared picker controls (internal) |
| `WeekdayHeader` / `SwipeMonthHint` | `CalendarComponents.kt` | Shared calendar header and swipe hint (internal) |
| `Sparkline` | `Sparkline.kt` | Compact intraday trend line for holdings and watchlist rows |
| `StockRow` | `StockRow.kt` | Stock item shared by dashboard, holdings, and watchlist |
| `LineChart` | `LineChart.kt` | Reusable line chart with trend lines, baseline, and touch interaction |
| `KLineChart` | `KLineChart.kt` | K-line candlestick chart with MA lines, volume, crosshair, and tooltip |
| `DailyPriceChart` | `DailyPriceChart.kt` | Daily close chart with trade markers, pan/zoom, and range stats |
| `ChartPlaceholder` | `ChartPlaceholder.kt` | Loading/empty placeholder that reserves chart header and plot height |
| `ChartRangeStatsRow` | `ChartRangeStatsRow.kt` | Visible-range change/high/low stats row (internal) |
| `MarketCapTreemap` | `MarketCapTreemap.kt` | Holdings weight treemap (investment weight) |
| `TransactionCard` | `TransactionCard.kt` | Transaction card |
| `TransactionTypeBadge` | `TransactionTypeUi.kt` | Transaction type badge and display helpers |
| `GainfulSnackbar` / `GainfulSnackbarHost` / `GainfulModalSnackbarHost` / `ObserveSnackbarEvents` | `Snackbar.kt` | Tone-aware snackbar, global and modal hosts, and event bridge |
| `GainfulErrorPage` | `ErrorPage.kt` | Error page |
| `AutoSizeText` | `AutoSizeText.kt` | Auto-sizing text with a MaterialTheme style |
| `ProvideGainLossColors` | `GainLossColors.kt` | Gain/loss color context |

## Relative time (`core/timeago`)

| Component | File | Description |
|---|---|---|
| `rememberTimeAgoText` / `rememberTimeAgoLabel` / `formatTimeAgoLabel` | `TimeAgoText.kt` | Social-style relative time with automatic refresh |

## Button naming

Button naming follows Material 3 conventions: `PrimaryButton` (filled), `SecondaryButton`
(outlined), `GainfulTextButton` (text-only), `NavIconButton` (circular icon), `SelectChip`
(toggleable chip), and `SquareIconButton` (square icon).
