# Sync Push (WebSocket)

Gainful uses REST cursor/version sync as the source of truth. A foreground WebSocket channel
delivers lightweight change hints and heartbeat watermarks. While the socket is connected and
heartbeat-capable, clients do not run a fixed five-minute remote sync: the heartbeat carries
the authoritative transaction cursor and watchlist version. If push is unavailable or the
server does not advertise heartbeats, clients fall back to five-minute polling. Local outbox
retries are always independent of push.

## Modules

```text
api/push/      :api:push       Shared Protobuf/Wire protocol and constants
server/sync/   :server:sync    Connection hub, protocol mapping, WebSocket handler
server/app/    :server:app     Ktor app, JWT/session validation, outbox poller, watermarks
core/network/  PushClient      Ktor WebSocket transport, heartbeat probe, frame decoding
core/sync/     SyncScheduler   Trigger coalescing, fallback polling, local outbox retries
core/sync/     SyncPushService Foreground connection lifecycle, backoff, heartbeat dispatch
core/sync/     SyncMetrics     Trigger, run, trailing, queue and heartbeat counters
core/sync/     SyncStatusService Durable status snapshot for the Settings sync entry
```

`:server:sync` does not depend on `:server:app`, the database, Koin, or Exposed. The app
validates the JWT and session before handing a socket to the sync handler. The app records
transaction/watchlist/profile hints and session revocations inside the owning database
transaction and publishes them through an outbox poller.

## Protocol

- Endpoint: `GET /api/sync/events`
- Subprotocol: `gainful.push.v1`
- Frames: binary `ServerMessage` protobuf, one envelope per frame
- Events:
  - `gainful.transaction.changed.v1`
  - `gainful.watchlist.changed.v1`
  - `gainful.profile.changed.v1`
  - `gainful.session.revoked.v1`
  - `gainful.sync.heartbeat.v1`
  - `gainful.sync.force_resync.v1` (reserved; currently ignored by clients)
- `SyncHeartbeat` carries `transaction_cursor`, `watchlist_version`, and
  `heartbeat_interval_ms`. These are the authoritative REST watermarks, not a second revision
  stream.
- Data events carry `origin_session_id`; the server skips the originating session.
- Profile changes (nickname and avatar) are delivered as hints; clients refresh the profile over
  REST so the avatar cache and account registry stay in sync.
- `session.revoked` is always sent to the target session and closes it with `4401`.
- Events are hints and may be delayed, duplicated, or dropped. Clients reconcile through the
  existing REST endpoints; heartbeat watermarks detect missed hints. Nothing is replayed.
- The protocol version remains `1`; heartbeat is an additive event. Old clients ignore it and
  continue to poll.

## Server lifecycle

- Handshake: JWT at the HTTP upgrade, then `SessionService.findActiveSession`; invalid
  sessions close with `4401`.
- Transactional outbox: `TransactionService`, `WatchlistService`, `UserService`, and
  `AvatarService` insert a hint into `sync_outbox` inside the same database transaction as the
  business change. A rollback leaves no hint; a committed change always has a durable hint.
- Outbox poller: each server instance polls the shared outbox by id and broadcasts hints only
  to its local connections. It starts at the current maximum id; clients force a REST sync on
  connect, so historical hints do not need replay. Old rows are cleaned up after the retention
  window; heartbeat remains the safety net if a hint is missed.
- Heartbeat: the handler sends one immediately after registration and then every 25 seconds.
  The watermark provider reads the latest transaction cursor and watchlist version from the
  database. A slow consumer that cannot accept a heartbeat is closed with `1013`.
- Session revocation: `SessionService` writes a `session_revoked` row to `sync_outbox` in the
  same transaction that marks the session revoked. The local instance still closes its own
  connection immediately; every other instance's poller delivers the event to its local
  connections and closes them with `4401`. Session validation at connect remains the final
  fallback.
- Multi-instance: all instances share the outbox table and watermark queries. No sticky
  session or in-memory cross-instance hub is required for data hints or session revocations.
- Limits: 3 connections per session, 10 per user, bounded outbound queue. A slow consumer is
  closed with `1013`; graceful shutdown uses `1001`.
- Pings every 25 seconds, 10-second timeout, 4 KB maximum frame size.
- `SYNC_PUSH_ENABLED=false` disables the route so clients fall back to polling.
- Session revocation is recorded transactionally with the session update and delivered by the
  shared outbox poller. It does not participate in data watermarks.

## Client lifecycle

- Connect only while authenticated and in the foreground.
- On connect, probe for the first heartbeat for five seconds. If none arrives, treat the
  server as legacy: keep the five-minute fallback polling and do not enable a heartbeat read
  timeout. If a heartbeat arrives later, enable heartbeat mode.
- With heartbeat support, the transport enforces a read timeout derived from the heartbeat
  interval (at least three intervals). A timeout closes the socket and reconnects.
- Reconnect with exponential backoff (1s..60s plus jitter) after network errors, `1001`, and
  `1013`. Backoff resets only after the connection has been stable for about 30 seconds.
  Do not reconnect after `4401`.
- A `404` or unsupported subprotocol marks push unsupported and falls back to polling; retry
  probing after a long cooldown or on foreground.
- On a handshake `401`, force one profile refresh so the existing authenticated HTTP client
  rotates tokens, then retry; session expiry follows the normal `AuthState.Expired` flow.
- `SyncScheduler` is the single production trigger. It gives each domain a single-flight
  worker with trailing requests, debounces push hints, and requests only lagging domains when
  a heartbeat watermark differs from the local cursor/version.
- A `profile.changed` hint forces a profile refresh. Reconnecting also refreshes the profile so
  changes made while the socket was disconnected are picked up.
- While push is connected and heartbeat-capable, no fixed remote polling tick runs. When push
  is disconnected, unsupported, or legacy, a five-minute fallback tick runs.
- Local outbox retries run on an independent timer. Transient failures keep backing off with a
  cap; permanent 4xx failures require manual retry. Returning to the foreground or reconnecting
  resets transient backoff.
- `session.revoked` is ignored unless it targets the current session. Data events whose
  `origin_session_id` matches the current session are ignored.
- `SyncMetrics` records per-domain triggers, coalesced requests, actual runs, trailing runs,
  failures, durations, outbox runs, heartbeat age/watermark comparisons, and push close codes.
- The Settings sync entry shows durable state for the active account: pending and failed
  uploads, watchlist pending state, last successful sync, oldest pending age, heartbeat age,
  and a manual retry action. Pending/failed counts come from the local outbox; last sync times
  come from the account store, so the status survives app restarts.

## Tests

```bash
./gradlew :api:push:allTests
./gradlew :server:sync:test
./gradlew :server:app:test
./gradlew :core:network:allTests
./gradlew :core:sync:allTests
```

The server route integration tests cover two sessions, origin filtering, heartbeat
watermarks, and the `4401` revocation close. The outbox tests cover rollback atomicity,
poller delivery (including session revocation), and watermark reads. The scheduler tests
cover fallback suppression, single-flight/trailing, heartbeat watermarks, watchlist hint
versions, metrics, and independent outbox flushing. The status tests cover durable queue/last
sync aggregation and unauthenticated state.
