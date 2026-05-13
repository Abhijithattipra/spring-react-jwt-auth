# Authentication Flow Documentation

## Authentication Overview

This project uses **JWT (JSON Web Token) based stateless authentication** with:

- **Access Token** — short-lived, used for API requests
- **Refresh Token** — long-lived, used to get new access tokens
- **Token Blacklist (Redis)** — invalidates tokens on logout
- **Account Locking** — locks after 5 failed login attempts

---

## High-Level Architecture

```
┌────────────────────────────────────────────────────────────────────────┐
│                          AUTHENTICATION SYSTEM                          │
├────────────────────────────────────────────────────────────────────────┤
│                                                                        │
│  ┌──────────┐        ┌──────────────┐        ┌────────────────────┐  │
│  │ FRONTEND │◄──────►│   BACKEND    │◄──────►│   DATA STORES      │  │
│  │ (React)  │  HTTP  │ (Spring Boot)│        │                    │  │
│  │          │        │              │        │  ┌──────────────┐  │  │
│  │ Stores:  │        │  JWT Filter  │        │  │ PostgreSQL   │  │  │
│  │ • Access │        │  AuthService │        │  │ • Users      │  │  │
│  │   Token  │        │  JwtUtil     │        │  │ • Roles      │  │  │
│  │   (RAM)  │        │              │        │  │ • Refresh    │  │  │
│  │ • Refresh│        │              │        │  │   Tokens     │  │  │
│  │   Token  │        │              │        │  └──────────────┘  │  │
│  │  (session│        │              │        │  ┌──────────────┐  │  │
│  │  Storage)│        │              │        │  │ Redis        │  │  │
│  └──────────┘        └──────────────┘        │  │ • Blacklisted│  │  │
│                                              │  │   Tokens     │  │  │
│                                              │  └──────────────┘  │  │
│                                              └────────────────────┘  │
└────────────────────────────────────────────────────────────────────────┘
```

---

## Flow 1: REGISTRATION

```
┌──────────┐                    ┌──────────────┐                ┌────────────┐
│ FRONTEND │                    │   BACKEND    │                │ PostgreSQL │
└─────┬────┘                    └──────┬───────┘                └─────┬──────┘
      │                                │                              │
      │  POST /api/auth/register       │                              │
      │  {name, email, password}       │                              │
      │───────────────────────────────►│                              │
      │                                │                              │
      │                                │  1. Check: email exists?     │
      │                                │─────────────────────────────►│
      │                                │◄─────────────────────────────│
      │                                │                              │
      │                                │  2. Validate password        │
      │                                │     (min 8 chars, etc.)      │
      │                                │                              │
      │                                │  3. Hash password (BCrypt)   │
      │                                │     "password123" →          │
      │                                │     "$2a$12$xK8f..."         │
      │                                │                              │
      │                                │  4. Assign ROLE_USER         │
      │                                │                              │
      │                                │  5. Save user to DB          │
      │                                │─────────────────────────────►│
      │                                │                              │
      │  200: "User registered         │                              │
      │        successfully!"          │                              │
      │◄───────────────────────────────│                              │
      │                                │                              │
```

### What happens to the password:

```
User types: "MyP@ssw0rd!"
                │
                ▼
    PasswordValidator.validate()    ← checks strength rules
                │
                ▼
    BCryptPasswordEncoder.encode()  ← hashes with salt (cost=12)
                │
                ▼
    Stored in DB: "$2a$12$LJ3m5..." ← original password NEVER stored
```

---

## Flow 2: LOGIN

