# Development Best Practices

Principle: these apply from commit #1, not retrofitted later. The whole point of doing this "properly" is that the contest MVP and the capstone are the same codebase at different maturity stages, not a throwaway prototype followed by a rewrite.

---

## 1. Architecture

**Decision: Modular Monolith**, not microservices, not a single unstructured monolith.

- One deployable Ktor backend, but internally split into clear modules with enforced boundaries: `users`, `shops`, `orders`, `payments`, `notifications`.
- Modules communicate through well-defined interfaces/package boundaries, not by reaching into each other's internal data models directly.
- Each module owns its own data access; no module queries another module's tables directly.
- Rationale to document in the capstone README: solo dev + hard deadline means microservices overhead (network calls, service discovery, distributed transactions, multiple deploy pipelines) is pure cost with no benefit right now. A modular monolith gives a clean extraction path later *if* a module's scaling needs or team ownership actually diverge — which is the honest trigger for microservices, not "it's the trendy architecture."
- Keep this decision written down with its rationale — "why monolith now, how it's structured to split later" is a strong line in a cloud engineering capstone.

**KMP shared module (`commonMain`)** holds platform-agnostic logic:
- Order state machine (pending → approved → paid → preparing → ready → picked up / timed out)
- Validation rules (payment window, approval window, OTP format)
- API client / DTOs
- Pricing & commission calculations

UI layers (Android, Windows via Compose Multiplatform) stay thin — presentation only, no business rules duplicated per platform.

---

## 2. Version Control & Workflow

- Trunk-based or simple feature-branch workflow (`main` + short-lived `feature/*` branches) — don't over-engineer git flow for a solo project.
- Conventional commits (`feat:`, `fix:`, `chore:`, `docs:`) from the start — makes changelog/history useful later and costs nothing now.
- No direct unreviewed merges of anything touching payments or the order state machine — even solo, pause and re-read the diff before merging those.
- `.gitignore` covering secrets, local env files, build artifacts from day one — never commit a credential "temporarily."

---

## 3. API & Backend Design

- RESTful resource-based API design for MVP (simplicity, broad tooling support); document with OpenAPI/Swagger from the start so the contract is explicit and the KMP client can be generated/validated against it.
- Idempotency on payment-related endpoints (webhook retries are normal — handle duplicate delivery).
- All timing-sensitive logic (approval window, payment window, OTP expiry) lives server-side with authoritative timestamps — never trust client-reported time.
- Input validation at the API boundary, not just in the UI.
- Consistent error response shape (error code + message) across all endpoints — makes client-side handling and future debugging predictable.

---

## 4. Security (baseline, non-negotiable even for MVP)

- No secrets in source control — environment variables / secrets manager, even locally (`.env` + gitignore at minimum, real secrets manager once on AWS).
- Passwords hashed with a modern algorithm (bcrypt/argon2) — never rolled by hand.
- HTTPS everywhere once deployed — no plain HTTP endpoints in any environment judges or real users touch.
- Least-privilege IAM from the first AWS resource created, not retrofitted — this is explicitly called out in your capstone notes and it's one of the easiest things to get right from day one vs. painful to fix later.
- Rate limiting / basic abuse protection on order-placement and payment endpoints before this ever sees real users (ties directly to the "fake order flooding" loophole already identified in the notes).
- Webhook signature verification on all payment gateway callbacks — never trust an unverified webhook body.

---

## 5. Testing

- Unit tests on the shared KMP module are the highest-leverage tests you can write — one test suite covers logic used by both platforms (order state transitions, pricing, validation edge cases, timeout logic).
- Integration tests on the Ktor backend for the core loop (place order → approve → pay → pickup) — this is the path a judge/demo will exercise, so it should be the most tested path in the system.
- Don't chase high coverage % on UI code for MVP — prioritize the shared logic and backend over polishing UI test coverage under deadline pressure.
- Add tests for the loopholes already identified in your own analysis (payment timeout race, duplicate webhook delivery, expired-approval edge cases) — these are exactly the bugs that embarrass a demo.

---

## 6. Observability & Operations (grows from MVP → capstone)

- MVP minimum: structured logging (not `println`) with request IDs, so a failed demo order can be traced.
- Capstone: metrics on the time-sensitive paths specifically — approval window breaches, payment timeout rate, OTP mismatch rate. These numbers tell a real story about system health that a generic "CPU usage" dashboard doesn't.
- Capstone: basic alerting (even just a Slack/email webhook on error-rate spike) before calling any deployment "production-grade."

---

## 7. Documentation

- README written for a stranger: setup, run instructions for both platforms, how to try key features — required by contest rules, and good practice regardless.
- Architecture Decision Records (ADRs) for the handful of decisions that matter: monolith-vs-microservices, payment gateway choice, auth approach, hosting choice. Short files, one decision each, in `/docs/adr/`. This is a cheap way to make the capstone look like real engineering practice rather than a single big README dump.
- Keep this planning doc set (`functional-requirements.md`, `best-practices.md`, `tech-stack.md`) in the repo and update them as decisions change — don't let them go stale the moment coding starts.

---

## 8. CI/CD (introduced incrementally — don't over-build before there's anything to automate)

- MVP: manual build/run is acceptable initially, but set up basic CI (lint + unit tests on push) as soon as the shared module exists — catches breakage early with near-zero cost.
- Capstone: the full pipeline described in your capstone notes — build Docker image on push to `main`, push to registry, redeploy. This is one of the clearest "industry practice" signals a reviewer will look for.

---

## 9. What "done" means at each stage

- **MVP done** = the acceptance criteria in `functional-requirements.md` section 3, nothing more. Resist adding capstone-phase features "while you're in there."
- **Capstone increments** = each phase (A/B/C in functional-requirements.md) should be shippable and demoable on its own — mirrors how real companies incrementally improve a live product, which is the explicit goal you stated.
