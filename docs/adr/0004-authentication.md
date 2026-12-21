# 4. Passwordless email login with short access tokens and rotating refresh tokens

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

Tenants and landlords use Rentora a few times a year (move-in, rent, move-out), so they will forget passwords. Accounts protect evidence and money records, so a stolen session matters. The API is stateless and may run as several instances.

## Decision

**Login with a one-time email code (OTP).**
- `POST /api/v1/auth/otp/request` always answers `202`, whether or not the email has an account, so the endpoint can't be used to discover who uses Rentora. The first successful login creates the account.
- Codes are 6 digits from `SecureRandom`, valid for 10 minutes, single-use, and a new request cancels the previous code.
- Codes are stored only as `HMAC-SHA256(pepper, email:code)`. A 6-digit code has just a million possibilities, so a plain hash could be reversed instantly if the database leaked; the pepper lives outside the database.
- At most 5 wrong guesses per code. The challenge row is locked while checking, so parallel requests can't sneak in extra guesses.
- Redis rate limits: code requests per email and per IP, and verification attempts per IP. Email addresses are hashed before being used as Redis keys.

**Sessions.**
- **Access token:** a JWT signed with HS256, valid for 15 minutes, sent as `Authorization: Bearer`. Kept in memory by the web app, never in `localStorage`.
- **Refresh token:** 256 random bits in an `HttpOnly` cookie scoped to `/api/v1/auth`, valid for 30 days. Only its SHA-256 hash is stored.
- **Rotation:** every refresh returns a new refresh token and retires the old one. Each login starts a token *family*. If a retired token is presented again more than 30 seconds after it was rotated, someone has a copy, so the whole family is revoked and that device must log in again. Within those 30 seconds the old token still works (once more per request), because two refreshes racing from the same browser, or a reload that dropped the response carrying the new cookie, are normal. *(Amended in M4 after browser testing showed real logouts from this race.)*
- Refresh and logout also require the header `X-Rentora-Client: web`. Browsers can't add custom headers to cross-site requests without a CORS preflight, which our CORS policy rejects, so this blocks cross-site request forgery on the cookie endpoints.

## Consequences

- No passwords to store, reset or leak.
- Logging in depends on email delivery; Mailpit stands in locally.
- The 30-second grace window means a stolen token replayed within that window isn't detected. The window is short, and the token is only reachable by code that can already read the cookie jar.
- In production, the web app will proxy `/api` through its own domain (M4), so the refresh cookie stays first-party.
- HS256 uses one shared secret. If other services ever need to verify tokens, switch to an asymmetric key (RS256/EdDSA) and publish a JWKS.
