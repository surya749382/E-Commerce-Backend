# Authentication: access tokens, refresh tokens and the 10-minute idle logout

This document describes how sign-in works across the Spring Boot backend (`e-commerce-backend`),
the React store (`e-commerce`) and the Angular store (`e-commerce-angular`).

**In one paragraph:** signing in returns two tokens. The **access token** is a JWT that is valid for
**5 minutes** and goes with every `/api` call. The **refresh token** is a random string that the
frontend trades for a new pair of tokens before the access token runs out. Every trade **rotates**
the refresh token (the old one stops working) and keeps the session alive for another **10 minutes**.
When the user does nothing for **10 minutes** (no mouse, keyboard, scroll or touch), the frontend
signs them out and revokes the session on the server. If the tab is closed, the server ends the
session on its own 10 minutes after the last refresh.

---

## Contents

1. [The two tokens](#1-the-two-tokens)
2. [How the flows work](#2-how-the-flows-work)
3. [API reference](#3-api-reference)
4. [Backend implementation](#4-backend-implementation)
5. [Frontend implementation (React and Angular)](#5-frontend-implementation-react-and-angular)
6. [Configuration and changing the timeouts](#6-configuration-and-changing-the-timeouts)
7. [Edge cases and behaviour you should know about](#7-edge-cases-and-behaviour-you-should-know-about)
8. [Security notes and trade-offs](#8-security-notes-and-trade-offs)
9. [Deploying this change](#9-deploying-this-change)
10. [Testing](#10-testing)
11. [Files changed](#11-files-changed)

---

## 1. The two tokens

|                        | Access token                                         | Refresh token                                                                                       |
| ---------------------- | ---------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| What it is             | Signed JWT (HMAC)                                    | 256-bit random string (base64url, 43 characters)                                                    |
| Sent to                | Every `/api/**` call: `Authorization: Bearer <token>` | Only `POST /auth/refresh` and `POST /auth/logout` (JSON body)                                       |
| Lifetime               | **5 minutes** (`app.jwt.access-token-expiration`)    | **10 minutes after its last use** (`app.jwt.refresh-token-idle-timeout`), at most **24 hours** per sign-in (`app.jwt.session-max-lifetime`) |
| Stored on the server   | No (stateless; checked by signature and expiry)      | Yes, but only its **SHA-256 hash**, in table `refresh_tokens`                                       |
| Can be revoked         | No; it simply expires                                | Yes (logout, idle timeout, reuse detection)                                                         |
| Stored in the browser  | `localStorage["jwt"]` (same key as before)           | `localStorage["refreshToken"]`                                                                      |

Access-token claims:

```json
{
  "sub": "shopper@example.com",
  "email": "shopper@example.com",
  "authorities": "ROLE_CUSTOMER",
  "type": "access",
  "iat": 1793645546,
  "exp": 1793645846
}
```

The `type: "access"` claim is new. Tokens without it (the old 10-day tokens) are rejected, so a
refresh token, or a token issued before this change, can't be used as an access token.

The user's role is read from the database every time a new access token is made. That means a role
change (e.g. promoting someone to admin on the Customers page) takes effect at the user's next
refresh, within 5 minutes, without signing in again.

---

## 2. How the flows work

### 2.1 Sign in

```mermaid
sequenceDiagram
    participant B as Browser (React / Angular)
    participant A as AuthController
    participant R as RefreshTokenService
    participant DB as MySQL

    B->>A: POST /auth/signin {email, password}
    A->>DB: find user, check BCrypt password
    A->>R: createSession(user)
    R->>DB: INSERT refresh_tokens (hash of new token, expires now+10m, session ends now+24h)
    A-->>B: 201 {accessToken, refreshToken, accessTokenExpiresIn: 300, refreshTokenExpiresIn: 600}
    Note over B: localStorage: jwt, refreshToken,<br/>accessTokenExpiresAt, lastActivityAt
```

Sign-up works the same way and also returns both tokens.

### 2.2 Calling the API, and renewing the access token

The frontends renew the access token in two ways:

* **Ahead of time:** a timer runs every 15 seconds, and each request also checks first. When the
  access token has less than 60 seconds left, it is refreshed before the request goes out.
* **On a 401:** if the backend still answers 401 (e.g. the laptop was asleep), the frontend
  refreshes once and repeats the request.

```mermaid
sequenceDiagram
    participant B as Browser
    participant F as JwtValidator (filter)
    participant A as AuthController
    participant DB as MySQL

    B->>F: GET /api/cart/ (Bearer expired-token)
    F-->>B: 401 {"error":"TOKEN_EXPIRED"}
    B->>A: POST /auth/refresh {refreshToken: T1}
    A->>DB: find session by hash(T1), check not revoked / not idle / not past 24h
    A->>DB: UPDATE: tokenHash = hash(T2), previousTokenHash = hash(T1), expiresAt = now+10m
    A-->>B: 200 {accessToken: new, refreshToken: T2, ...}
    B->>F: GET /api/cart/ (Bearer new-token), retried once
    F-->>B: 200 cart
```

Calls that happen at the same time share **one** refresh request. Between tabs, a browser lock
(`navigator.locks`, name `fyndit-token-refresh`) makes sure two tabs never send the same refresh
token. The server would treat that as a stolen token (see 4.4).

### 2.3 The 10-minute idle logout

```mermaid
sequenceDiagram
    participant U as User
    participant B as Browser
    participant A as AuthController

    U->>B: last click at 10:03
    Note over B: every 15s: idle? token about to expire?
    B->>A: 10:04 refresh (not idle yet, token had <60s left)
    B->>A: 10:08 refresh
    Note over B: 10:13, 10 minutes with no activity
    B->>B: clear localStorage, show "You were signed out after 10 minutes of inactivity."
    B->>A: POST /auth/logout {refreshToken}
    A-->>B: 200 (session revoked)
    B->>B: open the sign-in dialog. After signing in, return to the same page
```

If the tab was **closed** at 10:03, nobody refreshes any more. The access token dies at 10:05 and
the session at 10:10 (10 minutes after the 10:00 sign-in). Either way, the session is gone.

Activity in **any tab** of the store counts, because `lastActivityAt` is in `localStorage`, which
all tabs share. Signing out in one tab signs out the others.

---

## 3. API reference

All `/auth/**` endpoints are public. The CORS rules are the same as before (`AppConfig.FRONTEND_ORIGINS`).

### `POST /auth/signup` → `201 Created`

Body: `{ "firstName", "lastName", "email", "password" }`. Response: see *Token response* below.
`400` if the email is already registered.

### `POST /auth/signin` → `201 Created`

Body: `{ "email": "...", "password": "..." }`. Response: see *Token response* below.
A wrong email or password returns `401 BAD_CREDENTIALS`, with the same message for both cases so
the form can't be used to find out which emails have accounts.

### `POST /auth/refresh` → `200 OK`

Body: `{ "refreshToken": "..." }`. Response: a new *Token response*. **The refresh token you sent
stops working**, so store the new one. Any `401` here means the session is over: clear the tokens
and show the sign-in screen.

### `POST /auth/logout` → `200 OK`

Body: `{ "refreshToken": "..." }` (optional). Revokes the session. Always returns
`{"message":"Logged out","status":true}`, even for an unknown or already-revoked token, so clients
don't need to check first. The access token stays valid until it expires (at most 5 minutes), so
clients delete it too.

### Token response

```json
{
  "accessToken": "eyJhbGciOi...",
  "refreshToken": "q3Jk8n0-Vb6...",
  "tokenType": "Bearer",
  "accessTokenExpiresIn": 300,
  "refreshTokenExpiresIn": 600,
  "jwt": "eyJhbGciOi...",
  "message": "Login Success"
}
```

* `accessTokenExpiresIn` / `refreshTokenExpiresIn` are in **seconds**. `refreshTokenExpiresIn` is
  how long the session lives if it is not refreshed (the idle timeout, capped by the 24-hour limit).
* `jwt` holds the same value as `accessToken`. It is kept so a frontend build from before this
  change can still sign in.

### Error responses

Every authentication failure is a `401` with the usual `{message, status}` shape plus an `error` code:

```json
{ "message": "Access token has expired", "status": false, "error": "TOKEN_EXPIRED" }
```

| `error`                   | Returned by                 | Meaning                                                              | Client should                              |
| ------------------------- | --------------------------- | -------------------------------------------------------------------- | ------------------------------------------ |
| `AUTHENTICATION_REQUIRED` | protected `/api/**`         | No access token was sent                                             | refresh if it has a session, else sign in  |
| `TOKEN_EXPIRED`           | protected `/api/**`         | Access token expired                                                 | refresh, then retry once                   |
| `TOKEN_INVALID`           | protected `/api/**`         | Malformed, tampered with, or an old token without `type: access`     | refresh, then retry once                   |
| `BAD_CREDENTIALS`         | `/auth/signin`              | Wrong email or password                                              | show the message                           |
| `REFRESH_TOKEN_INVALID`   | `/auth/refresh`             | Missing or unknown refresh token                                     | sign in again                              |
| `REFRESH_TOKEN_REUSED`    | `/auth/refresh`             | An already-used refresh token was sent again; the session was revoked | sign in again                              |
| `SESSION_REVOKED`         | `/auth/refresh`             | The session was logged out (or revoked after reuse)                 | sign in again                              |
| `SESSION_EXPIRED`         | `/auth/refresh`             | No refresh for 10 minutes, or past the 24-hour limit                 | sign in again                              |

A signed-in user who isn't an admin calling `/api/admin/**` still gets `403 Forbidden`, as before.
Public endpoints (`GET /api/products/**`, `/auth/**`) ignore a bad or expired token instead of
rejecting the request.

---

## 4. Backend implementation

### 4.1 Components

| File | Responsibility |
| ---- | -------------- |
| `config/JwtProperties.java` | Reads `app.jwt.*`: secret, access-token lifetime, idle timeout, session max lifetime. Every value has a default. |
| `config/JwtProvider.java` | Creates access tokens (`generateAccessToken(User)`) and checks them (`parseAccessToken`), including the `type` claim. `getEmailFromToken` accepts a raw token or a `Bearer ...` header, so existing controllers work unchanged. |
| `config/JwtValidator.java` | Servlet filter. A valid token signs the request in. An expired or invalid one only records why (`TOKEN_EXPIRED` / `TOKEN_INVALID`) and lets the request continue, so public endpoints still work. Skips `/auth/**`. |
| `config/RestAuthenticationEntryPoint.java` | Writes the JSON `401` when a protected endpoint is called without a valid token, using the recorded reason. |
| `config/AuthErrorCode.java` | The `error` codes and their messages. |
| `config/AppConfig.java` | Security filter chain (now in lambda DSL): stateless; `/auth/**` and `GET /api/products/**` public; `/api/admin/**` needs `ROLE_ADMIN`; the rest of `/api/**` needs a token. **HTTP Basic and form login are off.** |
| `model/RefreshToken.java` | One row per sign-in (a *session*), rotated in place. See 4.2. |
| `repository/RefreshTokenRepository.java` | Lookup by current or previous hash, and bulk delete of dead sessions. |
| `service/RefreshTokenService.java` | `createSession`, `rotate` (refresh), `revoke` (logout), hourly clean-up. |
| `controller/AuthController.java` | `/auth/signup`, `/auth/signin`, `/auth/refresh`, `/auth/logout`. |
| `response/AuthResponse.java`, `response/AuthErrorResponse.java`, `request/RefreshTokenRequest.java` | Request and response bodies. |
| `exception/TokenRefreshException.java`, `exception/GlobalExceptionHandler.java` | Turn refresh, sign-in and JWT errors into `401` with an `error` code. |
| `ECommerceApplication.java` | `@EnableScheduling` for the hourly clean-up. |

### 4.2 The `refresh_tokens` table

Created automatically by `spring.jpa.hibernate.ddl-auto=update`. Each row is one sign-in on one
browser, and its token hash changes on every refresh.

| Column | Meaning |
| ------ | ------- |
| `id` | Primary key |
| `token_hash` | SHA-256 (hex) of the refresh token the client holds now. Unique. |
| `previous_token_hash` | Hash of the token it replaced, used to detect reuse |
| `user_id` | The user (FK to `user.user_id`) |
| `created_at` | When the user signed in |
| `last_used_at` | Last sign-in or refresh |
| `expires_at` | **Idle expiry:** `last_used_at + 10 min`, never later than `session_expires_at` |
| `session_expires_at` | **Absolute expiry:** `created_at + 24 h` |
| `revoked` | Set by logout or reuse detection |
| `version` | Optimistic lock: two refreshes of the same row at once → the second gets `401` |

Equivalent SQL, if you manage the schema yourself:

```sql
CREATE TABLE refresh_tokens (
  id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  token_hash          VARCHAR(64)  NOT NULL UNIQUE,
  previous_token_hash VARCHAR(64),
  user_id             BIGINT       NOT NULL,
  created_at          DATETIME(6),
  last_used_at        DATETIME(6),
  expires_at          DATETIME(6)  NOT NULL,
  session_expires_at  DATETIME(6)  NOT NULL,
  revoked             BIT(1)       NOT NULL,
  version             BIGINT,
  INDEX idx_refresh_tokens_previous_hash (previous_token_hash),
  INDEX idx_refresh_tokens_expires_at (expires_at),
  CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES user (user_id)
);
```

**Clean-up:** `RefreshTokenService.deleteUnusableSessions()` runs one minute after start-up and then
every hour (`app.jwt.cleanup-interval`). It deletes rows that are idle-expired, past 24 hours, or revoked.

### 4.3 Refresh, step by step (`RefreshTokenService.rotate`)

1. Hash the token that was sent and look for a session whose `token_hash` matches.
2. **No match:** if some session's `previous_token_hash` matches, the token was already used once,
   so someone has a copy. Revoke that session and answer `REFRESH_TOKEN_REUSED`. Otherwise answer
   `REFRESH_TOKEN_INVALID`.
3. **Revoked:** `SESSION_REVOKED`.
4. **`now >= expires_at`** (10 idle minutes) **or `now >= session_expires_at`** (24 h): `SESSION_EXPIRED`.
5. Otherwise generate a new token, set `previous_token_hash = old hash`, `token_hash = new hash`,
   `last_used_at = now`, `expires_at = min(now + 10 min, session_expires_at)`, and return the new token.
   The controller then issues a fresh access token with the user's **current** role.

Step 2's revocation must be saved even though an exception follows, hence
`@Transactional(noRollbackFor = TokenRefreshException.class)`.

### 4.4 Why rotation and reuse detection

Say an attacker copies a refresh token. Whoever uses it first gets a new token, and the old one is
now the session's `previous_token_hash`. When the other party (the real user or the attacker) tries
the old one, the server sees the reuse and revokes the session. That kills the token the first
party just received too. A stolen refresh token therefore works at most once before both sides are
signed out, and the server logs a warning:

```
WARN ... RefreshTokenService : Refresh token reuse detected for user x@y.com (session 42); session revoked
```

### 4.5 Other backend changes

* **Sign-in errors** now return `401 {"error":"BAD_CREDENTIALS","message":"Invalid email or password"}`.
  Before, "unknown email" and "wrong password" gave different messages and went through Spring's
  default error handling.
* **Expired or invalid tokens** on protected endpoints now return a JSON `401` with a code. Before,
  the filter threw an exception, so the client couldn't tell "expired, please refresh" from other errors.
* **HTTP Basic and form login were turned off.** With them, a client could call `/api/**` with the
  password on every request, which would bypass the short tokens and the idle logout entirely.
* The JWT secret can now be set with `app.jwt.secret`. It defaults to the old built-in key, so
  nothing breaks if you don't set it.

---

## 5. Frontend implementation (React and Angular)

Both stores follow the same design. The idle logic runs in the browser because only the browser
knows whether the user is moving the mouse or typing.

### 5.1 What is stored (`localStorage`)

| Key | Value |
| --- | ----- |
| `jwt` | Access token (same key as before, so existing "am I signed in?" checks keep working) |
| `refreshToken` | Refresh token |
| `accessTokenExpiresAt` | `Date.now() + accessTokenExpiresIn * 1000`, measured on the browser's clock so a wrong system clock doesn't matter |
| `lastActivityAt` | Last mouse, keyboard, scroll, wheel or touch event (written at most every 5 seconds) |

Sign-out calls `localStorage.clear()`, the same as before.

### 5.2 React (`e-commerce/src`)

| File | Responsibility |
| ---- | -------------- |
| `config/authStorage.js` | The keys above, `IDLE_TIMEOUT_MS` (10 min), `REFRESH_BEFORE_EXPIRY_MS` (60 s), `startSession`, `saveTokens`, `markActivity`, `isIdleTimedOut`, `accessTokenExpiresSoon`. |
| `config/apiConfig.js` | `api` (signed-in calls) and `publicApi` (public calls). The `api` request interceptor ends an idle session or refreshes first; the response interceptor refreshes once on `401` and retries. Also `refreshTokens()` (one shared request plus a cross-tab lock), `endSession(reason)`, and the `auth:session-ended` window event. |
| `auth/useSessionTimeout.js` | Used once in `App.js`. Tracks activity, runs the 15-second check, and listens for `auth:session-ended` (resets Redux auth, shows a toast, opens `/login`) and for sign-outs in other tabs. |
| `redux/Auth/Action.js` | Sign-in and sign-up store both tokens via `startSession`. `getUser` uses `api`, so it refreshes automatically. `logout` calls `endSession("logout")`, which revokes the session on the server. |
| `customer/components/navigation/Navigation.jsx` | Goes "back to the previous page" only after a **sign-in**. Before, it also did this on sign-out, which would have closed the sign-in dialog the idle logout opens. |
| `config/apiConfig.test.js` | Jest tests for the refresh and idle behaviour (see 10). |

### 5.3 Angular (`e-commerce-angular/src/app`)

| File | Responsibility |
| ---- | -------------- |
| `core/api.config.ts` | Storage keys, `IDLE_TIMEOUT_MS`, `REFRESH_BEFORE_EXPIRY_MS`. |
| `core/services/token.service.ts` | Token storage, `startSession`, `validAccessToken()` (idle check plus early refresh), `refresh()` (one shared request plus a cross-tab lock), `endSession(reason)`, `sessionEnded` stream, `accessToken` signal. Uses its own `HttpClient` built on `HttpBackend`, so refresh and logout calls skip the interceptor. |
| `core/auth.interceptor.ts` | Adds the token, refreshes early, and on `401` refreshes once and retries. An idle session fails the request with a 401 saying "You were signed out after 10 minutes of inactivity." |
| `core/services/auth.service.ts` | `jwt` is now `TokenService.accessToken` (read-only signal). Login and register call `startSession`, and `logout()` revokes the session. Clears `user` whenever the session ends. |
| `core/services/session-timeout.service.ts` | Activity tracking, the 15-second check, cross-tab sync. When the session ends because of inactivity or a refused refresh: empty the cart, show a toast, then navigate to `/` and then `/login` with `state.from` set to the old URL, so the navigation returns there after sign-in. |
| `core/models.ts` | `AuthResponse` includes the new fields. |
| `app.config.ts` | `provideAppInitializer(() => inject(SessionTimeoutService).start())`. |

### 5.4 What the user sees

| Situation | React | Angular |
| --------- | ----- | ------- |
| 10 minutes without activity | Toast "You were signed out after 10 minutes of inactivity." and the sign-in dialog opens. After sign-in: back to the same page. | Same (PrimeNG toast). Closing the dialog leaves the user on the home page. |
| Backend refused a refresh (e.g. revoked) | Toast "Your session has expired. Please sign in again." and the sign-in dialog | Same |
| Clicks **Log out** | Signed out silently, as before | Same, and goes to the home page as before |
| In the admin panel | The admin panel shows its own "Sign in to continue" screen | Same |
| Another tab signs out | This tab shows as signed out too | Same |
| Backend unreachable during a refresh | Stays signed in; tries again on the next check | Same |

---

## 6. Configuration and changing the timeouts

Backend (`application.properties`, all optional, defaults shown):

```properties
app.jwt.access-token-expiration=5m        # access token lifetime
app.jwt.refresh-token-idle-timeout=10m    # server ends a session not refreshed for this long
app.jwt.session-max-lifetime=24h          # hard cap on one sign-in
app.jwt.cleanup-interval=PT1H             # how often dead sessions are deleted
# app.jwt.secret=<32+ random characters>  # set in production; changing it signs everyone out
```

**To change the 10-minute idle logout, change all three:**

1. Backend: `app.jwt.refresh-token-idle-timeout`
2. React: `IDLE_TIMEOUT_MS` in `e-commerce/src/config/authStorage.js`
3. Angular: `IDLE_TIMEOUT_MS` in `e-commerce-angular/src/app/core/api.config.ts`

While a tab is open, the frontend value decides when the user is signed out. The backend value
decides how long a closed tab's session survives. Keep `access-token-expiration` well below the idle
timeout (the frontends refresh 60 seconds before it ends).

---

## 7. Edge cases and behaviour you should know about

* **Razorpay payments.** Paying takes the user to Razorpay's page, and that time counts as idle.
  If they spend more than 10 minutes there, they come back signed out. The sign-in dialog opens on
  top, and after they sign in, both stores return to `/payments/:orderId?razorpay_payment_id=...`.
  That page then records the payment and places the order, so nothing is lost; the user just signs
  in once more.
* **Laptop sleep / background tabs.** Browsers slow down timers in background tabs, so a hidden tab
  may sign out up to about a minute late. When the tab becomes visible again it checks immediately,
  and any activity after the timeout signs the user out rather than reviving the session.
* **Several tabs.** They share the tokens and the activity time. Only one tab refreshes at a time
  (Web Locks API; older browsers without it fall back to one shared request per tab).
* **Server restart or network error.** A refresh that fails without a response from the server
  doesn't sign anyone out; it tries again on the next check.
* **After logout, the access token still works until it expires** (at most 5 minutes). That's the
  price of stateless JWTs. The frontends delete it immediately, so only a copy made earlier could
  use it. Lower `access-token-expiration` if that window is too long.
* **Role changes** take effect at the next refresh (within 5 minutes). Before, users had to sign in again.
* **24-hour cap.** Even a constantly active user signs in again after 24 hours.

---

## 8. Security notes and trade-offs

* **Refresh tokens are stored hashed** (SHA-256). A leaked database dump can't be used to take over
  sessions. The tokens have 256 bits of randomness, so a fast unsalted hash is appropriate.
* **Tokens are in `localStorage`**, as the JWT was before. Any script running on the store's pages
  (an XSS bug, a compromised npm package) could read them. The safer setup is an `HttpOnly`,
  `Secure`, `SameSite` cookie for the refresh token, but the deployed store
  (`fyndit-topaz.vercel.app`) and the API are on different sites, where browsers increasingly block
  such cookies. Short access tokens, rotation and reuse detection limit the damage instead.
* **Set `app.jwt.secret`** to a long random value in production. The built-in default is in source control.
* **Use HTTPS** in production; tokens in transit are as good as passwords.

---

## 9. Deploying this change

1. Deploy the backend. The `refresh_tokens` table is created on start-up (`ddl-auto=update`), or
   use the SQL in 4.2.
2. Deploy both frontends.
3. **Everyone who is signed in will be asked to sign in once.** Their old 10-day token has no
   `type: access` claim and is rejected. The frontends then show "Your session has expired" and the
   sign-in dialog.
4. Old frontend builds still work against the new backend (they read `jwt` from the response), but
   they don't refresh tokens, so they sign the user out after 5 minutes. Deploy the frontends soon
   after the backend.

---

## 10. Testing

### Automated

**Backend unit tests** (no database needed):

```bash
./mvnw test -Dtest=JwtProviderTest,RefreshTokenServiceTest
```

`JwtProviderTest` covers the token claims, expiry, the wrong key, and old tokens without a type.
`RefreshTokenServiceTest` covers hashing, rotation, the idle timeout, the 24-hour cap, reuse
revoking the session, and logout. (The pre-existing `ECommerceApplicationTests` is in package
`com.japider...` instead of `com.jspider...` and needs MySQL, so it fails on its own. That is unrelated to this change.)

**React tests** (`src/config/apiConfig.test.js`) cover: sending the token, refreshing early, one
refresh for parallel calls, refresh and retry on 401, a refused refresh signing out, a network
error *not* signing out, the idle logout revoking the session, and dropping old tokens.
The project's Jest setup has problems that predate this change:
`src/setupTests.js` imports `@testing-library/jest-dom`, which isn't installed; Jest 27 can't
load axios 1.x or react-router 7 through their package `exports`; and its jsdom lacks `TextEncoder`.
To run the tests (auth, profile and admin product form) without changing the project:

```bash
printf '%s\n' "const { TextEncoder, TextDecoder } = require('util');" \
  "Object.assign(global, { TextEncoder, TextDecoder });" > /tmp/jest-setup.js
CI=true npx react-scripts test --watchAll=false \
  --setupFilesAfterEnv /tmp/jest-setup.js \
  --moduleNameMapper '{"^axios$":"axios/dist/browser/axios.cjs","^react-router-dom$":"<rootDir>/node_modules/react-router-dom/dist/index.js","^react-router$":"<rootDir>/node_modules/react-router/dist/development/index.js","^react-router/dom$":"<rootDir>/node_modules/react-router/dist/development/dom-export.js"}' \
  src/config src/customer/components/Profile src/admin
```

**Angular:** the project has no test runner configured. `npx tsc -p tsconfig.app.json --noEmit`
type-checks it. The interceptor and services were also exercised against Angular's
`HttpTestingController` outside the repo (same scenarios as the React tests, plus the session-timeout
service and `AuthService`).

### Manually, with short timeouts

Start the backend with tiny lifetimes and watch the browser's Network tab:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments="--app.jwt.access-token-expiration=90s --app.jwt.refresh-token-idle-timeout=2m"
```

and temporarily set `IDLE_TIMEOUT_MS = 60 * 1000` in the frontend. (Keep the access token longer
than the 60-second refresh margin, or the frontend will refresh on every check.) Then check:

1. Sign in: the response has `accessToken` and `refreshToken`; `localStorage` has all four keys.
2. Keep moving the mouse: about every 30–45 seconds there's a `POST /auth/refresh`, and the
   `refreshToken` value changes each time.
3. Stop touching the page for a minute: a toast appears, `POST /auth/logout` is sent,
   `localStorage` is empty, and the sign-in dialog opens. Sign in: you're back on the same page.
4. Open two tabs, sign out in one: the other shows as signed out.
5. Copy a `refreshToken`, let the page refresh once, then send the copied token with curl:
   `401 REFRESH_TOKEN_REUSED`, and the browser is signed out at its next refresh.

```bash
curl -s -X POST localhost:8181/auth/refresh -H "Content-Type: application/json" \
     -d '{"refreshToken":"<copied token>"}'
```

---

## 11. Files changed

**Backend** (`e-commerce-backend`)

* New: `config/JwtProperties.java`, `config/AuthErrorCode.java`, `config/RestAuthenticationEntryPoint.java`,
  `model/RefreshToken.java`, `repository/RefreshTokenRepository.java`, `service/RefreshTokenService.java`,
  `request/RefreshTokenRequest.java`, `response/AuthErrorResponse.java`, `exception/TokenRefreshException.java`,
  tests `config/JwtProviderTest.java`, `service/RefreshTokenServiceTest.java`, this document
* Changed: `config/AppConfig.java`, `config/JwtConstant.java`, `config/JwtProvider.java`,
  `config/JwtValidator.java`, `controller/AuthController.java`, `response/AuthResponse.java`,
  `exception/GlobalExceptionHandler.java`, `ECommerceApplication.java`,
  `resources/application-sample.properties`

**React** (`e-commerce/src`)

* New: `config/authStorage.js`, `auth/useSessionTimeout.js`, `config/apiConfig.test.js`
* Changed: `config/apiConfig.js`, `redux/Auth/Action.js`, `App.js`, `customer/components/navigation/Navigation.jsx`

**Angular** (`e-commerce-angular/src/app`)

* New: `core/services/token.service.ts`, `core/services/session-timeout.service.ts`
* Changed: `core/api.config.ts`, `core/auth.interceptor.ts`, `core/models.ts`,
  `core/services/auth.service.ts`, `app.config.ts`