```
┌──────────┐              ┌──────────────┐          ┌────────┐    ┌───────┐
│ FRONTEND │              │   BACKEND    │          │Postgres│    │ Redis │
└─────┬────┘              └──────┬───────┘          └───┬────┘    └───┬───┘
      │                          │                      │             │
      │ POST /api/auth/login     │                      │             │
      │ {email, password}        │                      │             │
      │─────────────────────────►│                      │             │
      │                          │                      │             │
      │                          │  1. Check if locked  │             │
      │                          │─────────────────────►│             │
      │                          │                      │             │
      │                          │  2. Authenticate     │             │
      │                          │  (compare BCrypt     │             │
      │                          │   hash with input)   │             │
      │                          │                      │             │
      │                          │  ─── IF SUCCESS ───  │             │
      │                          │                      │             │
      │                          │  3. Reset failed     │             │
      │                          │     attempts to 0    │             │
      │                          │─────────────────────►│             │
      │                          │                      │             │
      │                          │  4. Generate         │             │
      │                          │     Access Token     │             │
      │                          │     (JWT, HS256)     │             │
      │                          │                      │             │
      │                          │  5. Create Refresh   │             │
      │                          │     Token (UUID)     │             │
      │                          │─────────────────────►│             │
      │                          │                      │             │
      │  200: {accessToken,      │                      │             │
      │        refreshToken,     │                      │             │
      │        user{...}}        │                      │             │
      │◄─────────────────────────│                      │             │
      │                          │                      │             │
      │  Store accessToken       │                      │             │
      │  in memory (JS var)      │                      │             │
      │                          │                      │             │
      │  Store refreshToken      │                      │             │
      │  in sessionStorage       │                      │             │
      │                          │                      │             │
```

### JWT Access Token structure:

```
eyJhbGciOiJIUzI1NiJ9.eyJyb2xlcyI6WyJST0xFX1VTRVIiXSwic3ViIjoiam9obkBleGFtcGxlLmNvbSIsImlhdCI6MTcxNTEyMDAwMCwiZXhwIjoxNzE1MTIzNjAwfQ.signature

┌─────────────┐  ┌──────────────────────────────┐  ┌───────────┐
│   HEADER    │  │          PAYLOAD             │  │ SIGNATURE │
│ {           │  │ {                            │  │           │
│  alg:HS256  │  │  roles: ["ROLE_USER"],       │  │  HMAC of  │
│ }           │  │  sub: "john@example.com",    │  │  header + │
│             │  │  iat: 1715120000,            │  │  payload  │
│             │  │  exp: 1715123600             │  │  using    │
│             │  │ }                            │  │  secret   │
└─────────────┘  └──────────────────────────────┘  └───────────┘
```

---

## Flow 3: ACCESSING PROTECTED ENDPOINTS

```
┌──────────┐              ┌────────────────────────────────────┐     ┌───────┐
│ FRONTEND │              │            BACKEND                 │     │ Redis │
└─────┬────┘              │  ┌─────────────┐  ┌────────────┐  │     └───┬───┘
      │                   │  │ JWT Filter  │  │ Controller │  │         │
      │                   │  └──────┬──────┘  └─────┬──────┘  │         │
      │                   │         │               │          │         │
      │  GET /api/me      │         │               │          │         │
      │  Authorization:   │         │               │          │         │
      │  Bearer eyJ...    │         │               │          │         │
      │──────────────────────────►  │               │          │         │
      │                   │         │               │          │         │
      │                   │   1. Extract token      │          │         │
      │                   │      from header        │          │         │
      │                   │         │               │          │         │
      │                   │   2. Is it blacklisted? │          │         │
      │                   │         │───────────────────────────────────►│
      │                   │         │◄──────────────────────────────────│
      │                   │         │  (No)         │          │         │
      │                   │         │               │          │         │
      │                   │   3. Extract email      │          │         │
      │                   │      from token         │          │         │
      │                   │         │               │          │         │
      │                   │   4. Validate:          │          │         │
      │                   │      • Signature OK?    │          │         │
      │                   │      • Not expired?     │          │         │
      │                   │      • User exists?     │          │         │
      │                   │         │               │          │         │
      │                   │   5. Set Authentication │          │         │
      │                   │      in SecurityContext │          │         │
      │                   │         │               │          │         │
      │                   │         │──────────────►│          │         │
      │                   │         │               │ Process  │         │
      │                   │         │               │ request  │         │
      │                   │         │◄──────────────│          │         │
      │  200: {user data} │         │               │          │         │
      │◄──────────────────────────  │               │          │         │
      │                   │         │               │          │         │
```

The JWT Filter runs on **EVERY request** (except `/api/auth/**` which are public).

---

## Flow 4: TOKEN REFRESH (Silent)

