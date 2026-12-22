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
- `POST /api/users/avatar` — Upload avatar (multipart)
- `GET /api/users/sessions` — List sessions
- `DELETE /api/users/sessions` — Sign out (revoke the current session)
- `DELETE /api/users/sessions/{sessionId}` — Revoke a specific session

### Session and token semantics

- Access tokens are stateless JWTs with `type=access` and a session id (`sid`). Revoking a session invalidates refresh immediately; access tokens remain valid until their 5–15 minute expiry.
- Refresh tokens are rotated on every refresh. Reusing an old refresh token revokes the session.
- A session has an absolute expiry (default 30 days). Refreshing does not extend it.

### Transactions
- `GET /api/transactions` — List all
- `POST /api/transactions` — Create
- `DELETE /api/transactions/{id}` — Delete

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
- JSON request bodies are limited to 256KB by default. Avatar multipart requests allow the 2MB file limit plus 64KB of multipart overhead; `AvatarService` still enforces the exact 2MB file limit. Oversized bodies return `413` before the whole body is buffered.
- CORS is denied by default. Add explicit origins to `CORS_ALLOWED_ORIGINS`; only `GET`, `HEAD`, `POST`, `PUT`, `DELETE`, `OPTIONS`, `Content-Type`, and `Authorization` (plus CORS-safelisted headers) are allowed. Cross-origin clients can read `Retry-After`, `X-Request-Id`, and `X-RateLimit-*` response headers.
- By default the client IP is `call.request.local.remoteAddress`; `X-Forwarded-For` is ignored. Only configure `TRUSTED_PROXIES` when the application is reachable exclusively through those proxies. Entries must be IPv4/IPv6 literals; IPv6 addresses are normalized, and `X-Forwarded-For` values are validated and canonicalized (ports stripped, invalid chains fail closed to the proxy address). TLS must be terminated at the reverse proxy or gateway; do not expose the application port directly to the public internet.
- Production responses include `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and `Referrer-Policy: no-referrer`. These headers do not affect mobile clients.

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
│   └── util/                   # PasswordUtils, IpAddress
├── src/main/resources/
│   ├── application.conf        # HOCON config (database, jwt, upload, rateLimit, cors, proxy, requestBody)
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

`V1__baseline.sql` is the pre-migration baseline; `V2__add_refresh_token_version.sql` adds the refresh token version column; `V3__add_login_attempts.sql` adds the additive login failure counter table. Existing databases without Flyway history are baselined at V1 and then apply pending migrations. The Flyway task is safe to rerun when no migrations are pending. Generation and migration both use `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

Data migrations, such as time-column conversions, can be added as Flyway migrations and applied manually with the same command after a backup; they are not run at application startup. The current token claim format invalidates old access/refresh tokens without a separate session-revocation data migration; old session rows expire naturally.

The deploy script waits on `GET /health` rather than `/swagger`, because Swagger is disabled in production. Configure `CORS_ALLOWED_ORIGINS` and `TRUSTED_PROXIES` in the deployment environment when needed; leave `TRUSTED_PROXIES` empty unless the app is only reachable through those proxies.
