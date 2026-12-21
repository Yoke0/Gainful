# Gainful Server

Ktor backend for the Gainful stock tracking app.

## Tech Stack

- Kotlin + Ktor (Netty engine)
- Exposed 1.6.1 (DSL) + PostgreSQL
- Koin (DI), JWT (auth), `kotlin.uuid.Uuid` (IDs)
- H2 for testing, PostgreSQL for production
- Swagger UI at `/swagger`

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

## API

All endpoints are prefixed with `/api`. Auth endpoints are public; others require `Authorization: Bearer <token>`.

### Auth
- `POST /api/auth/register` — Register
- `POST /api/auth/login` — Login (returns JWT)
- `POST /api/auth/refresh` — Rotate the refresh token and return a new access/refresh token pair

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
- Swagger UI: `http://localhost:8080/swagger`
- OpenAPI spec: `http://localhost:8080/openapi/documentation.yaml`

## Project Structure

```
server/
├── src/main/kotlin/com/yoke/gainful/server/
│   ├── Application.kt          # Entry point (module())
│   ├── config/                 # AppConfig, DatabaseFactory, KoinModule
│   ├── db/                     # Exposed table definitions (Users, Transactions, UserSessions)
│   ├── model/dto/              # Request/Response DTOs
│   ├── plugins/                # Ktor plugins (Security, Routing, Serialization, StatusPages)
│   ├── routes/                 # Route handlers (AuthRoutes, UserRoutes, TransactionRoutes)
│   ├── security/token/         # TokenConfig, TokenClaim, TokenService, JwtTokenService
│   ├── service/                # Business logic (Auth, User, Session, Transaction, Avatar)
│   └── util/                   # PasswordUtils
├── src/main/resources/
│   ├── application.conf        # HOCON config (database, jwt, upload)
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

`V1__baseline.sql` is the pre-migration baseline; `V2__add_refresh_token_version.sql` adds the refresh token version column. Existing databases without Flyway history are baselined at V1 and then apply pending migrations. The Flyway task is safe to rerun when no migrations are pending. Generation and migration both use `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

Data migrations, such as time-column conversions, can be added as Flyway migrations and applied manually with the same command after a backup; they are not run at application startup. The current token claim format invalidates old access/refresh tokens without a separate session-revocation data migration; old session rows expire naturally.
