# SplitEase

SplitEase helps groups track shared expenses, understand balances, and settle up with fewer payments.

## Badges

[![CI](https://github.com/vivekcode12345/splitease/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/vivekcode12345/splitease/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-blue)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen)
![React 19](https://img.shields.io/badge/React-19-61DAFB)
![MySQL 8](https://img.shields.io/badge/MySQL-8-4479A1)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

## Key features

- Create groups and invite members with a code.
- Track expenses split equally, by exact amount, or by percentage.
- Edit expenses with optimistic version checks; only the creator or a group admin may edit.
- Review member balances and spending by category.
- Record settlements and view payment history.
- Search, filter (category, payer, date range, amount range), sort, and paginate expenses and settlements.
- Export filtered expenses to CSV (streamed, formula-injection protected, max 10,000 rows).
- Leave a group, or — as an admin — remove members and change roles, once the member's balance is settled.
- Review a per-group activity feed recording expense, settlement, and membership events.
- Generate fewer suggested payments with a greedy min-cash-flow heuristic.
- Serialize money writes within each group and prevent duplicate POST submissions with optional UUID idempotency keys.
- Use JWT authentication for the REST API: a 15-minute access token kept in browser memory, renewed by a rotating refresh token in an `httpOnly` cookie.

## Screenshots

Add screenshots to `docs/screenshots/`:

| Dashboard | Add expense | Settle up |
| --- | --- | --- |
| ![Dashboard screenshot](docs/screenshots/dashboard.png) | ![Add expense screenshot](docs/screenshots/add-expense.png) | ![Settle up screenshot](docs/screenshots/settle-up.png) |

## Tech stack

| Area | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA |
| Database | MySQL 8, Flyway migrations |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS |
| API docs | springdoc-openapi, Swagger UI |
| Testing | JUnit 5, Mockito, Testcontainers, Vitest, React Testing Library |
| Build and CI | Maven Wrapper, npm, GitHub Actions, Docker Compose |

## Project metrics

Measured source, test, coverage, endpoint, migration, and benchmark results are documented in [docs/METRICS.md](docs/METRICS.md), with reproduction commands.

## Architecture

```mermaid
flowchart LR
    Browser[React frontend] -->|JSON over HTTP| API[REST API]
    API --> Controllers[Spring MVC controllers]
    Controllers --> Services[Business services]
    Services --> Repositories[Spring Data repositories]
    Repositories --> DB[(MySQL)]
```

## How debt simplification works

Balances are netted so each member is represented as a single amount: positive means they are owed money, and negative means they owe money. The service repeatedly matches the largest remaining debtor with the largest remaining creditor, transfers the smaller outstanding amount, and puts any non-zero remainder back into its max-heap.

This is a **greedy min-cash-flow heuristic**, not a guarantee of a globally optimal solution. For example, if Alice owes ₹700, Bob owes ₹300, Carol is owed ₹600, and Dan is owed ₹400, the suggestions are:

1. Alice pays Carol ₹600.
2. Bob pays Dan ₹300.
3. Alice pays Dan ₹100.

For `n` active balances, the heap matching takes `O(n log n)` time and `O(n)` auxiliary space. Computing the raw pairwise-debt baseline also takes `O(m)` time and space for `m` expense/settlement debt entries.

## Data model

```mermaid
erDiagram
    USERS {
        bigint id PK
        string name
        string email UK
        string password_hash
    }
    EXPENSE_GROUPS {
        bigint id PK
        string name
        string invite_code UK
        bigint created_by FK
    }
    GROUP_MEMBERS {
        bigint id PK
        bigint group_id FK
        bigint user_id FK
        string role
    }
    EXPENSES {
        bigint id PK
        bigint group_id FK
        bigint paid_by FK
        bigint created_by FK
        bigint updated_by FK
        decimal total_amount
        string split_type
        bigint version
    }
    EXPENSE_SPLITS {
        bigint id PK
        bigint expense_id FK
        bigint user_id FK
        decimal owed_amount
        decimal percentage
    }
    SETTLEMENTS {
        bigint id PK
        bigint group_id FK
        bigint payer_id FK
        bigint payee_id FK
        decimal amount
    }
    IDEMPOTENCY_KEYS {
        bigint id PK
        bigint user_id FK
        string idempotency_key
        string endpoint
        string request_hash
        json response_body
        timestamp created_at
    }
    ACTIVITY_LOG {
        bigint id PK
        bigint group_id FK
        bigint actor_id FK
        string type
        string entity_type
        bigint entity_id
        string summary
        timestamp created_at
    }
    REFRESH_TOKENS {
        bigint id PK
        bigint user_id FK
        string family_id
        string token_hash
        timestamp created_at
        timestamp expires_at
        timestamp revoked_at
        bigint replaced_by_id
    }

    USERS ||--o{ EXPENSE_GROUPS : creates
    EXPENSE_GROUPS ||--o{ GROUP_MEMBERS : has
    USERS ||--o{ GROUP_MEMBERS : joins
    EXPENSE_GROUPS ||--o{ EXPENSES : contains
    USERS ||--o{ EXPENSES : pays
    USERS ||--o{ EXPENSES : creates
    USERS ||--o{ EXPENSES : updates
    EXPENSES ||--|{ EXPENSE_SPLITS : has
    USERS ||--o{ EXPENSE_SPLITS : owes
    EXPENSE_GROUPS ||--o{ SETTLEMENTS : contains
    USERS ||--o{ SETTLEMENTS : pays
    USERS ||--o{ SETTLEMENTS : receives
    USERS ||--o{ IDEMPOTENCY_KEYS : owns
    EXPENSE_GROUPS ||--o{ ACTIVITY_LOG : records
    USERS ||--o{ ACTIVITY_LOG : acts
    USERS ||--o{ REFRESH_TOKENS : owns
```

## API overview

All routes below are under the `/api` context path. Protected routes require `Authorization: Bearer <JWT>`.

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/auth/register` | Register (password min. 10 characters), return a 15-minute access token, and set the refresh-token cookie |
| `POST` | `/api/auth/login` | Authenticate, return an access token, and set the refresh-token cookie |
| `POST` | `/api/auth/refresh` | Rotate the refresh-token cookie (`X-Requested-With: splitease` + JSON required) and return a new access token; reuse after the 10s grace window revokes the token family (`401 TOKEN_REUSE_DETECTED`) |
| `POST` | `/api/auth/logout` | Revoke the current token family and clear the cookie |
| `POST` | `/api/auth/logout-all` | Authenticated: revoke every token family for the user |
| `POST` | `/api/auth/change-password` | Authenticated: change password (current password required, min. 10 characters) and revoke all sessions |
| `GET` | `/api/auth/me` | Get the authenticated user |
| `GET`, `POST` | `/api/v1/groups` | List the user's groups or create a group |
| `POST` | `/api/v1/groups/join` | Join a group using an invite code |
| `GET` | `/api/v1/groups/{groupId}` | Get group details and members |
| `GET` | `/api/v1/groups/{groupId}/expenses` | List expenses in a `{content, page, size, totalElements, totalPages}` envelope. Params: `page` (0), `size` (20, max 100), `sort` (`createdAt`\|`totalAmount`\|`description`, default `createdAt,desc`), `q`, `category`, `paidBy`, `from`, `to`, `minAmount`, `maxAmount`. Invalid params return `400 INVALID_QUERY_PARAM` |
| `POST` | `/api/v1/groups/{groupId}/expenses` | Create an expense; optional `Idempotency-Key: <UUID>` replays matching requests |
| `PUT` | `/api/v1/groups/{groupId}/expenses/{expenseId}` | Edit as creator/admin using the loaded `version`; returns updated metadata, stale versions return 409 |
| `DELETE` | `/api/v1/groups/{groupId}/expenses/{expenseId}` | Delete an expense as its creator or a group admin |
| `GET` | `/api/v1/groups/{groupId}/expenses/export.csv` | Stream filtered expenses as CSV (same filters, no pagination, max 10,000 rows); cells starting with `= + - @` are neutralized |
| `GET` | `/api/v1/groups/{groupId}/balances` | Read member balances and category totals |
| `GET` | `/api/v1/groups/{groupId}/balances/simplify` | Get simplified payment suggestions |
| `GET` | `/api/v1/groups/{groupId}/settlements` | List settlements in the same paginated envelope (`page`, `size`) |
| `POST` | `/api/v1/groups/{groupId}/settlements` | Record a settlement; optional `Idempotency-Key: <UUID>` replays matching requests |
| `DELETE` | `/api/v1/groups/{groupId}/members/me` | Leave the group; requires a settled balance (`409 BALANCE_NOT_SETTLED`, `409 LAST_ADMIN`, `409 LAST_MEMBER`) |
| `DELETE` | `/api/v1/groups/{groupId}/members/{userId}` | Admin removes a settled member; same 409 rules |
| `PUT` | `/api/v1/groups/{groupId}/members/{userId}/role` | Admin changes a member's role to `ADMIN` or `MEMBER`; last admin cannot be demoted while other members exist |
| `GET` | `/api/v1/groups/{groupId}/activity` | Paginated activity feed, newest first (members only) |

Swagger UI is available at [`http://localhost:8080/api/swagger-ui.html`](http://localhost:8080/api/swagger-ui.html) when the backend runs with the `dev` profile. API docs are disabled by default.

## Run with Docker

1. Create a root environment file: `cp .env.example .env`.
2. Replace the example passwords and JWT secret in `.env`; keep `JWT_SECRET` at least 32 bytes.
3. Start the stack: `docker compose up --build -d`.

The frontend is served at `http://localhost`. The backend API is at `http://localhost:8080/api`.

## Run locally without Docker

Install Java 21, Node.js, npm, and MySQL 8. Start MySQL and create the `splitease_v2` database. Copy `.env.example` to `.env`, set your local database credentials, and change `DB_URL` from host `db` to `localhost`. Set a random `JWT_SECRET` of at least 32 bytes.

Start the backend from the repository root:

```sh
cd backend
set -a
. ../.env
set +a
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```

In another terminal:

```sh
cd frontend
cp .env.example .env
npm ci
npm run dev
```

The frontend development server runs at `http://localhost:5173`.

## Running tests

Backend unit and integration tests plus the JaCoCo package coverage gate:

```sh
cd backend
set -a
. ../.env
set +a
./mvnw -B verify
```

The Testcontainers MySQL integration tests require Docker. Frontend checks:

```sh
cd frontend
npm ci
npm run lint
npm test
npm run build
```

## Project structure

```text
backend/                 Spring Boot API, migrations, and tests
frontend/                React + TypeScript web application
legacy/core-java-v1/     Archived Core Java/JDBC implementation
scripts/                 Local helper scripts, including demo data seeding
docs/screenshots/        Screenshot destinations
docker-compose.yml       Local MySQL, backend, and frontend stack
```

## Security notes

- Passwords are hashed with BCrypt (work factor 12); registration and password changes require at least 10 characters. API access uses stateless JWT bearer tokens with a 15-minute lifetime; the access token is kept only in browser memory, never in `localStorage`.
- Sessions are renewed with rotating refresh tokens: login/register set an `httpOnly`, `SameSite=Lax` cookie (`Path=/api/auth`, `Secure` controlled by `app.security.cookie-secure`, default true) holding a 7-day token whose SHA-256 hash is stored server-side. Each refresh revokes and links the presented token; reuse after a 10-second grace window revokes the whole token family (`TOKEN_REUSE_DETECTED`) while parallel tabs get `409 REFRESH_IN_PROGRESS`. Cookie-based `/auth/refresh` and `/auth/logout` additionally require `X-Requested-With: splitease` and a JSON content type (`403 CSRF_CHECK_FAILED` otherwise). The frontend calls the same-origin `/api` path (Vite proxy in development, nginx proxy in Docker), so the cookie stays first-party. See [ADR 0003](docs/adr/0003-token-strategy.md).
- API responses carry `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, and a `default-src 'none'` CSP (Swagger UI excepted when docs are enabled); `/auth/**` responses add `Cache-Control: no-store`, and `Strict-Transport-Security` is emitted only when `app.security.cookie-secure=true`.
- `JWT_SECRET` is required at startup and must be at least 32 bytes. Keep real secrets in an untracked `.env`, never in source control.
- Request DTOs use Bean Validation, and group membership, settlement, expense-edit, and expense-delete permissions are checked by the backend.
- Failed login, registration, and refresh attempts are rate-limited in process memory by IP (refresh: 30 failures/minute/IP; login/register: 5 failures/15 minutes by IP and email). This is single-instance protection only; counters reset on restart and are not shared across instances. Forwarded IP headers are ignored unless `app.security.trust-forwarded-headers=true` is explicitly enabled.
- Expense and settlement writes use a pessimistic lock on the group row. Writes within one group are serialized; separate groups remain independent. Lock contention is reported as `503 GROUP_BUSY`.
- Expense and settlement POSTs accept an optional UUID `Idempotency-Key`. Matching retries replay the saved response; keys older than 24 hours are cleaned up hourly. Reusing a key with a different body returns `422 IDEMPOTENCY_KEY_REUSED`. A request racing its first submission may receive `409 IDEMPOTENCY_IN_PROGRESS`.
- Account recovery, email verification, and multi-factor authentication are not implemented. Access tokens cannot be revoked before their 15-minute expiry; logout and password changes take effect at the next refresh.
- Member removal requires a settled balance (within 0.01); the last admin cannot leave, be removed, or be demoted while other members remain, and the last member cannot leave. Groups cannot be deleted. Removed members' historical expenses and settlements stay visible, but editing an expense to include a removed user returns `400 INVALID_PARTICIPANT`. See [ADR 0002](docs/adr/0002-member-lifecycle-and-activity-log.md).
- Activity entries are written in the same transaction as the business change and contain server-generated summaries without email addresses. CSV export is streamed in chunks, capped at 10,000 rows (`422 EXPORT_TOO_LARGE`), and neutralizes cells starting with `=`, `+`, `-`, `@`, tab, or carriage return.

## Roadmap

- Account recovery.
- Email verification and multi-factor authentication.
- Deployment guidance and operational monitoring.

## License

This project is licensed under the [MIT License](LICENSE).
