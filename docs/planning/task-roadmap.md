# Task Roadmap

Ordered task list, zero to finish. This file answers **"what's next"** — ordering and phase grouping only. Full scope, acceptance criteria, dependencies, and live status per task live in `task-details.md`; this file stays high-level so the overall sequence is easy to scan.

Every task ID is permanent once assigned — if a task is dropped or merged later, mark it `[REMOVED]` / `[MERGED INTO T-x]` rather than renumbering everything else.

Tool-tag legend (per `ai-tooling-workflow.md` §3, §6): **[K]** Koko generator/agent, **[G:M]** Gemini 4 Neon @ Medium thinking (default implementation work), **[G:H]** Gemini 4 Neon @ High thinking (security/state-machine/money/payment-critical work), **[C]** Claude (design/review only, never implementation), **[CV]** Canva. Argon and Gemini 3.x were retired by Google; old `[A]` became `[G:H]`, old `[G]` became `[G:M]`. Tags are a starting guess, confirmed per-task when we delegate.

Parallel-eligible tasks are marked **(∥ with T-x)** only when they're fully independent per the parallelization rule in `task-tracking-workflow.md` §6 — default is sequential.

---

## PART 1 — CONTEST TRACK (Environment Setup → Full Submission)
Target: submit by **Dec 6**; Dec 7, 23:59 CET is the real deadline. Plan at 4 h/day, revised Dec 1 (ADR-0005):

| Day | Work |
|---|---|
| Dec 1 | F2a (place order, order status, cancel, OTP card) — running; phone connectivity check and debug APK install |
| Dec 2 | F2b: real UPI intent, response parser, demo fallback, simulated verification |
| Dec 3 | F3: My Orders (Active / Completed / Timed Out), re-order, connectivity hint |
| Dec 4 | Real-UPI test on the phone (APK over Wi-Fi, no USB), fixes; stretch: Render deploy |
| Dec 5 | README, screencast, essay |
| Dec 6 | Cleanup, license/repo check, **submit** (Dec 7 is buffer) |

If behind, cut in this order: Render deploy, new-order alert sound, re-order button, My Orders detail. Server-side timeouts stay.

### Phase 0 — Environment & Foundation Decisions
- **T0.1** — Install Kotlin/KMP tooling (per contest Step 1: visit kotlinlang.org, install required tools)
- **T0.2** — Clone and read the KMP Contest Starter Kit ("Koko") repo + its own README/AGENTS.md in full
- **T0.3** — Decide final scope of Koko adoption (full scaffold vs. cherry-pick) — log as an ADR per `best-practices.md` §7
- **T0.4** — Set up GitHub repo with chosen open-source LICENSE (Apache 2.0 / MIT / BSD 3-clause — contest requirement) **[C]**
- **T0.5** — Adapt and verify the CI that Koko already ships (`pr_checks.yml`): green run on our repo, plus desktop compile step. **Sequenced after T1.3** (needs the scaffold in the repo) — see ADR-0001
- **T0.6** — Confirm/install Google AI Pro (Gemini 4 family — Argon/3.x retired, Neon is the replacement) and ChatGPT Pro access; do a short trial task with each to sanity-check actual capabilities before relying on them **(∥ with T0.4, T0.5)**
- **T0.7** — Koko go/no-go trial (new): build and run the *pristine* Koko clone on this machine with no version changes, timeboxed to 90 min. Pass → adopt Koko (ADR-0001 stands); fail → fall back to the Android Studio KMP wizard template at T0.1's working versions and rewrite ADR-0001

### Phase 1 — Project Scaffolding
- **T1.1** — Run Koko's interview-driven setup (app name, app ID, platform targets: Android + Desktop/Windows) **[K]** — copy Koko tree into Limen without Koko history, run `refactor_package.sh`, Koko agent writes only `prd.md`/`user_flow.md` (ADR-0001)
- **T1.2** — Verify Koko's generated project builds clean on both targets before adding any custom code **[K]**
- **T1.3** — Set up Koko's quality gates locally (format, unit tests, screenshot tests [local-only], Android debug build + Desktop compile — never `check`/`build`) and confirm they run **[K]**
- **T1.4** — [DEFERRED TO CAPSTONE] Install Kotlin AI skills / MCP servers referenced by Koko (optional; skipped for the sprint)
- **T1.5** — Strip Koko startup services (anonymous sign-in, Firebase auto-init via leftover `google-services.json`, analytics, feature flags, FCM) and leave a seam for our own auth — before T2.4/T4.1

