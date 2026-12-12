# SplitEase

SplitEase v2 is a group expense and settlement tracker. The active application is a Spring Boot API with a React web frontend.
Suggested settlement transfers use a greedy min-cash-flow heuristic.

## Stack

- Backend: Java 21, Spring Boot 3.5, Spring Security, JPA, and MySQL
- Frontend: React 19, TypeScript, Vite, and Tailwind CSS

## Run locally

Use a local MySQL server. From the repository root, copy `.env.example` to `.env` and set `JWT_SECRET` to a value of at least 32 UTF-8 bytes and `DB_PASSWORD` to your MySQL password. `DB_URL` and `DB_USERNAME` have local-development defaults.

Start the backend from a terminal:

```sh
cd backend
set -a
. ../.env
set +a
./mvnw spring-boot:run
```

In another terminal, configure and start the frontend:

```sh
cd frontend
cp .env.example .env
npm install
npm run dev
```

The frontend is served by Vite at `http://localhost:5173` and calls the backend at `http://localhost:8080/api` by default. Change `VITE_API_BASE_URL` in `frontend/.env` to use another API URL.

## Legacy version

The original Core Java/JDBC implementation is archived in [legacy/core-java-v1/](legacy/core-java-v1/).
