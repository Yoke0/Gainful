# Gainful Server

Ktor backend for the Gainful stock tracking app.

## Tech Stack

- Kotlin + Ktor (Netty engine)
- Exposed 1.6.1 (DSL) + PostgreSQL
- Koin (DI), JWT (auth), `kotlin.uuid.Uuid` (IDs)
- H2 for testing, PostgreSQL for production
- Swagger UI at `/swagger` (development only; disabled in production)

## Quick Start

```bash
# Create database
createdb gainful

# Apply database migrations
DB_URL=jdbc:postgresql://localhost:5432/gainful DB_USER="${USER}" DB_PASSWORD="" ./gradlew :server:app:flywayMigrate

# Run server in development
DB_USER="${USER}" APP_ENV=development EMAIL_FROM=no-reply@example.com EMAIL_LOGGING_INCLUDE_BODY=true ./gradlew :server:app:run

# Seed mock data
./server/seed.sh
```

Server starts at `http://localhost:8080`.

## Environment Variables

Operational config lives in `application.conf`, overridable via env vars:

| Variable   | Default                                | Description          |
|------------|----------------------------------------|----------------------|
| `PORT`     | `8080`                                 | Server port          |
| `APP_ENV`  | `production`                           | `development` or `production`; invalid values fail startup |
| `DB_DRIVER` | `org.postgresql.Driver`               | JDBC driver; use `org.h2.Driver` for local H2 |
| `DB_URL`   | `jdbc:postgresql://localhost:5432/gainful` | PostgreSQL URL   |
| `DB_USER`  | `""`                                   | Database user; set explicitly |
| `DB_PASSWORD` | `""`                               | Database password    |
| `JWT_SECRET` | built-in development default         | Required in production: at least 32 bytes and not a default/example value |
| `UPLOAD_DIR` | `data/uploads/avatars`              | Avatar storage path  |
| `CORS_ALLOWED_ORIGINS` | `""`                      | Comma-separated browser origins allowed to call the API; empty denies all cross-origin requests except `WEB_PUBLIC_ORIGIN` when configured |
| `TRUSTED_PROXIES` | `""`                          | Comma-separated proxy IP addresses trusted for `X-Forwarded-For`; empty ignores forwarded headers. Use IPv4/IPv6 literals (no hostnames, CIDRs, ports, or wildcards) |
| `ADMIN_EMAILS` | `""`                            | Comma-separated, normalized allowlist of administrator accounts for `/admin/` and `/api/admin/*`; empty disables the admin console, non-empty invalid addresses fail startup |
| `WEB_COOKIE_SECURE` | `true`                     | Set `false` only for an explicit HTTP dev/demo deployment; production Web sessions should use HTTPS and Secure cookies |
| `WEB_PUBLIC_ORIGIN` | `""`                       | Public http(s) origin used for Web auth and WebSocket Origin checks behind a TLS-terminating reverse proxy, for example `https://app.example.com` |
| `SYNC_PUSH_ENABLED` | `true`                     | Enables the WebSocket push endpoint; set to `false` to disable it and make clients fall back to polling |
| `EMAIL_PROVIDER` | `logging`                      | Email sender implementation: `logging` or `smtp`; production requires `smtp` |
| `EMAIL_FROM` | `no-reply@example.com`             | Sender address; example placeholder; production must set a real address |
| `EMAIL_LOGGING_INCLUDE_BODY` | `false`                 | Include rendered email body (including verification codes) in logs; must be false in production |
| `EMAIL_SMTP_HOST` | `smtp.example.com`            | SMTP host for `EMAIL_PROVIDER=smtp`; production must use a real host |
| `EMAIL_SMTP_PORT` | `465`                         | SMTP port; production must use a real port |
| `EMAIL_SMTP_USERNAME` | `""`                      | SMTP username; required for `EMAIL_PROVIDER=smtp` |
| `EMAIL_SMTP_PASSWORD` | `""`                      | SMTP password/secret; required for `EMAIL_PROVIDER=smtp` |
| `EMAIL_SMTP_SECURITY` | `ssl`                     | `ssl` (implicit TLS), `starttls`, or `none` (development only; production requires `ssl` or `starttls`) |
| `EMAIL_ASSETS_BASE_URL` | `""`                        | Public HTTPS base URL hosting `gainful-logo.png`, `gainful-seal.png`, and `gainful-notice.png`; required in production. When empty, images use CID attachments |