```
┌──────────────────┐              ┌──────────────┐          ┌────────┐
│    FRONTEND      │              │   BACKEND    │          │Postgres│
│ (Axios Interceptor)             └──────┬───────┘          └───┬────┘
└─────────┬────────┘                     │                      │
          │                              │                      │
          │  Any API call returns 401    │                      │
          │  (access token expired)      │                      │
          │                              │                      │
          │  ┌─────────────────────┐     │                      │
          │  │ Interceptor catches │     │                      │
          │  │ 401 automatically   │     │                      │
          │  └──────────┬──────────┘     │                      │
          │             │                │                      │
          │  POST /api/auth/refresh      │                      │
          │  {refreshToken: "a1b2..."}   │                      │
          │─────────────────────────────►│                      │
          │                              │                      │
          │                              │  1. Find token in DB │
          │                              │─────────────────────►│
          │                              │                      │
          │                              │  2. Check not expired│
          │                              │                      │
          │                              │  3. Generate NEW     │
          │                              │     access token     │
          │                              │                      │
          │  200: {accessToken: "new.."} │                      │
          │◄─────────────────────────────│                      │
          │                              │                      │
          │  Store new access token      │                      │
          │  in memory                   │                      │
          │                              │                      │
          │  RETRY original request      │                      │
          │  with new token              │                      │
          │─────────────────────────────►│                      │
          │                              │                      │
```

**Key feature:** If multiple API calls fail with 401 simultaneously, the interceptor queues them and only refreshes once, then retries all queued requests.

---

## Flow 5: LOGOUT

```
┌──────────┐              ┌──────────────┐          ┌────────┐    ┌───────┐
│ FRONTEND │              │   BACKEND    │          │Postgres│    │ Redis │
└─────┬────┘              └──────┬───────┘          └───┬────┘    └───┬───┘
      │                          │                      │             │
      │ POST /api/auth/logout    │                      │             │
      │ Authorization: Bearer x  │                      │             │
      │─────────────────────────►│                      │             │
      │                          │                      │             │
      │                          │  1. Blacklist access │             │
      │                          │     token in Redis   │             │
      │                          │     (TTL = token     │             │
      │                          │      expiration)     │             │
      │                          │────────────────────────────────────►│
      │                          │                      │             │
      │                          │  2. Delete refresh   │             │
      │                          │     token from DB    │             │
      │                          │─────────────────────►│             │
      │                          │                      │             │
      │  200: "Logged out"       │                      │             │
      │◄─────────────────────────│                      │             │
      │                          │                      │             │
      │  3. Clear tokens from    │                      │             │
      │     memory & session     │                      │             │
      │     storage (frontend)   │                      │             │
      │                          │                      │             │
```

**Why Redis for blacklist?** Access tokens are stateless — the server can't "revoke" them. So on logout, the token is stored in Redis. Every request checks Redis first. The entry auto-expires when the token would have expired anyway.

---

## Flow 6: ACCOUNT LOCKING (Brute Force Protection)

```
┌──────────┐              ┌──────────────┐          ┌────────┐
│ ATTACKER │              │   BACKEND    │          │Postgres│
└─────┬────┘              └──────┬───────┘          └───┬────┘
      │                          │                      │
      │  Login (wrong password)  │                      │
      │─────────────────────────►│  failedAttempts = 1  │
      │  401 ◄───────────────────│─────────────────────►│
      │                          │                      │
      │  Login (wrong password)  │                      │
      │─────────────────────────►│  failedAttempts = 2  │
      │  401 ◄───────────────────│─────────────────────►│
      │                          │                      │
      │  ... (attempts 3, 4)     │                      │
      │                          │                      │
      │  Login (wrong password)  │                      │
      │─────────────────────────►│  failedAttempts = 5  │
      │                          │  LOCK ACCOUNT!       │
      │                          │  lockTime = now()    │
      │  401 ◄───────────────────│─────────────────────►│
      │                          │                      │
      │  Login (even correct!)   │                      │
      │─────────────────────────►│  Account is locked!  │
      │  401 ◄───────────────────│                      │
      │                          │                      │
      │                          │                      │
      │  ─── AFTER 30 MINUTES ── │                      │
      │                          │                      │
      │  Login (correct password)│                      │
      │─────────────────────────►│  Unlock + reset      │
      │  200 ◄───────────────────│  attempts to 0       │
      │                          │─────────────────────►│
```

