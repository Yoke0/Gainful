#!/usr/bin/env bash

set -e

DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" && pwd )"
PROJECT_DIR="$DIR/.."

# Schema migrations are versioned Flyway scripts under server/app/src/main/resources/db/migration.
# Back up the database and run ./gradlew :server:app:flywayMigrate before deploying.
# For the Compose Postgres, start it first and migrate against the host port:
#   docker compose up -d postgres
#   DB_URL=jdbc:postgresql://localhost:5433/gainful DB_USER=yoke DB_PASSWORD="" ./gradlew :server:app:flywayMigrate
# The deploy script does not run migrations automatically.
# Swagger UI and the OpenAPI document are disabled in production. The readiness
# check uses GET /health, which returns 200 "ok" and is not rate limited.
# Set EMAIL_FROM (sender address) and JWT_SECRET in the environment. Set
# CORS_ALLOWED_ORIGINS and TRUSTED_PROXIES when a browser client or a reverse
# proxy needs them.

export APP_ENV=production

if [ -z "${JWT_SECRET:-}" ]; then
    echo "ERROR: JWT_SECRET must be set for production deployment"
    exit 1
fi

JWT_SECRET_BYTES=$(printf %s "$JWT_SECRET" | wc -c | tr -d ' ')
if [ "$JWT_SECRET_BYTES" -lt 32 ]; then
    echo "ERROR: JWT_SECRET must be at least 32 bytes (got ${JWT_SECRET_BYTES})"
    exit 1
fi

if [ -z "${EMAIL_FROM:-}" ]; then
    echo "ERROR: EMAIL_FROM must be set for production deployment"
    exit 1
fi

if [ "${EMAIL_PROVIDER:-}" != "smtp" ]; then
    echo "ERROR: EMAIL_PROVIDER must be set to smtp for production deployment"
    exit 1
fi

for var in EMAIL_SMTP_HOST EMAIL_SMTP_USERNAME EMAIL_SMTP_PASSWORD; do
    if [ -z "${!var:-}" ]; then
        echo "ERROR: $var must be set when EMAIL_PROVIDER=smtp"
        exit 1
    fi
done

if [ -z "${EMAIL_ASSETS_BASE_URL:-}" ]; then
    echo "ERROR: EMAIL_ASSETS_BASE_URL must be set for production deployment"
    exit 1
fi

case "$EMAIL_ASSETS_BASE_URL" in
    https://*) ;;
    *)
        echo "ERROR: EMAIL_ASSETS_BASE_URL must be an https URL"
        exit 1
        ;;
esac

case "$JWT_SECRET" in
    "gainful-dev-secret-key-change-in-production"|"test-secret-for-dev")
        echo "ERROR: JWT_SECRET must not use a default or example value"
        exit 1
        ;;
esac

# Keep the signing secret out of the Gradle build/daemon environment. It is only
# passed explicitly to Docker Compose when starting the server container.
unset JWT_SECRET_VALUE
JWT_SECRET_VALUE="$JWT_SECRET"
unset JWT_SECRET

# Read actual version from gradle.properties (fallback: latest)
VERSION=$(grep '^VERSION_NAME=' "$PROJECT_DIR/gradle.properties" | cut -d'=' -f2)
APP_VERSION="${VERSION:-latest}"
export APP_VERSION

echo "=== Gainful Server Docker Deploy ==="
echo "Image tag: gainful-server:${APP_VERSION}"
echo "Environment: ${APP_ENV}"

# --- 1. Build fat jar (Dockerfile depends on this artifact) ---
echo ""
echo ">>> Building server fat jar (:server:app:shadowJar)..."
cd "$PROJECT_DIR"
./gradlew :server:app:shadowJar

if [ ! -f "server/app/build/libs/server.jar" ]; then
    echo "ERROR: server/app/build/libs/server.jar not found after build"
    exit 1
fi

# --- 2. Build image & start services (postgres + server) ---
echo ""
echo ">>> Building image and starting services (docker compose up -d --build)..."
JWT_SECRET="$JWT_SECRET_VALUE" docker compose up -d --build
unset JWT_SECRET_VALUE

# --- 3. Wait for server to be ready ---
echo ""
echo ">>> Waiting for server to be ready..."
SERVER_PORT=${SERVER_PORT:-8081}
for i in $(seq 1 30); do
    if curl -fsS --max-time 5 -o /dev/null "http://localhost:${SERVER_PORT}/health"; then
        echo ">>> Server is up at http://localhost:${SERVER_PORT} (attempt $i)"
        break
    fi
    if [ "$i" -eq 30 ]; then
        echo "ERROR: Server did not become ready in time. Check logs: docker compose logs server"
        exit 1
    fi
    sleep 2
done

# --- 4. Summary ---
echo ""
echo "=== Deploy Complete ==="
docker compose ps
echo ""
echo "Server:    http://localhost:${SERVER_PORT}"
echo "Health:    http://localhost:${SERVER_PORT}/health"
echo "Swagger:   disabled in production (APP_ENV=production)"
echo "Postgres:  localhost:5433"
echo ""
echo "Logs:      docker compose logs -f server"
echo "Stop:      docker compose down"
