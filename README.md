# Enterprise JWT Authentication System

A production-grade authentication system with React (TypeScript) frontend and Spring Boot backend, featuring JWT access/refresh tokens, role-based access control (RBAC), Redis token blacklisting, and account lockout protection.

---

## Architecture

```
┌─────────────┐        ┌──────────────┐        ┌────────────┐
│   React UI  │──API──▶│  Spring Boot │──JPA──▶│ PostgreSQL │
│  (Vite/TS)  │◀──JWT──│   REST API   │        │            │
└─────────────┘        └──────┬───────┘        └────────────┘
                              │
                              │ Redis
                              ▼
                       ┌──────────────┐
                       │ Token Blackl.│
                       │   (Redis)    │
                       └──────────────┘
```

### JWT Token Flow

1. **Login** → Backend authenticates credentials, returns `accessToken` (30 min) + `refreshToken` (7 days)
2. **Requests** → Frontend attaches `Authorization: Bearer <accessToken>` to every API call
3. **Token Expiry** → Axios interceptor catches 401, uses refresh token to get new access token, retries the request
4. **Logout** → Access token is blacklisted in Redis, refresh token is deleted from DB

---

## Tech Stack

| Layer    | Technology                                           |
|----------|------------------------------------------------------|
| Frontend | React 18, TypeScript, Vite, Tailwind CSS, React Router v6, React Hook Form, Axios |
| Backend  | Spring Boot 3.2, Spring Security 6, Spring Data JPA, Java 17 |
| Database | PostgreSQL 15                                        |
| Cache    | Redis 7 (token blacklist)                            |
| Auth     | JWT (jjwt 0.11.5), BCrypt (strength 12)             |
| Deploy   | Docker, Docker Compose                               |

---

## Quick Start

### Option 1: Docker Compose (recommended)

```bash
# Clone and start all services
cp .env.example .env
docker compose up --build
```

- Frontend: http://localhost:3000
- Backend API: http://localhost:8080/api
- PostgreSQL: localhost:5432
- Redis: localhost:6379

### Option 2: Manual Setup

#### Prerequisites
- Java 17+
- Node.js 18+
- PostgreSQL 15+
- Redis 7+
- Maven 3.8+

#### Database
```bash
# Create the database
psql -U postgres -c "CREATE DATABASE authapp_db;"
psql -U postgres -d authapp_db -f backend/db/init.sql
```

#### Backend
```bash
cd backend
# Set environment variables or edit application.yml
mvn spring-boot:run
```

#### Frontend
```bash
cd frontend
npm install
npm run dev
```

---

## API Endpoints

### Authentication (`/api/auth`)

| Method | Endpoint        | Description            | Auth Required |
|--------|----------------|------------------------|---------------|
| POST   | `/auth/register`| Register new user      | No            |
| POST   | `/auth/login`   | Login, get tokens      | No            |
| POST   | `/auth/refresh` | Refresh access token   | No            |
| POST   | `/auth/logout`  | Blacklist token, logout| Yes           |

### User (`/api`)

| Method | Endpoint        | Description            | Auth Required |
|--------|----------------|------------------------|---------------|
| GET    | `/me`          | Get current user       | Yes           |
| GET    | `/admin/users` | List all users         | ROLE_ADMIN    |

### Request/Response Examples

**Register:**
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"name":"John Doe","email":"john@example.com","password":"Password1!"}'
```

**Login:**
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"john@example.com","password":"Password1!","rememberMe":false}'
```

Response:
```json
{
  "accessToken": "eyJhbGci...",
  "refreshToken": "a1b2c3d4-...",
  "tokenType": "Bearer",
  "user": {
    "id": 1,
    "email": "john@example.com",
    "name": "John Doe",
    "roles": ["ROLE_USER"],
    "createdAt": "2025-01-01T00:00:00"
  }
}
```

**Refresh Token:**
```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"a1b2c3d4-..."}'
```

---

## Security Features

| Feature                              | Implementation                                      |
|--------------------------------------|-----------------------------------------------------|
| Password hashing                     | BCrypt (strength 12)                                |
| Access token                         | JWT, 30 min expiry, stored in memory (not localStorage) |
| Refresh token                        | UUID, 7 day expiry, stored in PostgreSQL            |
| Token blacklist                      | Redis with TTL matching token expiry                |
| Token rotation                       | Old refresh token deleted on new login              |
| Account lockout                      | 5 failed attempts → 30 min lock                    |
| Role-based access control            | ROLE_USER, ROLE_ADMIN, ROLE_MODERATOR               |
| Password validation                  | Min 8 chars, upper, lower, number, special char     |
| XSS prevention                       | Tokens never in localStorage                        |
| CORS                                 | Configured allowedOrigins                           |
| Input validation                     | Frontend (react-hook-form) + Backend (jakarta.validation) |
| Silent token refresh                 | Axios interceptor auto-refreshes on 401             |
| SQL injection prevention             | JPA parameterized queries                           |

---

## Environment Variables

| Variable          | Default     | Description                    |
|-------------------|-------------|--------------------------------|
| `JWT_SECRET`      | (dev key)   | Base64-encoded 256-bit secret  |
| `DB_HOST`         | localhost   | PostgreSQL host                |
| `DB_PORT`         | 5432        | PostgreSQL port                |
| `DB_NAME`         | authapp_db  | Database name                  |
| `DB_USERNAME`     | postgres    | Database username              |
| `DB_PASSWORD`     | postgres    | Database password              |
| `REDIS_HOST`      | localhost   | Redis host                     |
| `REDIS_PORT`      | 6379        | Redis port                     |
| `SERVER_PORT`     | 8080        | Backend server port            |

### Generate a secure JWT secret

```bash
openssl rand -base64 64
```

---

## Project Structure

```
.
├── docker-compose.yml
├── .env.example
├── backend/
│   ├── pom.xml
│   ├── Dockerfile
│   ├── db/init.sql
│   └── src/main/java/com/authapp/
│       ├── AuthApplication.java
│       ├── config/          # Security, CORS, Redis config
│       ├── controller/      # REST endpoints
│       ├── dto/             # Request/Response DTOs
│       ├── entity/          # JPA entities
│       ├── exception/       # Global error handling
│       ├── repository/      # Spring Data repos
│       ├── security/        # JWT filter, UserDetailsService
│       ├── service/         # Business logic
│       └── util/            # Password validator
└── frontend/
    ├── package.json
    ├── Dockerfile
    ├── nginx.conf
    └── src/
        ├── App.tsx
        ├── main.tsx
        ├── components/      # Login, Register, PrivateRoute, RoleBasedRoute
        ├── context/         # AuthContext (global auth state)
        ├── hooks/           # useAuth hook
        ├── pages/           # Dashboard, Admin, 403, 404
        ├── services/        # API client, auth service, token service
        └── types/           # TypeScript interfaces
```

---

## Production Checklist

- [ ] Generate and set a secure `JWT_SECRET` via environment variable
- [ ] Enable HTTPS with TLS certificates (use a reverse proxy like Nginx or Caddy)
- [ ] Switch refresh token storage to HttpOnly cookies
- [ ] Add rate limiting (e.g., Bucket4j, Spring Cloud Gateway)
- [ ] Set up logging and monitoring (ELK, Prometheus + Grafana)
- [ ] Configure database backups and replication
- [ ] Enable Redis persistence (AOF or RDB)
- [ ] Implement email verification after registration
- [ ] Implement password reset flow with email tokens
- [ ] Add 2FA for admin accounts
- [ ] Run a security audit / penetration test
- [ ] Follow Docker security best practices (non-root, minimal images)
