# Security Notes

This guide describes how Gainful handles authentication, transport, and local data, including
the limits of those protections.

## Authentication and sessions

- Access tokens are stateless JWTs (`type=access`, `sid`). Refresh tokens rotate on every
  refresh, reuse revokes the session, and sessions have an absolute expiry. Logout revokes the
  refresh session; access tokens remain valid until their short TTL. See
  [api-contract.md](api-contract.md) for the exact session behavior.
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