---

## Security Configuration — What's Public vs Protected

```
┌────────────────────────────────────────────────────────────────┐
│                    URL ACCESS RULES                            │
│                  (SecurityConfig.java)                         │
├────────────────────────────────────────────────────────────────┤
│                                                                │
│  /api/auth/**          →  PUBLIC (no token needed)             │
│    • /api/auth/register                                        │
│    • /api/auth/login                                           │
│    • /api/auth/refresh                                         │
│    • /api/auth/logout                                          │
│                                                                │
│  /api/admin/**         →  ADMIN ROLE only                      │
│    • /api/admin/users                                          │
│                                                                │
│  /api/moderator/**     →  ADMIN or MODERATOR role              │
│                                                                │
│  Everything else       →  AUTHENTICATED (any valid token)      │
│    • /api/me                                                   │
│                                                                │
├────────────────────────────────────────────────────────────────┤
│  Session: STATELESS (no server-side sessions)                  │
│  CSRF: Disabled (not needed for JWT-based APIs)                │
│  Password hashing: BCrypt with cost factor 12                  │
└────────────────────────────────────────────────────────────────┘
```

---

## Frontend Token Storage Strategy

```
┌────────────────────────────────────────────────────────────┐
│              TOKEN STORAGE (Security Focused)              │
├────────────────────────────────────────────────────────────┤
│                                                            │
│  ACCESS TOKEN                                              │
│  ┌──────────────────────────────────────────┐              │
│  │  Stored in: JavaScript variable (RAM)    │              │
│  │  Why: XSS can't read JS variables        │              │
│  │  Lifetime: Short (minutes/hours)         │              │
│  │  Lost on: Page refresh (by design!)      │              │
│  └──────────────────────────────────────────┘              │
│                                                            │
│  REFRESH TOKEN                                             │
│  ┌──────────────────────────────────────────┐              │
│  │  Stored in: sessionStorage               │              │
│  │  Why: Survives page refresh within tab   │              │
│  │  Lifetime: Long (days/weeks)             │              │
│  │  Lost on: Tab/browser close              │              │
│  └──────────────────────────────────────────┘              │
│                                                            │
│  WHY NOT localStorage?                                     │
│  • localStorage is accessible to any JS on the page        │
│  • If XSS happens, attacker steals tokens permanently      │
│  • sessionStorage is slightly safer (tab-scoped)           │
│  • In-memory is safest (but lost on refresh)               │
│                                                            │
└────────────────────────────────────────────────────────────┘
```

---

## Complete Request Lifecycle (Putting It All Together)

```
User clicks "Dashboard"
        │
        ▼
┌─────────────────────┐
│ Frontend: api.get() │
│ Axios interceptor   │
│ adds Bearer token   │
└──────────┬──────────┘
           │
           ▼
┌─────────────────────────────────────────────────┐
│              SPRING SECURITY FILTER CHAIN        │
│                                                  │
│  Request → CORS Filter                           │
│               │                                  │
│               ▼                                  │
│         JWT Auth Filter                          │
│          │                                       │
│          ├── No token? → skip (allow public URLs)│
│          ├── Blacklisted? → skip (treat as 401)  │
│          ├── Expired? → skip (treat as 401)      │
│          └── Valid? → Set SecurityContext ✓      │
│               │                                  │
│               ▼                                  │
│         Authorization Check                      │
│          │                                       │
│          ├── /api/auth/** → permitAll ✓          │
│          ├── /api/admin/** → hasRole(ADMIN)?     │
│          └── other → isAuthenticated?            │
│               │                                  │
│               ▼                                  │
│         Controller handles request               │
│               │                                  │
│               ▼                                  │
│         Response sent back                       │
└─────────────────────────────────────────────────┘
           │
           ▼
┌─────────────────────────┐
│ Frontend receives data  │
│ OR                      │
│ 401 → interceptor       │
│ refreshes token & retry │
└─────────────────────────┘
```

