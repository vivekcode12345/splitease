# ADR 0003: Token strategy — in-memory access tokens, rotating refresh cookies

## Context

The v1.1 frontend stored the JWT in `localStorage`. Any XSS flaw could read
that token and impersonate the user from anywhere until it expired (24
hours), and there was no way to revoke a session server-side. This ADR
records the move to short-lived access tokens kept only in memory plus
rotating, server-tracked refresh tokens delivered in an `httpOnly` cookie.

## Decision

- **Access token:** HS256 JWT, 15 minutes (`app.jwt.expiration=900000`),
  returned in the login/register/refresh JSON body exactly as before and
  held only in a module-level variable in the browser. Never persisted to
  `localStorage` or `sessionStorage`; any legacy `splitease_token` key is
  deleted on load, and the session is restored via the refresh cookie.
- **Refresh token:** 256 bits from `SecureRandom`, base64url-encoded. Only
  its SHA-256 hash is stored (`refresh_tokens` table, V8), with a 7-day
  expiry, the issuing family id, user agent, and IP. It is delivered as an
  `httpOnly` cookie scoped to `Path=/api/auth; SameSite=Lax`, `Secure` when
  `app.security.cookie-secure=true` (the production default; disabled only
  for local HTTP development).
- **Rotation and reuse detection:** every refresh revokes the presented
  token, links it to its successor via `replaced_by_id`, and issues a new
  token in the same family — all under a pessimistic row lock, so parallel
  refreshes with the same cookie cannot mint two valid successors. Presenting
  an already-rotated token more than 10 seconds after rotation is treated as
  theft: the whole family is revoked (`401 TOKEN_REUSE_DETECTED`). Within
  the 10-second grace window the answer is `409 REFRESH_IN_PROGRESS` with no
  revocation, so multi-tab races do not log the user out; the client retries
  the refresh once. The family revocation commits before the error is
  returned (the rotation service returns an outcome; the controller maps it
  to the HTTP error outside the transaction that committed the revoke).
- **Logout:** `POST /auth/logout` revokes the presented token's family and
  clears the cookie; `POST /auth/logout-all` (authenticated) revokes every
  family of the user. `POST /auth/change-password` revokes all families too.
- **CSRF:** cookie-authenticated endpoints (`/auth/refresh`, `/auth/logout`)
  require `X-Requested-With: splitease` and a JSON content type, otherwise
  `403 CSRF_CHECK_FAILED`. A cross-site form cannot set that custom header,
  and `SameSite=Lax` additionally withholds the cookie on cross-site POSTs.
  CORS stays restricted to configured origins with credentials allowed only
  for those origins.
- **Same-origin `/api`:** because the cookie is first-party, the frontend
  calls the relative `/api` path by default. Vite dev-proxies `/api` to
  `localhost:8080`, Docker nginx proxies `/api/` to the backend service, and
  a Vercel-style deployment can rewrite `/api` to the backend — the browser
  only ever talks to one origin, so no cross-site cookie configuration is
  needed. `VITE_API_BASE_URL` remains an override.

## Alternatives considered

- **Keep the JWT in `localStorage`:** simplest, and safe from CSRF, but any
  XSS reads the token directly. Rejected — this was the motivation for the
  change. (In-memory tokens are still readable by XSS in the page context,
  but only until expiry, they cannot be exfiltrated from storage after the
  tab closes, and the refresh cookie that mints new ones is `httpOnly`.)
- **Server-side sessions:** opaque session ids with all state in the
  database. Gives instant revocation and smaller clients, but every request
  needs a session lookup and the API becomes stateful per instance without
  a shared store. The refresh-token table already provides revocation where
  it matters (session lifetime is bounded by refresh rotation), so the stateless
  15-minute access token keeps request authentication cheap.
- **Cross-site cookies (`SameSite=None; Secure`) with the API on its own
  domain:** works from separate frontend/backend origins, but is brittle
  across browsers and embeds, widens the CSRF surface, and forces the
  frontend origin into CORS credential rules. Rejected in favour of the
  same-origin `/api` design, which degrades gracefully behind any proxy.
- **Refresh token in `localStorage`:** defeats the purpose; rejected.
- **No reuse detection (rotation only):** simpler, but a stolen token used
  after the victim refreshes would go unnoticed. The family revoke on reuse
  turns silent theft into a loud, safe logout for everyone holding that
  family's tokens.

## Consequences and known limitations

- Sessions survive page reloads through the refresh cookie; closing the tab
  discards the access token, as intended.
- Access tokens cannot be revoked before their 15-minute expiry — logout
  and password changes take effect for the *next* refresh. This is the
  standard trade-off of stateless access tokens and is why the lifetime is
  short.
- The design assumes the frontend is served from the same origin as `/api`
  (dev proxy, nginx, or platform rewrites). Pointing `VITE_API_BASE_URL` at
  a cross-site backend requires that backend to be deployed with
  `SameSite=None` cookies, which this codebase does not do — that
  configuration is a deliberate non-goal for now.
- `Secure` cookies require HTTPS in production; local HTTP development sets
  `app.security.cookie-secure=false` (dev profile and the docker-compose
  default), and `Strict-Transport-Security` is only emitted when that
  property is true.
- Passwordless recovery, email verification, and MFA remain unimplemented;
  password changes require the current password.
- Tokens, cookies, and passwords are never logged; only SHA-256 hashes of
  refresh tokens are stored, and a scheduled job deletes tokens expired for
  more than a day.