### Phase 2 — Backend Foundation (Ktor, modular monolith)
- **T2.1** — Define module boundaries in code: `users`, `shops`, `orders`, `payments`, `notifications` per `best-practices.md` §1; also create Gradle modules `:libs:core` (pure KMP) and `:server` (Ktor, JVM-only, depends on `:libs:core` never `:shared`) per ADR-0001 **[C]+[G:H]**
- **T2.2** — [REPLACED] In-memory stores: repository interfaces + in-memory implementations + seed data (ADR-0005). Real database (Exposed + PostgreSQL) moved to capstone T12.8
- **T2.3** — User model with roles from `:libs:core` (`UserRole`), seeded buyer and shop accounts, in-memory store; role field kept from day one per `architecture-evolution.md` §3
- **T2.4** — Auth: login only for seeded accounts (no registration for the contest), passwords hashed with JDK PBKDF2, JWT via Ktor auth-jwt (versions verified before use) **[G:H]**
- **T2.5** — Backend-side permission/role validation middleware — applies to every endpoint from here on, not bolted on later
- **T2.6** — Shop data: seeded shops (location, info), read endpoints + status toggle endpoint (Accepting/Paused/Rush); no shop CRUD or registration
- **T2.7** — Menu items: seeded (name, price, image URL), read endpoints; no CRUD
- **T2.8** — Order data model (order status state machine per ADR-0003 / `payment-flow.md` §6) **[G:H]**
- **T2.9** — Payment + settlement data models (payment status + settlement status state machines, separate from order status) **[G:H]**
- **T2.10** — Idempotency handling on payment report and order approve (the duplicate-prone endpoints), per `payment-flow.md` §11

### Phase 3 — Shared KMP Code (`:libs:core` commonMain for logic/DTOs; `:shared` for API client + UI state — per ADR-0001)
- **T3.1** — *(runs after T2.2, before T2.3)* Domain models/enums: order status, payment status, settlement status, user roles plus pure order-transition rules (ADR-0003)
- **T3.2** — *(runs after T3.1, before T2.8/T2.9)* Order + commission calculation logic (server-authoritative, decimal-safe money type — no `Double`) **[G:H]**
- **T3.3** — `PaymentRepository` interface (per `payment-flow.md` §9) — the seam for a real gateway later
- **T3.4** — API client (backend communication), shared across Android and Desktop
- **T3.5** — [REMOVED — folded into each screen task] Shared UI state models
- **T3.6** — [MERGED INTO T3.1–T3.3] Unit tests are written with each task, not as a separate pass

### Phase 4 — Android App (Buyer Flow)
*Use Koko's own screen generators for initial screen scaffolding before handing structure to Gemini 4 Neon, per `ai-tooling-workflow.md` §2.*
- **T4.1** — Sign-in UI only (seeded accounts); no location permission — fixed campus point (GPS moves to capstone)
- **T4.2** — Home screen: all seeded shops sorted by distance from a fixed campus point
- **T4.3** — Shop list: status tag, avg prep time, sort by distance only, filter (hide "not accepting" by default)
- **T4.4** — Shop detail page + menu display
- **T4.5** — Cart (single-shop only for MVP)
- **T4.6** — Place order flow → pending/approval state UI
- **T4.7** — UPI intent payment module (`androidMain`): build intent URI, launch UPI app chooser, parse activity result **[G:H]**
- **T4.8** — Payment status UI: reported/pending, failed, processing/unknown, verified confirmation
- **T4.9** — Order status tracking screen (approved → paid → preparing → ready → picked up)
- **T4.10** — OTP pickup screen (display OTP to user)
- **T4.11** — My Orders screen with Active / Completed / Timed Out sections (one screen)
- **T4.12** — Timeout handling UI (approval timeout, payment timeout) + one-tap re-order

