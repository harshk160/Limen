# ADR-0002: H2 (PostgreSQL mode) for local dev and tests; PostgreSQL for deployed environments

- **Status:** Superseded for the contest by ADR-0005 (2026-11-28); the H2-plus-PostgreSQL approach is deferred to capstone T12.8

## Context
`tech-stack.md` §3 chose PostgreSQL, and T2.2 originally required a local Postgres install. The developer's machine is low-end and the developer does not want system-level installs. Contest judges also need to run the backend with minimal setup (README requirement).

## Decision
Use Exposed with an embedded H2 database in PostgreSQL compatibility mode for local development and automated tests. Use real PostgreSQL on Render (contest) and RDS (capstone). The choice is configuration only; migrations are written in PostgreSQL-compatible SQL and run on both.

## Consequences
- `./gradlew :server:run` works with zero installs; tests are fast and need no Docker.
- Risk: H2 and PostgreSQL differ in edge cases (types, locking, some functions). Mitigation: avoid vendor-specific SQL, and run T9.2's smoke test against real PostgreSQL on Render before submission; the T8.1 core-loop integration test should also be run once against PostgreSQL if time allows.
- Transactional behavior (the reason PostgreSQL was chosen) is exercised on H2 but only fully proven on PostgreSQL; the README states this.
