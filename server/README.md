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
DB_URL=jdbc:postgresql://localhost:5432/gainful DB_USER="${USER}" DB_PASSWORD="" ./gradlew :server:flywayMigrate

# Run server in development
DB_USER="${USER}" APP_ENV=development ./gradlew :server:run

# Seed mock data
./server/seed.sh
```

Server starts at `http://localhost:8080`.

## Environment Variables

All config lives in `application.conf`, overridable via env vars:

| Variable   | Default                                | Description          |
|------------|----------------------------------------|----------------------|
| `PORT`     | `8080`                                 | Server port          |
| `APP_ENV`  | `production`                           | `development` or `production`; invalid values fail startup |
| `DB_URL`   | `jdbc:postgresql://localhost:5432/gainful` | PostgreSQL URL   |
| `DB_USER`  | `""`                                   | Database user; set explicitly |
| `DB_PASSWORD` | `""`                               | Database password    |
| `JWT_SECRET` | built-in development default         | Required in production: at least 32 bytes and not a default/example value |
| `JWT_EXPIRES_IN` | `600000`                          | Access token TTL in milliseconds (5–15 minutes) |
| `JWT_REFRESH_EXPIRES_IN` | `2592000000`             | Session absolute lifetime / refresh token maximum lifetime in milliseconds |
| `UPLOAD_DIR` | `data/uploads/avatars`              | Avatar storage path  |
| `UPLOAD_MAX_FILE_SIZE_BYTES` | `2097152`        | Avatar file limit in bytes (2MB) |
| `UPLOAD_MAX_REQUEST_SIZE_BYTES` | `2162688`     | Avatar multipart request limit in bytes (2MB file limit + 64KB multipart overhead) |
| `JSON_MAX_BODY_BYTES` | `262144`                  | JSON request body limit in bytes (256KB) |
| `CORS_ALLOWED_ORIGINS` | `""`                      | Comma-separated browser origins allowed to call the API; empty denies all cross-origin requests |
| `TRUSTED_PROXIES` | `""`                          | Comma-separated proxy IP addresses trusted for `X-Forwarded-For`; empty ignores forwarded headers. Use IPv4/IPv6 literals (no hostnames, CIDRs, ports, or wildcards) |
| `PASSWORD_MIN_LENGTH` | `8`                        | Minimum length for new passwords; cannot be lower than 8 |
| `PASSWORD_MAX_LENGTH` | `128`                      | Maximum password length, including the login input limit; cannot exceed 128 |
| `PASSWORD_PBKDF2_ITERATIONS` | `600000`             | PBKDF2-HMAC-SHA256 iterations; production requires at least 600000, development may lower for tests |
| `TRANSACTIONS_DEFAULT_PAGE_SIZE` | `100`                 | Default page size for `GET /api/transactions`; must be positive and not exceed the maximum |
| `TRANSACTIONS_MAX_PAGE_SIZE` | `500`                     | Maximum accepted `limit` for `GET /api/transactions`; must be positive |

Rate-limit thresholds are configured under `rateLimit` in `application.conf` and can be overridden with environment variables such as `RATE_LIMIT_REGISTER_LIMIT`, `RATE_LIMIT_REFRESH_LIMIT`, `RATE_LIMIT_API_AUTHENTICATED_LIMIT`, and `RATE_LIMIT_LOGIN_MAX_FAILURES`. See `application.conf` for the complete list. When deploying with Docker Compose, add any additional override to the `server` service environment in `docker-compose.yml`; the provided Compose file forwards the variables listed there.

## API

API endpoints are prefixed with `/api`; `GET /health` is a separate liveness endpoint. Auth endpoints are public; other API endpoints require `Authorization: Bearer <token>`.

### Auth
- `POST /api/auth/register` — Register
- `POST /api/auth/login` — Login (returns JWT)
- `POST /api/auth/refresh` — Rotate the refresh token and return a new access/refresh token pair

### Health
- `GET /health` — Liveness check; returns `200` with body `ok`. Not rate limited and does not require authentication.