### Phase 5 — Windows Desktop App (Shop Counter Flow)
*Same note as Phase 4 — Koko generators first for screen scaffolding.*
- **T5.1** — Sign-in UI only (seeded shop account) **(∥ with Phase 4 — independent UI surface, shared backend contract only)**
- **T5.2** — [REMOVED — moved to capstone] Manual menu entry UI; menus are seeded
- **T5.3** — Live status toggle: Accepting / Paused / Rush
- **T5.4** — Order queue screen: incoming orders, Approve/Reject, audible/visual alert on new order
- **T5.5** — Mark "Prepared" action → triggers user notification
- **T5.6** — OTP entry screen to close order at pickup
- **T5.7** — [REMOVED — moved to capstone] Shop order history
- **T5.8** — Payment-screen placeholder: if a customer-facing payment screen is ever reached on this build, show "Payments are currently supported on the Android app only" (per `payment-flow.md` §2) rather than a broken/fake control

### Phase 6 — Payment Flow Integration (cross-cutting, depends on Phase 2+3+4)
- **T6.1** — Wire Android UPI intent flow end-to-end to backend payment endpoints
- **T6.2** — Implement simulated-verification action (explicit, clearly labeled — not automated, not disguised) **[C reviews for honesty/labeling before merge]**
- **T6.3** — Shop "paid" notification (permission to start preparing) only after `VERIFIED` — never on client-reported status alone
- **T6.4** — Settlement recording, backend-only: record created when an order completes, mark-settled endpoint (documented, no UI)
- **T6.5** — [MERGED INTO T8.1/T8.2] Payment test cases covered by the core-loop and edge-case tests

### Phase 7 — Notifications
- **T7.1** — Polling-based order status updates (explicitly a documented MVP shortcut per `tech-stack.md` §6)

### Phase 8 — Quality Gates & Testing
- **T8.1** — Integration test on the core loop (place order → approve → pay → verify → ready → pickup) **[G:H]**
- **T8.2** — Edge-case tests: expired approval, expired payment window, duplicate payment report, late payment after timeout (flooding limits moved to capstone T13.6) **[G:H]**
- **T8.3** — CI green on the final commit (spotless, shared tests, server tests, desktop compile, Android debug build); screenshot gate skipped **[K]**
- **T8.4** — Fix anything surfaced by T8.1–T8.3 before moving to deployment

### Phase 9 — Hosting & Deployment (Contest)
- **T9.1** — [STRETCH — only if the Dec 4 checkpoint is met] Dockerfile + deploy Ktor server to Render (in-memory seeded store)
- **T9.2** — [STRETCH] Point apps at Render. Default path: README documents the local run (`:server:run`, desktop on localhost, Android emulator at `10.0.2.2:8080`)
- **T9.3** — [MERGED INTO T2.6/T2.7] Seed demo shops, menus and demo accounts at server start; list demo accounts in the README

### Phase 10 — Documentation & Submission Prep
- **T10.1** — Write comprehensive README: local-run instructions (server, desktop, Android emulator), demo accounts, how to try key features, honest notes (simulated verification, in-memory data, dormant iOS/web, `core.longpaths`) **[C drafts, reviews against contest rules]**
- **T10.2** — Record 3–5 min screencast demonstrating main features **(∥ with T10.1)**
- **T10.3** — Write 300-word contest essay (background, idea, tech used) **[C]**
- **T10.4** — Final LICENSE/repo cleanliness check — confirm no pre-contest-period commits, confirm license file present and correct
- **T10.5** — Update resume with capstone project entry (can start in parallel, finalized after Phase 9-10 stabilize) **(∥ with T10.1–T10.3)**
- **T10.6** — Put the planning docs and ADRs into the repo under `docs/` (requirements, best practices, tech stack, payment flow, architecture evolution, ADR-0001..0006)
- **T10.7** — Measure and publish the shared-code percentage by source set (contest criterion: share of Kotlin code shared across platforms) with the counting rules stated
- **T10.8** — Clean-clone verification: follow the README exactly from a fresh clone; confirm no secrets/build outputs are tracked, LICENSE recognized, earliest commit after 16 Sep 2026

