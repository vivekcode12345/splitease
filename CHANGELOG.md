# Changelog

All notable changes to SplitEase are documented here.

## [Unreleased]

## [1.1.0] - 2026-12-12

### Added

- Expense search and filtering: `q`, `category`, `paidBy`, `from`/`to`, `minAmount`/`maxAmount`, plus `sort` (`createdAt`|`totalAmount`|`description`) on `GET /v1/groups/{groupId}/expenses`, with query indexes (V6).
- Member lifecycle: `DELETE .../members/me` (leave), `DELETE .../members/{userId}` (admin remove), and `PUT .../members/{userId}/role` (admin promote/demote), guarded by settled-balance, last-admin, and last-member rules under the group lock.
- Group activity feed: `GET .../activity` backed by an `activity_log` table (V7), written in the same transaction as expense, settlement, and membership changes.
- Streamed CSV export at `GET .../expenses/export.csv` with RFC-style escaping, formula-injection neutralization, and a 10,000-row limit (`422 EXPORT_TOO_LARGE`).
- Optimistic-locking expense edits for the creator or a group admin, including updater metadata.
- Group-scoped pessimistic write locks for expense and settlement mutations.
- Optional transactional UUID idempotency keys for expense and settlement creation, with 24-hour cleanup.
- Frontend: debounced expense search, category/date filters, sort selector, pagination for expenses and settlements, Members panel with role actions, Activity tab, and CSV export with current filters.
- MockMvc coverage of every `GlobalExceptionHandler` branch and JaCoCo 70% gates for `security`, `common.idempotency`, and `common.exception`.

### Changed

- **Breaking:** Expense and settlement list endpoints now return a paginated `{content, page, size, totalElements, totalPages}` envelope instead of a bare array. Expense filters and pagination defaults are documented in the API; invalid list parameters return `400 INVALID_QUERY_PARAM`.
- Member lifecycle operations return `409 BALANCE_NOT_SETTLED`, `409 LAST_ADMIN`, or `409 LAST_MEMBER` when the settled-balance and last-admin/last-member rules apply; non-admins removing others receive `403`.

## [1.0.0] - 2026-12-12

### Added

- JWT-based registration and login for groups that track shared expenses.
- Group creation, invite-code membership, expense tracking, member balances, and settlement history.
- Equal, exact-amount, and percentage expense splits.
- Suggested payments using a greedy min-cash-flow debt simplification heuristic.
- React and TypeScript frontend, Spring Boot REST API, MySQL persistence, and Flyway migrations.
- Docker Compose setup, Swagger API documentation, and GitHub Actions CI.
- Login and registration attempt limiting by IP address and email, with a five-failure, 15-minute window.
- Expense creator attribution and permission checks for group data and expense deletion.

### Security

- BCrypt password hashing and stateless JWT authentication.
- In-memory rate-limit state is per application instance and resets on restart; forwarded client IP headers are ignored by default.