### User
- `GET /api/users/me` — Get profile
- `PUT /api/users/me` — Update profile
- `POST /api/users/avatar` — Upload avatar (multipart; exactly one file part named `file`)
- `GET /api/users/sessions` — List sessions
- `DELETE /api/users/sessions` — Sign out (revoke the current session)
- `DELETE /api/users/sessions/{sessionId}` — Revoke a specific session

### Session and token semantics

- Access tokens are stateless JWTs with `type=access` and a session id (`sid`). Revoking a session invalidates refresh immediately; access tokens remain valid until their 5–15 minute expiry.
- Refresh tokens are rotated on every refresh. Reusing an old refresh token revokes the session.
- A session has an absolute expiry (default 30 days). Refreshing does not extend it.
- Session and user timestamps are stored as database timestamps and returned as epoch milliseconds (`createdAt`).

### Transactions

- `GET /api/transactions?cursor=&limit=` — Cursor-paginated sync list, ordered by `(updatedAt, id)` ascending. Includes soft-deleted tombstones (`deletedAt` non-null). Returns `{ "items": [...], "nextCursor": "..." }`; a non-empty page always returns a continuation cursor positioned after its last item, and an empty page returns `nextCursor: null` (the field may be omitted). Clients loop until `nextCursor` is null. `limit` defaults to 100 and must be between 1 and the configured maximum (default 500). Invalid cursors or limits return `400 VALIDATION_ERROR`. The opaque cursor carries the exact server `(updatedAt, id)` position, including sub-millisecond database values.
- `GET /api/transactions/{id}` — Get an active transaction (soft-deleted, missing, or another user's record returns `404`)
- `POST /api/transactions` — Create with a client-generated UUID in `id`. The ID becomes the primary key. Transaction fields are validated before idempotency resolution; invalid values return `400 VALIDATION_ERROR`. Replaying the same ID with identical valid content and an active record returns `200` with the existing record (new records return `201`). Different content, a soft-deleted record, or an ID owned by another user returns a generic `409 CONFLICT`. Identical business fields with different IDs are stored as separate transactions.
- `PUT /api/transactions/{id}` — Merge the request with the existing record, validate the final record, then update fields and advance `updatedAt` (server time). Invalid updates return `400 VALIDATION_ERROR` without changing the record or `updatedAt`. Missing, soft-deleted, or another user's record returns `404`.
- `DELETE /api/transactions/{id}` — Soft delete: sets `deletedAt` and advances `updatedAt`; repeated deletes are idempotent and keep the original tombstone timestamps. Missing or another user's record returns `404`.

All transaction time fields (`tradeDate`, `createdAt`, `updatedAt`, `deletedAt`) and user/session `createdAt` are epoch milliseconds. Server storage uses `timestamp without time zone`; epoch conversion uses the JVM time zone of the server runtime environment.

### Static Files
- `GET /avatars/{filename}` — Avatar file access

### Docs
- Swagger UI (development only): `http://localhost:8080/swagger`
- OpenAPI spec (development only): `http://localhost:8080/openapi/documentation.yaml`
- In production (`APP_ENV=production`) both return `404`; use `/health` for readiness checks.

## Entry Protection and Limits

- Rate limiting uses Ktor's route-level `RateLimit` plugin with in-process storage (single-instance deployment). Before scaling out, move rate-limit storage to Redis or enforce limits at the gateway.
- Register is limited to 3 requests per hour per IP; refresh to 30 requests per minute per IP. General API routes are limited to 120 requests per minute per authenticated user and fall back to 60 requests per minute per IP when the access token is missing or invalid.
- Login failures are persisted per IP+normalized username (5 failures in 15 minutes lock the pair for 15 minutes) and per IP (30 failures in 15 minutes block login for that IP until the window ends). Successful login resets the account counter but not the IP total. Locked requests return `429` with `Retry-After` and do not verify the password or add to the failure count. Login attempts from the same client IP are serialized in-process so concurrent bursts cannot exceed these thresholds; this matches the single-instance deployment model.
- JSON request bodies are limited to 256KB by default. Avatar multipart requests allow the 2MB file limit plus 64KB of multipart overhead; `AvatarService` still enforces the exact 2MB file limit and requires exactly one file part named `file`. Oversized bodies return `413` before the whole body is buffered.
- CORS is denied by default. Add explicit origins to `CORS_ALLOWED_ORIGINS`; only `GET`, `HEAD`, `POST`, `PUT`, `DELETE`, `OPTIONS`, `Content-Type`, and `Authorization` (plus CORS-safelisted headers) are allowed. Cross-origin clients can read `Retry-After`, `X-Request-Id`, and `X-RateLimit-*` response headers.
- By default the client IP is `call.request.local.remoteAddress`; `X-Forwarded-For` is ignored. Only configure `TRUSTED_PROXIES` when the application is reachable exclusively through those proxies. Entries must be IPv4/IPv6 literals; IPv6 addresses are normalized, and `X-Forwarded-For` values are validated and canonicalized (ports stripped, invalid chains fail closed to the proxy address). TLS must be terminated at the reverse proxy or gateway; do not expose the application port directly to the public internet.
- Production responses include `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and `Referrer-Policy: no-referrer`. These headers do not affect mobile clients.

## Input Validation, Passwords, and Uploads

- New usernames are 2–20 Unicode letters, digits, `_`, or `-` and cannot contain whitespace or control characters. Existing usernames remain loginable: login matches usernames after trimming and lowercasing, without applying the new registration rules. Usernames keep their original display value.
- Emails are trimmed and lowercased for storage, matching, and uniqueness; they must be at most 100 characters and match a basic email format. Normalized duplicate usernames or emails return a generic `409 CONFLICT` without revealing which field matched.
- New passwords must be 8–128 characters. Login only enforces the 128-character maximum so legacy shorter passwords remain accepted. PBKDF2-HMAC-SHA256 uses 600,000 iterations by default; hashes with fewer iterations are upgraded after a successful login. Nonexistent users still run a dummy PBKDF2 verification and receive the same `401 UNAUTHORIZED` message as a wrong password; failed verifications against lower-iteration hashes are padded to the configured work factor to reduce timing differences.
- Profile updates validate the nickname (trimmed, non-empty, at most 50 characters, no control characters) and email; a missing user returns `404 NOT_FOUND`, and an email conflict returns `409 CONFLICT`.
- New accounts store the username as their initial nickname; the V7 migration backfills legacy accounts whose nickname is null or blank without overwriting existing nicknames.
- Login and registration accept optional structured device metadata (`installationId`, `platform`, `model`, `osVersion`, `appVersion`). Values are trimmed, length-limited, and normalized; invalid values are ignored rather than blocking login. `installationId` is an app-scoped random UUID, not a hardware identifier. Device metadata is display-only and is never used for authentication, rate limiting, or trusted-device decisions.
- Avatar uploads must be JPEG, PNG, or WebP detected from the file signature, and the declared `Content-Type` must match the detected type. Forged or unknown content returns `415 UNSUPPORTED_MEDIA_TYPE`. The server generates a UUID filename and extension from the detected type; old-avatar cleanup is restricted to files directly inside the configured upload directory.

## Project Structure

```
server/
├── src/main/kotlin/com/yoke/gainful/server/
│   ├── Application.kt          # Entry point (module())
│   ├── config/                 # AppConfig, DatabaseFactory, KoinModule
│   ├── db/                     # Exposed table definitions (Users, Transactions, UserSessions, LoginAttempts)
│   ├── model/dto/              # Request/Response DTOs
│   ├── plugins/                # Ktor plugins (Security, Routing, Serialization, StatusPages, RequestId, RateLimit)
│   ├── routes/                 # Route handlers (AuthRoutes, UserRoutes, TransactionRoutes)
│   ├── security/token/         # TokenConfig, TokenClaim, TokenService, JwtTokenService
│   ├── service/                # Business logic (Auth, User, Session, Transaction, Avatar, LoginAttempt)
│   └── util/                   # PasswordUtils, UserValidation, IpAddress
├── src/main/resources/
│   ├── application.conf        # HOCON config (database, jwt, upload, password, rateLimit, cors, proxy, requestBody)
│   ├── db/migration/           # Versioned Flyway migrations
│   └── openapi/documentation.yaml
└── src/test/                   # Unit tests (service + route tests with H2)
```

## Testing

```bash
./gradlew :server:test
```

## Deployment and migrations

Production startup (the default `APP_ENV=production`) fails fast unless an explicit `JWT_SECRET` (at least 32 bytes, not a default/example value) is provided. `scripts/deploy-server-docker.sh` validates both variables and passes them to Docker Compose.

Schema migrations are versioned SQL files in `server/src/main/resources/db/migration`, generated from the Exposed table definitions with the Exposed Gradle plugin:

```bash
# After changing a table definition
./gradlew :server:generateMigrations
```

Review the generated SQL before committing it, and delete generated files that contain no statements. Migrations are applied explicitly with Flyway; the application does not create or alter schema at startup:

```bash
# Back up the database first
DB_URL=jdbc:postgresql://... DB_USER=... DB_PASSWORD=... ./gradlew :server:flywayMigrate
```

When using the Compose Postgres, start it first and run the migration against the host port:

```bash
docker compose up -d postgres
DB_URL=jdbc:postgresql://localhost:5433/gainful DB_USER=yoke DB_PASSWORD="" ./gradlew :server:flywayMigrate
```

The server container connects to `postgres:5432` internally. The deploy script does not run migrations automatically.

Local `docker compose` defaults to `APP_ENV=development`. Production must use `scripts/deploy-server-docker.sh` (which sets `APP_ENV=production` and requires `JWT_SECRET`); do not rely on the Compose defaults in production.

`V1__baseline.sql` is the pre-migration baseline; `V2__add_refresh_token_version.sql` adds the refresh token version column; `V3__add_login_attempts.sql` adds the additive login failure counter table; `V4__add_normalized_user_columns.sql` adds the normalized username/email columns and widens the stored email for lowercase expansion; `V5__backfill_normalized_user_columns` (a Java Flyway migration) backfills them with the same Kotlin normalization rules used by the API and aborts if normalized values conflict; `V6__enforce_normalized_user_constraints.sql` adds `NOT NULL` and the unique indexes; `V7__backfill_nickname.sql` backfills legacy accounts whose nickname is null or whitespace-only from the username without overwriting existing values; `V8__add_session_device_columns.sql` adds nullable structured device columns to `user_sessions` without backfilling existing sessions. Deploy the server version that writes `nickname = username` before running V7; otherwise an old instance can still insert NULL nicknames during rollout. V5 uses the application rules because SQL `LOWER`/`TRIM` is database- and locale-dependent; resolve conflicts manually and rerun—never merge or delete accounts automatically. Existing databases without Flyway history are baselined at V1 and then apply pending migrations. The Flyway task is safe to rerun when no migrations are pending. Generation and migration both use `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

Data migrations, such as time-column conversions, can be added as Flyway migrations and applied manually with the same command after a backup; they are not run at application startup. The current token claim format invalidates old access/refresh tokens without a separate session-revocation data migration; old session rows expire naturally.

Before deploying strict transaction validation to an existing database, run a read-only audit for legacy rows with an invalid `type`, non-finite/non-positive/non-integer values, a DIVIDEND with non-zero quantity/price, or overlong asset fields. Correct rows manually after a backup, advance `updated_at` for corrections, and use soft deletes so sync clients receive tombstones. Do not auto-clean user data.

The deploy script waits on `GET /health` rather than `/swagger`, because Swagger is disabled in production. Configure `CORS_ALLOWED_ORIGINS` and `TRUSTED_PROXIES` in the deployment environment when needed; leave `TRUSTED_PROXIES` empty unless the app is only reachable through those proxies.