---

## Summary Table

| Component         | Technology           | Purpose                                      |
|-------------------|----------------------|----------------------------------------------|
| Password hashing  | BCrypt (cost 12)     | Secure one-way password storage              |
| Access token      | JWT (HS256)          | Stateless authentication for API calls       |
| Refresh token     | UUID (stored in DB)  | Get new access tokens without re-login       |
| Token blacklist   | Redis (with TTL)     | Invalidate tokens on logout                  |
| Account locking   | DB fields            | Block brute force (5 attempts → 30 min lock) |
| Frontend storage  | RAM + sessionStorage | Minimize XSS attack surface                  |
| Auto-refresh      | Axios interceptor    | Seamless UX when access token expires        |

---

# Deep Dive: BCrypt, JWT Signature & Role-Based Access Control

---

## 1. How BCrypt Works (Password Hashing)

### The Problem It Solves

```
BAD: Storing passwords as plain text
┌──────────────────────────────┐
│ users table                  │
│ email              password  │
│ john@ex.com        MyP@ss123 │  ← If DB is hacked, all passwords exposed!
└──────────────────────────────┘

GOOD: Storing passwords as BCrypt hash
┌────────────────────────────────────────────────────────────────┐
│ users table                                                    │
│ email              password                                    │
│ john@ex.com        $2a$12$LJ3m5XyGq8K2Z1vN...                  │  ← Useless to attacker
└────────────────────────────────────────────────────────────────┘
```

### How BCrypt Hashes a Password

```
Input: "MyP@ssw0rd!"
            │
            ▼
┌───────────────────────────────────────────┐
│           BCrypt Algorithm                │
│                                           │
│  1. Generate random SALT                  │
│     salt = "LJ3m5XyGq8K2Z1vN"             │
│                                           │
│  2. Combine password + salt               │
│     "MyP@ssw0rd!" + "LJ3m5XyGq8K2Z1vN"    │
│                                           │
│  3. Hash 2^12 = 4096 times (cost=12)      │
│     hash(hash(hash(...))) × 4096          │
│                                           │
│  4. Output final hash                     │
│                                           │
└───────────────────────────────────────────┘
            │
            ▼
Output: "$2a$12$LJ3m5XyGq8K2Z1vNrFk8XOYjHgF3b7KcQwPmN..."

 ┌───┐ ┌──┐ ┌──────────────────┐ ┌─────────────────────────┐
 │$2a│ │12│ │ Salt (22 chars)  │ │ Hash (31 chars)         │
 └───┘ └──┘ └──────────────────┘ └─────────────────────────┘
   │    │           │                        │
   │    │           │                        └─ The actual hashed value
   │    │           └─ Random salt (unique per user)
   │    └─ Cost factor (2^12 = 4096 iterations)
   └─ BCrypt version identifier
```

### How Login Verification Works

```
User types: "MyP@ssw0rd!"
                    ┌──────────────────────────────────────────┐
                    │          BCrypt.matches()                │
                    │                                          │
Stored in DB:       │  1. Extract salt from stored hash        │
"$2a$12$LJ3m..."    │     → "LJ3m5XyGq8K2Z1vN"                 │
       │            │                                          │
       │            │  2. Hash input with SAME salt, SAME cost │
       ▼            │     BCrypt("MyP@ssw0rd!", salt, 12)      │
  ┌─────────┐       │           │                              │
  │ Compare │◄──────│           ▼                              │
  │ hashes  │       │     "$2a$12$LJ3m5..." (new hash)         │
  └────┬────┘       │                                          │
       │            └──────────────────────────────────────────┘
       │
       ├── Match? → ✓ Password correct
       └── No match? → ✗ Wrong password
```

### Why BCrypt is Secure

