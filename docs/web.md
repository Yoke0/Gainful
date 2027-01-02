# Web client

Gainful's Web client is a Compose Multiplatform `wasmJs` application in `web/app`. It reuses the
shared screens, ViewModels, repositories, local database, and sync services from `shared`.

## Build

```bash
./gradlew :web:app:wasmJsBrowserDistribution
```

The deployable bundle is written to
`web/app/build/dist/wasmJs/productionExecutable/`. The entry page loads `app.js`, the Compose
WebAssembly runtime, and the SQLite WebAssembly worker.

For local development:

```bash
# API on http://127.0.0.1:8080
./gradlew :web:app:wasmJsBrowserDevelopmentRun
```

The development server proxies `/api` to `127.0.0.1:8080` and adds the cross-origin isolation
headers. It listens on `127.0.0.1:8081`. It is not a production server.

## Required deployment headers

The browser database uses SQLite's OPFS virtual file system, which requires shared memory. The
page must be served with:

```text
Cross-Origin-Opener-Policy: same-origin
Cross-Origin-Embedder-Policy: require-corp
```

Without both headers, `window.crossOriginIsolated` is false and the client shows an unsupported
browser message instead of starting with a memory-only database. Static assets and `/api` must
share one origin. A reverse proxy can serve the bundle at `/` and forward `/api` to the Ktor
server:

```nginx
location / {
    add_header Cross-Origin-Opener-Policy "same-origin" always;
    add_header Cross-Origin-Embedder-Policy "require-corp" always;
    try_files $uri $uri/ /index.html;
}

location /api/ {
    proxy_pass http://gainful-server:8080;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
}
```

Keep the API on the same origin in production. Cookie authentication is intentionally not
accepted for cross-origin requests. HTTPS deployments set `Secure` on the session cookies
automatically. The proxy must forward `X-Forwarded-Proto` and its address must be included in
`TRUSTED_PROXIES`; otherwise the server sees an internal HTTP origin and rejects same-origin
Web auth and WebSocket requests.

For an explicit HTTP dev/demo host, set `WEB_COOKIE_SECURE=false`. Do not use that setting for a
public production deployment; use HTTPS and leave the default `true`.

When TLS terminates at a reverse proxy, set `WEB_PUBLIC_ORIGIN` to the public HTTPS origin (for
example `https://app.example.com`) so Web auth and WebSocket Origin checks use the browser-facing
scheme and host. That origin is also accepted by the CORS plugin; `CORS_ALLOWED_ORIGINS` remains
available for any additional browser origins.

## Admin console

The internal admin console lives in `web/admin/` as plain HTML, CSS and ES modules with no npm
build, third-party library or CDN. It is separate from the Compose `:web:app` bundle. The server
build copies `web/admin` into the `admin/` resource package and Ktor serves it at `/admin/`
(`/admin` redirects to `/admin/`) on the same origin as `/api/admin/*`; no Caddy change is
needed. Admin responses and assets are sent with `Cache-Control: no-store`, a restrictive
Content-Security-Policy, and the existing security headers.

Only accounts whose normalized email is listed in `ADMIN_EMAILS` and whose email is verified can
use the console; the allowlist, active session and admin checks run on every request. The console
logs in through the existing `/api/web/auth/login` + `/commit` cookie flow, keeps the access
token only in memory and sends it as a Bearer token on admin API requests, and obtains a new one
through the refresh cookie on 401 or page reload. It never stores tokens in browser storage and
never places identifiers in the URL.

For local development:

```bash
ADMIN_EMAILS=you@example.com WEB_COOKIE_SECURE=false APP_ENV=development ./gradlew :server:app:run
# open http://127.0.0.1:8080/admin/ (API and database setup as in server/README.md)
```

Admin actions are written to `admin_audit_logs` (migration `V15`). See
[server/README.md](../server/README.md) for the endpoint list, scope and deferred capabilities.

## Browser session

The Web client calls dedicated `/api/web/auth/*` endpoints. Login and registration verification
stage a session; the client commits it through `/api/web/auth/commit` only when the account
switch is accepted. Commit sets the short-lived access and rotating refresh tokens as
`HttpOnly`, `SameSite=Strict` cookies. For authentication, only a non-secret session marker is
kept in browser storage. The access token is held in memory for API Bearer requests; on reload the
client obtains a fresh access token through the refresh cookie.

The WebSocket push connection accepts the in-memory bearer token or the same access cookie and
checks the request origin for cookie authentication. Native clients continue to use the existing
Bearer auth endpoints and WebSocket header authentication.

All Web auth, commit, and refresh requests validate `Origin`. The browser session endpoints are only
usable from the app's own origin.

## Session device labels

Web sessions report `platform = "web"`, the browser name as `model`, the operating system as
`osVersion`, and the app version as `appVersion`. The server accepts `web` as a platform. Existing
sessions are not migrated or remapped; they continue to use their stored fields and the legacy
user-agent fallback when a model is missing.

## Market data proxy

Browsers cannot read East Money's cross-origin responses. The Web client sends its existing
market requests to `/api/market/eastmoney`, which forwards only an allowlist of quote, trend,
K-line, batch, and search targets. The proxy is public like the market data it relays and keeps
the upstream host list on the server. Native clients still call East Money directly.

## Local data

- Room 3 uses the official SQLite Web worker backed by OPFS.
- DataStore 1.3 uses browser local storage for the existing protobuf state and receives
  cross-tab updates from the library.
- Account data, including the profile email, username, and nickname, is stored in browser local
  storage and is readable by same-origin scripts. Do not load untrusted third-party scripts on
  the Web origin.
- Avatar bytes are cached in memory for the current tab. They are re-downloaded after a reload.
- Home-screen widgets and camera capture are not available on the Web. CSV export starts a
  browser download; the browser does not report whether the user cancels the save dialog.

The Web client has no service worker or installable PWA shell, so offline use applies while the
page is already open. Background sync is not available; sync runs while the tab is visible.

## Browser support

Use a current desktop browser with WebAssembly GC, WebAssembly threads/shared memory, and OPFS.
Mobile browsers are not a supported target yet. A missing capability should fail at startup
rather than fall back to an in-memory database.

## Known limitations

- Simultaneous token refresh from multiple tabs is not yet serialized across tabs. A refresh race
  can rotate the refresh cookie twice and sign the session out.
- Browser back/forward history and shareable deep links are not mapped to the navigation stack.
- Browser E2E tests are not part of CI yet; the CI job builds the distribution only.
