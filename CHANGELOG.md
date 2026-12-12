# Changelog

All notable changes to SplitEase are documented here.

## [Unreleased]

No unreleased changes.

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