```
┌────────────────────────────────────────────────────────────┐
│  WHY ATTACKERS CAN'T REVERSE IT                            │
├────────────────────────────────────────────────────────────┤
│                                                            │
│  1. ONE-WAY FUNCTION                                       │
│     Hash → Password is mathematically impossible           │
│     (like turning a cake back into eggs and flour)         │
│                                                            │
│  2. SALT prevents rainbow table attacks                    │
│     Same password → DIFFERENT hash for each user           │
│     "password123" → "$2a$12$ABC..." (user 1)               │
│     "password123" → "$2a$12$XYZ..." (user 2)               │
│     Attacker can't pre-compute a lookup table              │
│                                                            │
│  3. COST FACTOR makes brute force slow                     │
│     Cost 12 = 4096 iterations per guess                    │
│     Attacker trying 1 billion passwords:                   │
│       MD5:    ~ 5 seconds                                  │
│       BCrypt: ~ 50 YEARS                                   │
│                                                            │
└────────────────────────────────────────────────────────────┘
```

---

## 2. How JWT Signature Prevents Tampering

### JWT Structure

A JWT has 3 parts separated by dots:

```
eyJhbGciOiJIUzI1NiJ9.eyJyb2xlcyI6WyJST0xFX1VTRVIiXSwic3ViIjoiam9obkBleC5jb20ifQ.7f3KxS2QmVn...

Part 1              Part 2                                      Part 3
HEADER              PAYLOAD                                     SIGNATURE
(base64)            (base64)                                    (HMAC)
```

### What's Inside (Decoded)

```
HEADER (base64 decode):
{
  "alg": "HS256"          ← Algorithm used for signing
}

PAYLOAD (base64 decode):
{
  "roles": ["ROLE_USER"], ← User's roles
  "sub": "john@ex.com",   ← Subject (email)
  "iat": 1715120000,      ← Issued at (timestamp)
  "exp": 1715123600       ← Expires at (timestamp)
}

SIGNATURE:
  HMAC-SHA256(
    base64(header) + "." + base64(payload),
    SECRET_KEY    ← only server knows this!
  )
```

### How Signature Prevents Tampering

```
SCENARIO: Attacker tries to change their role from USER to ADMIN

┌─────────────────────────────────────────────────────────────────┐
│  ORIGINAL TOKEN (legitimate)                                    │
│                                                                 │
│  Payload: {"roles":["ROLE_USER"], "sub":"attacker@ex.com"}      │
│  Signature: HMAC(header.payload, SECRET) = "abc123..."          │
└─────────────────────────────────────────────────────────────────┘
                              │
                    Attacker modifies payload:
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│  TAMPERED TOKEN                                                 │
│                                                                 │
│  Payload: {"roles":["ROLE_ADMIN"], "sub":"attacker@ex.com"}     │
│  Signature: "abc123..." (old signature, doesn't match!)         │
└─────────────────────────────────────────────────────────────────┘
                              │
                    Server verifies:
                              │
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│  SERVER VERIFICATION                                            │
│                                                                 │
│  1. Takes header + modified payload                             │
│  2. Computes: HMAC(header.newPayload, SECRET) = "xyz789..."     │
│  3. Compares with token's signature: "abc123..."                │
│                                                                 │
│  "xyz789..." ≠ "abc123..."  →  SIGNATURE MISMATCH!              │
│                                                                 │
│  Result: 401 Unauthorized ✗                                     │
└─────────────────────────────────────────────────────────────────┘
```

### Why the Attacker Can't Forge a New Signature

```
┌──────────────────────────────────────────────────────┐
│                                                      │
│  To create a valid signature, you need:              │
│                                                      │
│    HMAC-SHA256(data, SECRET_KEY)                     │
│                          │                           │
│                          │                           │
│            Only the server knows this!               │
│            (stored in environment variable)          │
│                                                      │
│  Without SECRET_KEY:                                 │
│  • Can't create valid signatures                     │
│  • Can't modify tokens                               │
│  • Can READ the payload (it's just base64)           │
│    but can't CHANGE it                               │
│                                                      │
└──────────────────────────────────────────────────────┘
```

### Your Project's Signing Flow

