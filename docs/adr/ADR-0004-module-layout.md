# ADR-0004: Gradle module layout and backend package boundaries

- **Status:** Accepted (2026-11-28) — implemented in T2.1

## Decision
- `:libs:core` — KMP library (Android, JVM, dormant iOS/web; `jvmToolchain(17)`): shared money, status enums and transition rules, commission calculation, serializable DTOs (`ErrorResponse` first), `PaymentRepository` interface.
- `:server` — JVM-only Ktor (Netty) application. Depends on `:libs:core` **only**; it never depends on `:shared` (verified with `:server:dependencies --configuration runtimeClasspath`).
- `:shared`, `:androidApp`, `:desktopApp`, `:designsystem` — Koko app layer; the Android buyer flow and the Windows shop flow live here.
- Backend packages: `users`, `shops`, `orders`, `payments`, `notifications`, each with `api` (public interfaces other modules may use) and `internal` (implementation, data access). No module imports another's `internal`. Enforcement is by convention for now; an automated boundary test is capstone work (T15.10).
- Wiring is manual (no DI library on the server). Config: `PORT` env var, default 8080. Logging: logback 1.5.38 to the console with a request ID in the MDC; errors return the `ErrorResponse` JSON shape.

## Consequences
- Client and server share one definition of money, statuses and DTOs.
- Build quirk: `:server` applies `id("org.jetbrains.kotlin.jvm")` because build-logic already puts the Kotlin Gradle plugin on the classpath; the catalog alias is unused.
- Known tidy item: Ktor `CallId` emits `X-Request-ID` twice on responses.