JWT TTLs, rate limits, password policy, upload/request limits, transaction pagination, SMTP timeouts, and outbox timing/retention are code defaults in `AppConfig` and are not environment-configurable.

## API

API endpoints are prefixed with `/api`; `GET /health` is a separate liveness endpoint. Auth and
market-proxy endpoints are public; other API endpoints require `Authorization: Bearer <token>`.

### Auth
- `POST /api/auth/register/start` — Precheck email/username and start email-verified registration (202; 409 with conflict details on duplicate; no user/session yet)
- `POST /api/auth/register/verify` — Verify email and create the account (201 AuthResponse; 409 with conflict details on race)
- `POST /api/auth/register/resend` — Resend the registration code
- `POST /api/auth/register` — Legacy endpoint; returns `410 CLIENT_UPDATE_REQUIRED`
- `POST /api/auth/login` — Login with username or email (returns JWT)
- `POST /api/auth/refresh` — Rotate the refresh token and return a new access/refresh token pair
- `POST /api/web/auth/login` — Browser login; stages a session and returns the access token plus a non-secret refresh placeholder
- `POST /api/web/auth/register/verify` — Browser registration verification; stages the same session
- `POST /api/web/auth/commit` — Commit the staged browser session with its bearer access token and set `HttpOnly`, `SameSite=Strict` access and refresh cookies
- `POST /api/web/auth/refresh` — Rotate the browser session from the refresh cookie
- `POST /api/web/auth/logout` — Revoke the browser session and clear cookies
- `POST /api/auth/password/forgot` — Request a password-reset code (generic 202)
- `POST /api/auth/password/reset/verify` — Verify the reset code and obtain a reset ticket
- `POST /api/auth/password/reset` — Reset the password; revokes all sessions
- `POST /api/auth/password/reset/resend` — Resend the reset code

### Health
- `GET /health` — Liveness check; returns `200` with body `ok`. Not rate limited and does not require authentication.

### Market data proxy
- `GET /api/market/eastmoney` — Same-origin proxy for the browser client; accepts an allowlisted `target` and forwards the remaining query parameters to East Money

The Web client is served from the same origin as the API. Web session cookies are never accepted
for cross-origin requests; native clients keep using the Bearer endpoints. The page origin must
send `Cross-Origin-Opener-Policy: same-origin` and `Cross-Origin-Embedder-Policy: require-corp`
for the browser SQLite/OPFS database. A TLS-terminating proxy must forward
`X-Forwarded-Proto` and be listed in `TRUSTED_PROXIES` so Web auth and WebSocket origin checks
see the public HTTPS origin; `WEB_PUBLIC_ORIGIN` also allows that origin through the CORS plugin.
See [docs/web.md](../docs/web.md).

### User
- `GET /api/users/me` — Get profile
- `PUT /api/users/me` — Update nickname (email updates are rejected)
- `POST /api/users/me/email/start` — Start verified email change
- `POST /api/users/me/email/verify-old` — Verify the current email (verified accounts)
- `POST /api/users/me/email/verify-new` — Verify the new email and update the account
- `POST /api/users/me/email/resend` — Resend the email-change code
- `POST /api/users/me/email/verify/start` — Verify the current email for legacy accounts
- `POST /api/users/me/email/verify` — Complete legacy current-email verification
- `POST /api/users/me/email/verify/resend` — Resend the legacy current-email code
- `POST /api/users/me/password` — Change password; revokes other sessions
- `POST /api/users/avatar` — Upload avatar (multipart; exactly one file part named `file`)
- `GET /api/users/avatar/history` — List the current avatar and retained historical versions
- `POST /api/users/avatar/history/{fileId}/restore` — Make one retained version current
- `GET /api/users/sessions` — List sessions
- `DELETE /api/users/sessions` — Sign out (revoke the current session)
- `DELETE /api/users/sessions/{sessionId}` — Revoke a specific session

### Session and token semantics

- Access tokens are stateless JWTs with `type=access` and a session id (`sid`). Revoking a session invalidates refresh immediately; access tokens remain valid until their 5–15 minute expiry.
- Refresh tokens are rotated on every refresh. Reusing an old refresh token revokes the session.
- A session has an absolute expiry (default 30 days). Refreshing does not extend it.
- Session and user timestamps are stored as database timestamps and returned as epoch milliseconds (`createdAt`).

