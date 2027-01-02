# Documentation

This is the index for Gainful's project documentation. The root [README](../README.md) is the
project overview; the documents below go deeper.

## Product and architecture

- [Architecture](architecture.md) — module layout, data flow, tech stack, and platform support.
- [Local account data](local-account-data.md) — multi-account storage ownership, lifecycle, and
  migration.
- [Security](security.md) — security model, documented trade-offs, and known hardening items.
- [Stock calculation rules](stock-calculation-rules.md) — PnL, holdings, fees, and aggregation
  formulas.
- [UI components](ui-components.md) — component index and design-system rules.
- [Design system](design-system.html) — visual reference (English by default, Chinese toggle).

## API and server

- [API contract](api-contract.md) — stable client/server protocol.
- [Sync push](sync-push.md) — WebSocket push protocol, module boundaries, and lifecycle.
- [Server README](../server/README.md) — setup, endpoints, security, deployment, and migrations.

## Development

- [Development guide](development.md) — build, test, and project conventions.
- [Desktop release guide](desktop-release.md) — desktop packaging, signing, and release checks.
- [Web client](web.md) — browser build, required headers, Cookie sessions, and deployment.
- [Agent guide](../AGENTS.md) — repository rules for coding agents.
- [ViewModel recreation fix](bugfix/viewmodel-recreation-fix.md) — MIUI launch bugfix note
  (Chinese).
- [README](../README.md) / [README.en](../README.en.md) — project overview.

## Changelog

- [Chinese changelog](CHANGELOG.md)
- [English changelog](CHANGELOG_EN.md)

## Notes

- `design-system.html` is a standalone HTML document; open it in a browser for the visual
  reference.
- The production admin console lives in [web/admin](../web/admin/) and is served by the server at
  `/admin/`. The original design prototype and planning notes are kept locally under the
  gitignored `.tmp/admin-console/` directory rather than in tracked docs.