### Phase 11 — Contest Submission
- **T11.1** — Submit GitHub repo link + essay via the official form, before Dec 7, 2026, 23:59 CET

---

## PART 2 — CAPSTONE TRACK (Post-Submission → Full Capstone Completion)
No hard deadline — incremental, real-world-style delivery. Order here is a reasonable default sequence, not a rigid commitment; re-sequence in `task-details.md` as priorities become clearer.

### Phase 12 — AWS Migration
- **T12.1** — Review current Ktor project — list exactly what changes for AWS deployment
- **T12.2** — Set up AWS account, IAM users/roles with least-privilege basics
- **T12.3** — Launch EC2 instance manually, get Ktor backend running on it (no Docker yet)
- **T12.4** — Rebuild/verify a working Dockerfile, run it locally in WSL
- **T12.5** — Push Docker image to a registry (ECR), deploy container on EC2/ECS
- **T12.6** — Automate deployment: on push to `main`, build image and redeploy
- **T12.7** — Establish the pause/resume pattern — stop EC2/scale ECS to zero between active sessions to control cost; keep Render running in parallel as the always-on public demo link

- **T12.8** — Persistent database: Exposed + PostgreSQL (H2 for tests) behind the existing repository interfaces; migrations; Render/RDS (supersedes the in-memory stores of ADR-0005)

### Phase 13 — Capstone Phase A (Harden the Core)
- **T13.1** — KYC/business registration for a real payment gateway — external dependency, track as a blocker, not a dev estimate
- **T13.2** — Real payment gateway integration (Razorpay Route primary candidate) via the existing `PaymentRepository` seam
- **T13.3** — Transaction-fee-aware logic (minimum order value for card payments, or wallet to batch fees)
- **T13.4** — In-app wallet (closed-loop balance)
- **T13.5** — GPS-verified "order not ready" dispute flow
- **T13.6** — Fraud/abuse controls: active-pending-order limits, auto-suspend after repeated no-pay timeouts
- **T13.7** — Scheduled "break slot" booking (kitchen queue entry at `break_time - avg_prep_time`)
- **T13.8** — Partial rejection / item substitution
- **T13.9** — Unclaimed food holding-window logic

### Phase 14 — Capstone Phase B (Product Depth)
- **T14.1** — Reviews + reputation (acceptance rate + on-time delivery based)
- **T14.2** — Live queue token board
- **T14.3** — Dine-in vs. takeaway toggle + packaging cost
- **T14.4** — AI menu upload (image → structured menu items)
- **T14.5** — Auto-accept mode for trusted shops
- **T14.6** — Multi-shop cart with split payment sections
- **T14.7** — Windows QR payment flow (deferred design from `payment-flow.md` §13) — now revisit as a real build
- **T14.8** — Decision point: Admin Panel as standalone capstone deliverable — scope it properly if yes (per `architecture-evolution.md` §2)

### Phase 15 — Capstone Phase C (Cloud/Platform Maturity)
- **T15.1** — Structured logging with request IDs (if not already solid from MVP)
- **T15.2** — Metrics on time-sensitive paths: approval window breaches, payment timeout rate, OTP mismatch rate
- **T15.3** — Basic alerting (Slack/email webhook on error-rate spike)
- **T15.4** — Autoscaling setup for break-time traffic spikes
- **T15.5** — Queue-based decoupling for notifications and timeout processing (e.g. SQS + worker), replacing polling
- **T15.6** — Infrastructure as Code for the whole stack
- **T15.7** — Second capstone project: AWS cost checker / backup tool / health-check+alert automation script **(∥ with most of Phase 15 — genuinely separate deliverable)**
- **T15.8** — Security hardening pass: IAM review, secrets management audit, basic threat-modeling writeup
- **T15.9** — CloudWatch monitoring setup; evaluate Grafana/Prometheus upgrade if time allows

