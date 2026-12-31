# Security Notes

This guide describes how Gainful handles authentication, transport, and local data, including
the limits of those protections.

## Authentication and sessions

- Access tokens are stateless JWTs (`type=access`, `sid`). Refresh tokens rotate on every
  refresh, reuse revokes the session, and sessions have an absolute expiry. Logout revokes the
  refresh session; access tokens remain valid until their short TTL. See
  [api-contract.md](api-contract.md) for the exact session behavior.
- Browser sessions use dedicated `/api/web/auth/*` endpoints. The access and rotating refresh
  tokens are `HttpOnly`, `SameSite=Strict` cookies; for authentication, only a non-secret marker is
  kept in browser storage. The access token is kept in memory for Bearer API calls. All Web auth,
  commit, and refresh requests validate the request origin; WebSocket upgrades using the access
  cookie also validate it, and cookie authentication is rejected across origins. Native Bearer
  clients are unchanged.
- Web account data, including the profile email, username, and nickname, is stored in browser
  local storage for offline use and is readable by any script on the app origin. The Web origin
  must not load untrusted third-party scripts; browser storage is not a secret store.
- An online device's WebSocket is closed with `4401` as soon as its session is revoked or
  expires, but the stateless access token can still authorize ordinary HTTP requests until
  its TTL. This is the same documented trade-off below.
- Production startup fails fast unless an explicit `JWT_SECRET` (at least 32 bytes, not a
  default/example value) is configured. See [server/README.md](../server/README.md).
- Verification codes are six digits, valid for 10 minutes, allow five attempts, and may be
  resent after 60 seconds. Challenge rows store an HMAC, not the plaintext code; the email
  outbox stores an encrypted code payload. See [api-contract.md](api-contract.md).
- Rate limits, request-size limits, CORS/security headers, trusted-proxy handling, and login
  lockouts are documented in [server/README.md](../server/README.md).
- The client failure model (`Failure` / `FailureResponse`) is described in
  [AGENTS.md](../AGENTS.md) and [api-contract.md](api-contract.md).

## Transport

Production traffic is expected to use TLS terminated by a reverse proxy or gateway. Do not
expose the application port directly to the public internet.

### Known issue: Android cleartext traffic

The Android manifest allows cleartext traffic. If `SERVER_BASE_URL` uses HTTP, bearer and
refresh tokens travel without transport encryption. To protect credentials:

1. Serve the API over HTTPS and point `SERVER_BASE_URL` at the HTTPS endpoint.
2. Remove the global cleartext allowance; if local testing needs HTTP, allow it only in debug
   builds and only for the test host.
3. Rotate credentials sent over HTTP on an untrusted network.
4. Add a release check that rejects cleartext HTTP.

## Verification code limits

- Verification-code HMAC and outbox encryption use the JWT secret (`CodeCipher` is constructed
  with `config.jwt.secret`, and `VerificationService` signs with `TokenConfig.secret`). An
  independent OTP secret is recommended.
- `VerificationService.resendCode` does not call `assertCanSend`, so resends are not counted in
  the per-email send window.
- `assertCanSend` is a check-then-insert sequence; concurrent requests can exceed the per-email
  send limit.
- Attempts are capped per challenge (five), but there is no per-email failure cap across
  challenges.

## Uploads

- Avatar uploads are fully decoded and re-encoded to 512×512 JPEG on the server. EXIF metadata and
  appended data are removed; animated PNG/WebP and images over 16,777,216 pixels or 4096 pixels on
  either side are rejected. The client-side crop is a UX optimization, not a security boundary.
- Avatar bytes stay on local disk under `UPLOAD_DIR` through the `FileStorage` abstraction.
  `files` stores metadata, and the current avatar plus the latest 10 historical versions are
  retained per user. The hourly cleanup task prunes older history and removes unreferenced files
  older than 24 hours. `UPLOAD_DIR` must be a persistent volume with backups.
- Avatar history is scoped to the authenticated user. Restoring a version verifies ownership and
  switches the current pointer without copying the file; another user's file id returns `404`.
- `GET /avatars/{filename}` uses versioned URLs with immutable caching and ETag conditional
  requests. If private files are added later, they need ownership checks and short-lived signed
  URLs rather than UUID filenames alone.

## Documented trade-offs

- A revoked session's access token can remain valid until its TTL expires. This is an explicit
  stateless-JWT trade-off, not a bug.
- Local account data is not encrypted with SQLCipher, and there is no biometric or app lock. OS
  sandboxing and device encryption are the baseline.
- The main logout path removes the current account's business data and keeps its registry
  entry; session expiry preserves account data. See
  [local-account-data.md](local-account-data.md).

## Related documents

- [api-contract.md](api-contract.md) — wire contract and session/error semantics
- [local-account-data.md](local-account-data.md) — local account data ownership and lifecycle