### Transactions

- `GET /api/transactions?cursor=&limit=` — Cursor-paginated sync list, ordered by `(updatedAt, id)` ascending. Includes soft-deleted tombstones (`deletedAt` non-null). Returns `{ "items": [...], "nextCursor": "..." }`. The server reads `limit + 1` rows and returns `nextCursor` only when more rows exist after the page; the final page has `nextCursor: null` (the field may be omitted). Clients loop until `nextCursor` is null. `limit` defaults to 100 and must be between 1 and the configured maximum (default 500). Invalid cursors or limits return `400 VALIDATION_ERROR`. The opaque cursor carries the exact server `(updatedAt, id)` position, including sub-millisecond database values.
- `GET /api/transactions/{id}` — Get an active transaction (soft-deleted, missing, or another user's record returns `404`)
- `POST /api/transactions` — Create with a client-generated UUID in `id`. The ID becomes the primary key. Transaction fields are validated before idempotency resolution; invalid values return `400 VALIDATION_ERROR`. Replaying the same ID with identical valid content and an active record returns `200` with the existing record (new records return `201`). Different content, a soft-deleted record, or an ID owned by another user returns a generic `409 CONFLICT`. Identical business fields with different IDs are stored as separate transactions.
- `PUT /api/transactions/{id}` — Merge the request with the existing record, validate the final record, then update fields and advance `updatedAt` (server time). Invalid updates return `400 VALIDATION_ERROR` without changing the record or `updatedAt`. Missing, soft-deleted, or another user's record returns `404`.
- `DELETE /api/transactions/{id}` — Soft delete: sets `deletedAt` and advances `updatedAt`; repeated deletes are idempotent and keep the original tombstone timestamps. Missing or another user's record returns `404`.

All transaction time fields (`tradeDate`, `createdAt`, `updatedAt`, `deletedAt`) and user/session `createdAt` are epoch milliseconds. Server storage uses `timestamp without time zone`; epoch conversion uses the JVM time zone of the server runtime environment. User columns (`createdAt`, `updatedAt`, `emailVerifiedAt`, `passwordUpdatedAt`) and session `createdAt`/`lastActiveAt` are local wall-clock time; session `expiresAt` and internal verification/outbox deadlines are UTC.

### Watchlist

- `GET /api/watchlist` — Return the authenticated user's complete ordered watchlist snapshot. A user without a stored row receives `{ "version": 0, "items": [], "updatedAt": 0 }`. There is no pagination or cursor.
- `PUT /api/watchlist` — Replace the complete ordered list using `baseVersion` as the optimistic-concurrency token. The request accepts at most 100 `items` of `{ quoteId, followedAt }`; `followedAt` is epoch milliseconds with `0` meaning unknown. For an existing `quoteId`, the server keeps the later of the stored and requested follow time. Identical final items return the current snapshot without incrementing `version`. A stale `baseVersion` with different items returns `409 CONFLICT`; clients must `GET` and merge before retrying. The server stores one row per user in `user_watchlists`; `version` is the only sync boundary and `updatedAt` is informational.

### Static Files
- `GET /avatars/{filename}` — Avatar file access
- `GET /admin/` — Same-origin static admin console (assets from `web/admin`, embedded into the server JAR); requires an allowlisted verified account for its API calls. Served with `Cache-Control: no-store` and a restrictive Content Security Policy. `GET /admin` redirects to `/admin/`.

### Admin

All admin endpoints require an authenticated, email-verified account whose normalized email is in `ADMIN_EMAILS` and an active session; otherwise they return 401/403. List/search/filter work is server-side; emails, IPs and sources are masked by the server. State-changing endpoints require a non-blank `reason` (1–500 characters).

- `GET /api/admin/me` — Current administrator with masked email
- `GET /api/admin/overview` — User/session/transaction/email counts, 14-day registration trend, active device groups, recent admin audit, queue sync metadata
- `GET /api/admin/users?page=&pageSize=&q=&verified=&active=` — Paginated masked user list (last active is the latest session activity)
- `GET /api/admin/users/{userId}` — Masked user detail with active sessions and recent audit; writes `user.viewed`
- `GET /api/admin/sessions?page=&pageSize=&q=&status=&platform=` — Paginated session list with masked IP
- `POST /api/admin/sessions/{sessionId}/revoke` — Revoke one active session (current session returns 409); body `{"reason":"..."}`; writes `session.revoked`
- `POST /api/admin/users/{userId}/sessions/revoke-all` — Revoke active sessions for a user; excludes the caller's current session when targeting self; body `{"reason":"..."}`; writes `user.sessions_revoked`
- `GET /api/admin/transactions/summary` — Aggregate counts and asset/type distributions only (no users, amounts, prices or transaction IDs)
- `GET /api/admin/email-outbox?page=&pageSize=&q=&status=` — Read-only outbox list with masked recipient and sanitized error; never returns payloads
- `GET /api/admin/audit?page=&pageSize=&q=&category=&action=` — Admin audit log with masked source IP
- `GET /api/admin/system` — Non-secret runtime configuration summary

Application-level admin actions are recorded in `admin_audit_logs` (added by migration `V15`). Successful admin logins/logouts are audited through the existing Web auth routes. Admin console source lives in `web/admin/`; the server build copies it into the `admin/` resource package.

### Sync push

- `GET /api/sync/events` — WebSocket push endpoint. Requires `Authorization: Bearer <access token>` and the `Sec-WebSocket-Protocol: gainful.push.v1` subprotocol. The server validates the JWT at the HTTP upgrade and then validates the session; an invalid or revoked session closes the socket with code `4401`.
- The server sends binary frames containing a `ServerMessage` protobuf envelope. Event types are `gainful.transaction.changed.v1`, `gainful.watchlist.changed.v1`, `gainful.profile.changed.v1`, `gainful.session.revoked.v1`, and `gainful.sync.heartbeat.v1`. Events are hints only; clients must still pull through the REST sync endpoints.
- Heartbeats are sent immediately after connection and every 25 seconds. They carry the latest transaction cursor and watchlist version; a heartbeat-capable client does not run a fixed five-minute remote sync while the connection is healthy.
- Transaction, watchlist, and profile changes and session revocations are written to `sync_outbox` inside the same database transaction as the business change. Each app instance polls the shared outbox and broadcasts hints or revocation closes to its local connections; heartbeats read the shared watermarks from the database. Data hints and session revocations therefore work across instances without sticky sessions.
- Data-change events carry `origin_session_id`; the server does not send them back to the originating session. `session.revoked` is always delivered to the target session and closes it with `4401`.
- Connections are server→client only in v1. Server pings every 25 seconds; overloaded connections close with `1013`, and graceful shutdown closes with `1001`. Connection limits are 3 per session and 10 per user.
- The connection hub is in-memory per instance, but data hints, session revocations, and watermarks are durable/shared. Clients reconnect with backoff and run a full incremental sync after reconnect; missed hints are detected by the next heartbeat.
- Reverse proxies must allow WebSocket `Upgrade` and use a long read timeout (for example `proxy_read_timeout 3600s`).

### Docs
- Swagger UI (development only): `http://localhost:8080/swagger`
- OpenAPI spec (development only): `http://localhost:8080/openapi/documentation.yaml`
- In production (`APP_ENV=production`) both return `404`; use `/health` for readiness checks.

### Background tasks

- `Application.kt` is only the server entry point; infrastructure, routing, and background-worker startup live under `app/` (`ServerBootstrap`, `BackgroundWorkers`, `PeriodicTaskModule`).
- Periodic cleanup tasks are registered as `PeriodicTask` entries in `PeriodicTaskModule` and launched by `PeriodicTaskRegistry`. Each task has a unique name, interval, optional initial delay, and failure-isolated action; add new scheduled cleanup work there instead of adding loops to `Application.kt`.
- Long-running workers such as `EmailOutboxWorker` and `SyncOutboxPoller` keep their own run loops because they have immediate-first-run and polling/backoff behavior.

## Entry Protection and Limits

- Rate limiting uses Ktor's route-level `RateLimit` plugin with in-process storage (single-instance deployment). Before scaling out, move rate-limit storage to Redis or enforce limits at the gateway.
- Register start is limited to 3 requests per hour per IP; verification endpoints to 60 requests per minute per IP; password reset to 10 requests per 15 minutes per IP; refresh to 30 requests per minute per IP. General API routes are limited to 120 requests per minute per authenticated user and fall back to 60 requests per minute per IP when the access token is missing or invalid. Avatar uploads are additionally limited to 10 requests per minute per user. New verification challenges are also limited to 5 per email per 15 minutes.
- Login failures are persisted per IP+account key (5 failures in 15 minutes lock the pair for 15 minutes) and per IP (30 failures in 15 minutes block login for that IP until the window ends). Username and email identifiers for the same account share the account key; unknown identifiers use the normalized submitted value. Successful login resets the account counter but not the IP total. Locked requests return `429` with `Retry-After` and do not verify the password or add to the failure count. Login attempts from the same client IP are serialized in-process so concurrent bursts cannot exceed these thresholds; this matches the single-instance deployment model.
- JSON request bodies are limited to 256KB by default. Avatar multipart requests allow the 2MB file limit plus 64KB of multipart overhead; `AvatarService` still enforces the exact 2MB file limit, rejects more than 8 multipart parts, and requires exactly one file part named `file`. Oversized bodies return `413` before the whole body is buffered.
- CORS is denied by default. Add explicit origins to `CORS_ALLOWED_ORIGINS`; only `GET`, `HEAD`, `POST`, `PUT`, `DELETE`, `OPTIONS`, `Content-Type`, and `Authorization` (plus CORS-safelisted headers) are allowed. Cross-origin clients can read `Retry-After`, `X-Request-Id`, and `X-RateLimit-*` response headers.
- By default the client IP is `call.request.local.remoteAddress`; `X-Forwarded-For` is ignored. Only configure `TRUSTED_PROXIES` when the application is reachable exclusively through those proxies. Entries must be IPv4/IPv6 literals; IPv6 addresses are normalized, and `X-Forwarded-For` values are validated and canonicalized (ports stripped, invalid chains fail closed to the proxy address). TLS must be terminated at the reverse proxy or gateway; do not expose the application port directly to the public internet.
- Production responses include `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and `Referrer-Policy: no-referrer`. These headers do not affect mobile clients.

## Input Validation, Passwords, and Uploads

- New usernames are 2–20 ASCII letters, digits, `_`, or `-` and cannot contain whitespace or control characters. Existing usernames, including legacy non-ASCII usernames, remain loginable: login matches usernames after trimming and lowercasing, without applying the new registration rules. Usernames keep their original display value.
- `POST /api/auth/login` accepts either a username or an email in `LoginRequest.username`. Values containing `@` are matched by normalized email first, then by normalized username; other values match username only. Login does not apply registration email/username validation rules, so legacy identifiers remain usable.
- Emails are trimmed and lowercased for storage, matching, and uniqueness; they must be at most 100 characters and match a basic email format. Registration duplicates are reported by `register/start` before sending a code (or by `register/verify` as a race fallback) as `409 REGISTRATION_CONFLICT` with `conflict.emailRegistered` and `conflict.usernameRegistered`; email-change conflicts are returned only after the new-email code is accepted, as `409 EMAIL_UNAVAILABLE`.
- New passwords must be 8–128 characters. Login only enforces the 128-character maximum so legacy shorter passwords remain accepted. PBKDF2-HMAC-SHA256 uses 600,000 iterations by default; hashes with fewer iterations are upgraded after a successful login. Nonexistent users still run a dummy PBKDF2 verification and receive the same `401 UNAUTHORIZED` message as a wrong password; failed verifications against lower-iteration hashes are padded to the configured work factor to reduce timing differences.
- Profile updates validate only the nickname (trimmed, non-empty, at most 50 characters, no control characters); a non-null email is rejected with `400 VALIDATION_ERROR` and must use the verified email-change flow. A missing user returns `404 NOT_FOUND`.
- New accounts store the username as their initial nickname; the V7 migration backfills legacy accounts whose nickname is null or blank without overwriting existing nicknames.
- Login and registration start accept optional structured device metadata (`installationId`, `platform`, `model`, `osVersion`, `appVersion`). Values are trimmed, length-limited, and normalized; invalid values are ignored rather than blocking login. `installationId` is an app-scoped random UUID, not a hardware identifier. Device metadata is display-only and is never used for authentication, rate limiting, or trusted-device decisions.
- Avatar uploads must be JPEG, PNG, or WebP detected from the file signature, and the declared `Content-Type` must match the detected type. Forged or unknown content returns `415 UNSUPPORTED_MEDIA_TYPE`. The server fully decodes and re-encodes the image to a 512×512 JPEG, strips EXIF/metadata, rejects animated PNG/WebP, and rejects images over 16,777,216 pixels or 4096 pixels on either side with `413`. The generated filename always ends in `.jpg`.
- Avatar bytes are stored on local disk under `UPLOAD_DIR` through the `FileStorage` abstraction; `files` stores metadata (owner, purpose, storage key, MIME type, size, dimensions, SHA-256, timestamps). Replacing an avatar keeps the previous file as history: the current avatar plus the latest 10 historical versions per user are retained. The hourly cleanup task prunes older history and removes unreferenced files older than 24 hours. Legacy `.png`/`.webp` avatars remain readable.
- `GET /avatars/{filename}` serves versioned files with `Cache-Control: public, max-age=31536000, immutable` and a strong ETag, so conditional requests can return `304 Not Modified`.
- Avatar history is owned by the authenticated user. `GET /api/users/avatar/history` returns the current URL and retained versions; `POST /api/users/avatar/history/{fileId}/restore` switches the current pointer without copying the file. Another user's file id returns `404`, and a missing file cannot be restored.

### Email delivery

Verification and security-notice emails are written to the `email_outbox` table and delivered by
the background outbox worker. The worker uses a pluggable `EmailSender` selected by
`email.provider`:

- `logging` — `LoggingEmailSender`, intended for local development. Rendered bodies are included
  only when `email.loggingIncludeBody=true` (for example `EMAIL_LOGGING_INCLUDE_BODY=true` in
  local development).
- `smtp` — `SmtpEmailSender` using Jakarta Mail, with `email.smtp.*` configuration. Production
  requires `email.provider=smtp`; `email.loggingIncludeBody` must be false.

Code and notice emails are sent as `multipart/alternative`: a plain-text fallback plus a branded
HTML version that uses the Gainful app icon. When `email.assetsBaseUrl` (`EMAIL_ASSETS_BASE_URL`)
is set, the HTML references the three PNGs from that public HTTPS base URL; otherwise the images
are attached as CID inline images. The email body does not contain a sender address; the `From`
header comes from `email.from` (`EMAIL_FROM`). The default
`no-reply@example.com` is a placeholder and production requires a real address. Outbox worker and
retention settings come from the `email.outbox` block. No SMTP credentials are embedded in the
repository; supply them via environment/secret management. Codes are stored in the outbox only as
an encrypted payload, never as plaintext.

## Project Structure

```
server/
├── app/                        # :server:app (deployable Ktor app)
│   └── src/
│       ├── main/kotlin/com/yoke/gainful/server/
│       │   ├── Application.kt
│       │   ├── app/            # composition root, Koin, routing, sync route
│       │   ├── infra/          # config, database, http, security, email, util
│       │   └── feature/        # auth, account, transactions, watchlist
│       ├── main/resources/
│       │   ├── application.conf
│       │   ├── db/migration/
│       │   └── openapi/documentation.yaml
│       └── test/kotlin/com/yoke/gainful/server/
├── sync/                       # :server:sync (WebSocket hub, protocol mapping, handler)
├── Dockerfile                  # Container build; copies server/app/build/libs/server.jar
├── seed.sh
└── README.md
```

The shared push protocol lives in `api/push` (`:api:push`). `:server:sync` owns only the
WebSocket connection/hub layer and does not depend on the app, database, or Koin.

## Testing

```bash
./gradlew :server:app:test
./gradlew :server:sync:test
```

## Deployment and migrations

Production deployment runs from `.github/workflows/deploy-server.yml`. Pushing a `v*` release tag
validates that the tag matches `VERSION_NAME`, runs the server tests, and builds one image. The
image is published as both the version tag and a commit-addressed tag, and the production deploy
uses the image digest so it always runs the exact tested build. `version`, `revision`, and `source`
are recorded as OCI image labels. The version tag is only pushed when the workflow runs from a tag;
`workflow_dispatch` from `master` publishes only a commit-tagged image for emergency deployments,
labeled with a `+sha-<short>` version suffix instead of an official release version.

Production startup (the default `APP_ENV=production`) fails fast unless an explicit `JWT_SECRET` (at least 32 bytes, not a default/example value) is provided. `scripts/deploy-server-docker.sh` validates both variables and passes them to Docker Compose.

Schema migrations are versioned SQL files in `server/app/src/main/resources/db/migration`, generated from the Exposed table definitions with the Exposed Gradle plugin:

```bash
# After changing a table definition
./gradlew :server:app:generateMigrations
```

Review the generated SQL before committing it, and delete generated files that contain no statements. Migrations are applied explicitly with Flyway; the application does not create or alter schema at startup:

```bash
# Back up the database first
DB_URL=jdbc:postgresql://... DB_USER=... DB_PASSWORD=... ./gradlew :server:app:flywayMigrate
```

When using the Compose Postgres, start it first and run the migration against the host port:

```bash
docker compose up -d postgres
DB_URL=jdbc:postgresql://localhost:5433/gainful DB_USER=yoke DB_PASSWORD="" ./gradlew :server:app:flywayMigrate
```

The server container connects to `postgres:5432` internally. The deploy script does not run migrations automatically.

Local `docker compose` defaults to `APP_ENV=development`. Local Compose uses the `no-reply@example.com` placeholder by default. Production deploys require `EMAIL_FROM` to be set to a real address, `EMAIL_PROVIDER=smtp`, `EMAIL_SMTP_HOST`/`EMAIL_SMTP_USERNAME`/`EMAIL_SMTP_PASSWORD`, and a public HTTPS `EMAIL_ASSETS_BASE_URL`; `scripts/deploy-server-docker.sh` enforces these along with `JWT_SECRET`. Local development can also set `EMAIL_LOGGING_INCLUDE_BODY=true` to log rendered email bodies. Do not rely on the Compose defaults in production.

`V1__baseline.sql` is the pre-migration baseline; `V2__add_refresh_token_version.sql` adds the refresh token version column; `V3__add_login_attempts.sql` adds the additive login failure counter table; `V4__add_normalized_user_columns.sql` adds the normalized username/email columns and widens the stored email for lowercase expansion; `V5__backfill_normalized_user_columns` (a Java Flyway migration) backfills them with the same Kotlin normalization rules used by the API and aborts if normalized values conflict; `V6__enforce_normalized_user_constraints.sql` adds `NOT NULL` and the unique indexes; `V7__backfill_nickname.sql` backfills legacy accounts whose nickname is null or whitespace-only from the username without overwriting existing values; `V8__add_session_device_columns.sql` adds nullable structured device columns to `user_sessions` without backfilling existing sessions; `V9__add_session_last_active.sql` adds and backfills session last-active time; `V10__account_verification.sql` adds user verification/password metadata plus registration intents, verification challenges, reset tickets, and the email outbox; `V11__verification_resend_limit.sql` adds the per-challenge resend counter; `V12__add_watchlist.sql` adds the one-row-per-user watchlist table; `V13__add_sync_outbox.sql` adds the durable sync-hint outbox and a composite transaction index for watermark/pagination reads; `V14__add_files.sql` adds stored-file metadata, history timestamps, ownership, and the storage-key uniqueness constraint. Existing accounts keep `email_verified_at = NULL`; `password_updated_at` is backfilled from `created_at`. Deploy the server version that writes `nickname = username` before running V7; otherwise an old instance can still insert NULL nicknames during rollout. V5 uses the application rules because SQL `LOWER`/`TRIM` is database- and locale-dependent; resolve conflicts manually and rerun—never merge or delete accounts automatically. Existing databases without Flyway history are baselined at V1 and then apply pending migrations. The Flyway task is safe to rerun when no migrations are pending. Generation and migration both use `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

Data migrations, such as time-column conversions, can be added as Flyway migrations and applied manually with the same command after a backup; they are not run at application startup. The current token claim format invalidates old access/refresh tokens without a separate session-revocation data migration; old session rows expire naturally.

Before deploying strict transaction validation to an existing database, run a read-only audit for legacy rows with an invalid `type`, non-finite/non-positive/non-integer values, a DIVIDEND with non-zero quantity/price, or overlong asset fields. Correct rows manually after a backup, advance `updated_at` for corrections, and use soft deletes so sync clients receive tombstones. Do not auto-clean user data.

The deploy script waits on `GET /health` rather than `/swagger`, because Swagger is disabled in production. Configure `CORS_ALLOWED_ORIGINS` and `TRUSTED_PROXIES` in the deployment environment when needed; leave `TRUSTED_PROXIES` empty unless the app is only reachable through those proxies.