```
┌─────────────────────────────────────────────────────────────┐
│  JwtUtil.java — Token Generation                            │
│                                                             │
│  SECRET_KEY (from env: JWT_SECRET)                          │
│       │                                                     │
│       ▼                                                     │
│  Base64.decode(secret)  →  byte[]                           │
│       │                                                     │
│       ▼                                                     │
│  Keys.hmacShaKeyFor(bytes)  →  HMAC Key                     │
│       │                                                     │
│       ▼                                                     │
│  Jwts.builder()                                             │
│    .setClaims({roles: [...]})                               │
│    .setSubject("john@ex.com")                               │
│    .setExpiration(now + 1 hour)                             │
│    .signWith(key, HS256)       ←── Creates the signature    │
│    .compact()                                               │
│       │                                                     │
│       ▼                                                     │
│  "eyJ...header.eyJ...payload.signature"                     │
└─────────────────────────────────────────────────────────────┘
```

### Token Validation Flow

```
┌─────────────────────────────────────────────────────────────┐
│  JwtUtil.java — Token Validation                            │
│                                                             │
│  Incoming token: "eyJ...header.eyJ...payload.signature"     │
│       │                                                     │
│       ▼                                                     │
│  Jwts.parserBuilder()                                       │
│    .setSigningKey(key)          ← Same secret key           │
│    .build()                                                 │
│    .parseClaimsJws(token)       ← Verifies signature!       │
│       │                                                     │
│       ├── Signature invalid → throws SignatureException     │
│       ├── Token expired    → throws ExpiredJwtException     │
│       └── All good         → returns Claims object          │
│                                                             │
│  Then: username.equals(userDetails.username)                │
│        && !isExpired                                        │
│       │                                                     │
│       └── true → Token is valid ✓                           │
└─────────────────────────────────────────────────────────────┘
```

---

## 3. Role-Based Access Control (RBAC)

### Data Model

```
┌─────────────────┐       ┌──────────────────┐       ┌─────────────────┐
│     users       │       │   user_roles     │       │     roles       │
├─────────────────┤       ├──────────────────┤       ├─────────────────┤
│ id          PK  │──┐    │ user_id      FK  │    ┌──│ id          PK  │
│ email           │  └───►│ role_id      FK  │◄───┘  │ name            │
│ name            │       └──────────────────┘       │ (ROLE_USER,     │
│ password        │                                  │  ROLE_ADMIN,    │
│ ...             │        Many-to-Many              │  ROLE_MODERATOR)│
└─────────────────┘                                  └─────────────────┘

Example:
  User "john" → [ROLE_USER]
  User "admin" → [ROLE_ADMIN, ROLE_USER]
```

### How Roles Are Enforced (3 Layers)

```
┌────────────────────────────────────────────────────────────────────┐
│                   LAYER 1: URL-BASED (SecurityConfig)              │
│                                                                    │
│  .requestMatchers("/api/auth/**").permitAll()                      │
│  .requestMatchers("/api/admin/**").hasRole("ADMIN")                │
│  .requestMatchers("/api/moderator/**").hasAnyRole("ADMIN","MOD")   │
│  .anyRequest().authenticated()                                     │
│                                                                    │
│  Applied BEFORE the request reaches the controller                 │
└────────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌────────────────────────────────────────────────────────────────────┐
│                   LAYER 2: METHOD-BASED (@PreAuthorize)            │
│                                                                    │
│  @PreAuthorize("hasRole('ADMIN')")                                 │
│  public ResponseEntity<List<UserResponse>> getAllUsers()           │
│                                                                    │
│  Applied at the controller method level (finer control)            │
└────────────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌────────────────────────────────────────────────────────────────────┐
│                   LAYER 3: JWT CONTAINS ROLES                      │
│                                                                    │
│  Token payload: {"roles": ["ROLE_USER"], "sub": "john@ex.com"}     │
│                                                                    │
│  JWT Filter extracts roles → creates GrantedAuthority objects      │
│  → Spring Security uses them for authorization checks              │
└────────────────────────────────────────────────────────────────────┘
```

### Request Flow with Role Check