### Phase 16 — Architecture Evolution (per `architecture-evolution.md`)
- **T16.1** — Unified single-app Buyer/Seller mode-switch UI design + build
- **T16.2** — Seller verification + admin-approval workflow
- **T16.3** — Web-based Admin Panel (if not already addressed via T14.8) — user/seller/order/payment/commission/settings management, Super Admin role
- **T16.4** — "Remember last-used mode" + related profile UI

### Phase 17 — Final Capstone Wrap-up
- **T17.1** — Finish READMEs for both projects (main app + automation script)
- **T17.2** — Record demo videos for capstone-complete state
- **T17.3** — Update resume fully with final capstone scope and outcomes

---

## Notes on Using This Roadmap
- IDs are stable; never renumber. If a task splits, use `T-x.1a` / `T-x.1b`; if tasks merge, keep the lower ID and mark the other `[MERGED INTO T-x]`.
- Phase 12 onward has no fixed order relative to real-world priorities — revisit sequencing honestly once Part 1 is done and you know what you actually want to tackle first.
- Every task here should trace back to something in `functional-requirements.md`, `payment-flow.md`, or `architecture-evolution.md` — if a task doesn't, that's a sign scope drifted while building this list and it's worth double-checking.

---
## Change Log
- 2026-12-02 (late) — F3 Done (T4.11, T4.12): all feature work finished. Contest rules re-read: judging = creativity/novelty 40%, KMP use and share of code shared across platforms 40%, Kotlin coding conventions 20%; submissions must not contain untruthful, incomplete or misleading information and no unauthorized third-party trademarks or logos; the essay (300 words: background, idea, technologies) goes with the GitHub link in the form; a 3–5 min screencast is optional but recommended. The rules page and the contest page link DIFFERENT submission forms (…B4QsY1ZgiotK9ZqX8 vs …vh24TG4hvBhrtMja8) — confirm in the contest Slack before submitting. Added T10.6–T10.8.
- 2026-12-02 — F2b Done (T4.7, T4.8, T6.1). Device test: real handoff works, real settlement not demonstrated. New session F3 = `@` encoding fix, UNKNOWN/PENDING recovery, My Orders (T4.11) + re-order (T4.12), shop-side DEMO label, login connectivity hint (ADR-0006).
- 2026-12-01 (later) — F2a Done (T4.6, T4.9, T4.10, T7.1). Next F2b (T4.7, T4.8, T6.1 client).
- 2026-12-01 — Schedule revised: F2a running, then F2b (UPI), F3 (My Orders), phone UPI test on Dec 4, docs Dec 5, submit Dec 6. The user tests the real UPI handoff on a phone with a sideloaded debug APK over Wi-Fi (no USB debugging); the emulator can only use the labeled demo fallback.
- 2026-11-30 (evening) — Android buyer session F1 Done (T4.1–T4.5). Remaining Android work split into F2a (place order, order status, polling, cancel, OTP display), F2b (real UPI intent, response parser, demo fallback, simulated verify) and F3 (My Orders, timed-out list, re-order, connectivity hint). README must document `adb reverse tcp:8080 tcp:8080`.
- 2026-11-30 — Windows shop app COMPLETE (T5.1, T5.3–T5.6, T5.8 Done) a day early. Next: Android buyer app in three sessions: F1 (sign-in, shop list, menu, cart), F2 (place order, status polling, UPI intent, simulated verify, OTP), F3 (My Orders, timeouts, re-order).
- 2026-11-29 (late) — Windows shop app session E1 Done (login, dashboard board, status toggle, polling, countdown). Next: E2 (actions, OTP, alert, settlements). Seed polish noted: seller display names should match shop names.
- 2026-11-29 (night) — T3.3 and T3.4 Done (client foundation). Flaky tampered-JWT test fixed (padding-bit collision). Next: Windows shop app, session E1 (shell, login, read-only dashboard, status toggle, polling), then E2 (actions, OTP, alert).
- 2026-11-29 (evening) — Server complete: T2.9, T2.10, T6.2–T6.4, T8.1, T8.2 Done; T6.1 server side done. Nov 30 checkpoint met a day early (core 34 tests, server 73). Next: client foundation (T3.3, T3.4), then Windows shop app, then Android buyer app.
- 2026-11-29 (later) — T2.8 Done, T2.10 half done (orders; payment-report part ships with T2.9). Session D = payments + settlement + integration tests (T2.9, T6.1 server, T6.2–T6.4, T8.1, T8.2). T7.1: polling endpoints exist (`GET /orders/{id}`, `GET /shop/orders`); the notifications module stays empty for the contest.
- 2026-11-29 — T2.6/T2.7 Done plus security follow-ups: JWT secret minimum length 32 and a route-inventory test (fails if any route besides /health and /auth/login lacks a role guard; includes a self-check). Server 43 tests, core 26 tests, CI green. Next: orders (session C) then payments + integration tests (session D).
- 2026-11-28 (later) — T2.2–T2.5 Done (security review passed; follow-ups: JWT secret minimum length, route-inventory test). CI now runs `:libs:core:jvmTest`. Ahead of schedule: backend auth finished on Nov 28 instead of Nov 29–30.
- 2026-11-28 — T3.1 and T3.2 Done (20 core tests). CI gap: `:libs:core:jvmTest` not in `pr_checks.yml`; added to the next backend session.
- 2026-11-28 (approved v2 plan, 4 h/day) — Before → after: T2.2 database → in-memory stores (real DB to capstone T12.8); T2.4 registration+login → login only; T2.6/T2.7 CRUD → seeded + read (+ status toggle); T3.5/T3.6 removed/merged; T4.1 location permission → fixed campus point; T4.11 two lists → one My Orders screen; T5.2/T5.7 removed; T6.4 backend-only; T6.5 merged into T8.1/T8.2; T9.1/T9.2 Render deploy → stretch, local run is the default; T9.3 merged into seeding. T2.1 Done.
- 2026-11-27 — T2.1: boundary test deferred to capstone; logback 1.5.38 approved; JDK launcher decision recorded in ADR-0001. Schedule re-plan proposed (Dec 7 is the real deadline).
- 2026-11-22 (consistency review of Gemini's flags) — Order lifecycle fixed as approve-before-pay (ADR-0003); T2.8 and `payment-flow.md` §3/§6/§9/§11/§12 aligned; T3.1 now also holds the transition rules and is tagged `[G:H]`; T4.7 tag set to `[G:H]` (payment-critical); stale text in requirements/tech-stack removed; capstone tasks no longer cite the missing `System Analysis` file.
- 2026-11-22 — Resequenced: `:server` and the apps share enums and Money through `:libs:core`, so T3.1 and T3.2 now run before the server models that use them. Before: T2.1 → … → T2.9 → T3.1 → T3.2. After: T2.1 → T2.2 → T3.1 → T3.2 → T2.3 → T2.4 → … → T2.10 (T3.3–T3.6 stay in Phase 3). Dependencies updated in `task-details.md`.
- 2026-11-21 (cut list, approved) — Scope trims to fit Nov 30 / Dec 7. Before → after: T1.4 optional → deferred; T2.2 local Postgres → H2 in PostgreSQL mode locally, Postgres on Render only; T2.7/T5.2 photo upload → image URL; T2.10 all state-changing endpoints → payment report + approve; T4.2 radius slider → fixed 500m; T4.3 three sorts → distance only; T5.7 → plain list; T6.5 all 10 cases → 4 automated; T8.2 flooding limits → capstone (T13.6). `functional-requirements.md` and `tech-stack.md` updated to match.
- 2026-11-21 — Added T1.5 after T1.1 finding: Koko signs in anonymously at startup and auto-initializes Firebase on Android.
- 2026-11-20 (later) — Added T0.7 (Koko go/no-go trial) before T0.3 can be finalized. Contest rules confirmed: Koko is an optional resource, not required.
- 2026-11-20 — Tool tags migrated to `[G:M]`/`[G:H]` (Argon/Gemini 3.x retired). T0.5 redefined (Koko ships CI) and resequenced: before `T0.4 → T0.5 → T0.6`, now `T0.4 → … → T1.3 → T0.5`. T1.1/T1.3/T2.1/T8.3/Phase 3 annotated per ADR-0001.