```
GET /api/admin/users
Authorization: Bearer eyJ... (token with ROLE_USER)

┌─────────────────────────────────────────────────────────────┐
│                                                             │
│  Step 1: JWT Filter                                         │
│  ├── Extract token → valid ✓                                │
│  ├── Extract roles → ["ROLE_USER"]                          │
│  └── Set SecurityContext with authorities: [ROLE_USER]      │
│                                                             │
│  Step 2: URL Authorization                                  │
│  ├── URL matches "/api/admin/**"                            │
│  ├── Rule: hasRole("ADMIN")                                 │
│  ├── User has: [ROLE_USER]                                  │
│  └── ROLE_ADMIN not found → 403 FORBIDDEN ✗                 │
│                                                             │
│  Request NEVER reaches the controller!                      │
│                                                             │
└─────────────────────────────────────────────────────────────┘


GET /api/admin/users
Authorization: Bearer eyJ... (token with ROLE_ADMIN)

┌─────────────────────────────────────────────────────────────┐
│                                                             │
│  Step 1: JWT Filter                                         │
│  ├── Extract token → valid ✓                                │
│  ├── Extract roles → ["ROLE_ADMIN"]                         │
│  └── Set SecurityContext with authorities: [ROLE_ADMIN]     │
│                                                             │
│  Step 2: URL Authorization                                  │
│  ├── URL matches "/api/admin/**"                            │
│  ├── Rule: hasRole("ADMIN")                                 │
│  ├── User has: [ROLE_ADMIN]                                 │
│  └── ROLE_ADMIN found → ALLOWED ✓                           │
│                                                             │
│  Step 3: @PreAuthorize("hasRole('ADMIN')") → passes ✓       │
│                                                             │
│  Step 4: Controller returns list of all users               │
│                                                             │
└─────────────────────────────────────────────────────────────┘
```

### Access Matrix

| Endpoint         | ROLE_USER | ROLE_MODERATOR | ROLE_ADMIN |
|------------------|-----------|----------------|------------|
| /api/auth/*      | ✓ (all)   | ✓ (all)        | ✓ (all)    |
| /api/me          | ✓         | ✓              | ✓          |
| /api/moderator/* | ✗ 403     | ✓              | ✓          |
| /api/admin/users | ✗ 403     | ✗ 403          | ✓          |

---

## Putting It All Together — The Complete Security Picture

```
┌──────────────────────────────────────────────────────────────────────┐
│                    SECURITY LAYERS IN YOUR PROJECT                   │
├──────────────────────────────────────────────────────────────────────┤
│                                                                      │
│  LAYER 1: PASSWORD SECURITY                                          │
│  ┌────────────────────────────────────────────────────┐              │
│  │ • Validation rules (min 8 chars, complexity)       │              │
│  │ • BCrypt hashing (cost 12, unique salt per user)   │              │
│  │ • Original password never stored anywhere          │              │
│  └────────────────────────────────────────────────────┘              │
│                                                                      │
│  LAYER 2: BRUTE FORCE PROTECTION                                     │
│  ┌────────────────────────────────────────────────────┐              │
│  │ • 5 failed attempts → account locked 30 minutes    │              │
│  │ • Auto-unlock after lock duration passes           │              │
│  └────────────────────────────────────────────────────┘              │
│                                                                      │
│  LAYER 3: TOKEN SECURITY                                             │
│  ┌────────────────────────────────────────────────────┐              │
│  │ • Access token: short-lived, signed with HMAC      │              │
│  │ • Refresh token: long-lived, stored in DB          │              │
│  │ • Blacklist on logout (Redis)                      │              │
│  │ • Tamper-proof (signature verification)            │              │
│  └────────────────────────────────────────────────────┘              │
│                                                                      │
│  LAYER 4: AUTHORIZATION                                              │
│  ┌────────────────────────────────────────────────────┐              │
│  │ • URL-level rules (SecurityConfig)                 │              │
│  │ • Method-level rules (@PreAuthorize)               │              │
│  │ • Roles embedded in JWT                            │              │
│  └────────────────────────────────────────────────────┘              │
│                                                                      │
│  LAYER 5: FRONTEND SECURITY                                          │
│  ┌────────────────────────────────────────────────────┐              │
│  │ • Access token in memory only (XSS protection)     │              │
│  │ • Auto-refresh with interceptor                    │              │
│  │ • Route guards (PrivateRoute, RoleBasedRoute)      │              │
│  │ • Redirect to /login when unauthenticated          │              │
│  └────────────────────────────────────────────────────┘              │
│                                                                      │
└──────────────────────────────────────────────────────────────────────┘
```
