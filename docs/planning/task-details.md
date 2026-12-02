# Task Details

One entry per task ID from `task-roadmap.md`. This file is the one that actually gets updated after every report, per `task-tracking-workflow.md`. Status taxonomy: **Not Started / In Progress / Blocked / Changed / Done** (see that doc §4).

Template per task: Status → Depends on → Tool → Scope → Outcome/Acceptance Criteria → Notes (optional). All tasks start **Not Started** until a report says otherwise.

---

## PART 1 — CONTEST TRACK

### Phase 0 — Environment & Foundation Decisions

#### T0.1 — Install Kotlin/KMP tooling
- **Status:** Done
- **Depends on:** —
- **Tool:** Manual (you)
- **Scope:** Satisfy contest Step 1 — visit kotlinlang.org, install the Kotlin toolchain and any IDE plugins needed for KMP development on Windows.
- **Outcome:** Can create and run a bare KMP project targeting Android + Desktop locally.
- **Report (2026-11-20):** Win11, Android Studio 2026.2.2, JDK 17/23, Android SDK platform 36.1 + build-tools 37; scratch KMP template (Gradle 9.5.1, AGP 9.1.1, Kotlin 2.4.21, CMP 1.12.2) ran on Android emulator + Desktop. Harmless Skiko native-access warning. **Follow-up:** Koko needs `compileSdk 37` — install SDK Platform 37 before T1.2.

#### T0.2 — Clone and read the Koko starter kit
- **Status:** Done
- **Depends on:** —
- **Tool:** Manual (you) + Claude to help digest
- **Scope:** Clone `KotlinFoundation/kmp-contest-starter-kit`, read its README/AGENTS.md fully.
- **Outcome:** Clear understanding of what Koko provides (generators, quality gates, interview setup, referenced skills/MCP servers) before any scaffolding decision is made.
- **Report (2026-11-20):** Koko cloned at D:\PROJECTS\kmp-contest-starter-kit. MIT licensed. Gates, generators, CI files and rename script documented. Windows needs Developer Mode + `core.symlinks=true` (agent skill discovery) and Git Bash/WSL with perl (all scripts are bash). Koko has no Ktor/Postgres backend (its Web/ is Firebase Cloud Functions). Full findings drive ADR-0001.

#### T0.3 — Decide Koko adoption scope + ADR
- **Status:** Done
- **Depends on:** T0.2, T0.7
- **Tool:** Claude (decision + ADR writeup)
- **Scope:** Full scaffold vs. cherry-pick specific pieces.
- **Outcome:** One-paragraph ADR in `/docs/adr/` stating the decision and why (per `ai-tooling-workflow.md` §2, default recommendation is full scaffold).
- **Report (2026-11-20):** ADR-0001 drafted (`/docs/adr/ADR-0001-koko-adoption.md`): full scaffold, no Koko history, module layout `:libs:core`/`:shared`/`:server`. Accepted after T0.7 passed (2026-11-20).

#### T0.4 — GitHub repo + LICENSE
- **Status:** Done
- **Depends on:** —
- **Tool:** Claude drafts LICENSE choice rationale; you create the repo
- **Scope:** New repo, contest-compliant LICENSE file (MIT / Apache 2.0 / BSD 3-clause).
- **Outcome:** Repo exists, is empty or has only scaffolding, first commit timestamp is within the contest period (critical — contest rules forbid pre-contest-period projects).
- **Report (2026-11-20):** Repo `Harsh13912/Limen` (public), Apache-2.0 via GitHub, LICENSE-only first commit on 2026-11-18. Koko MIT compatible; keep its notice. **Reconciled 2026-11-22:** all work, commits and CI live in `https://github.com/harshk160/Limen`, which is the canonical repo for contest submission and resume; archive or delete the `Harsh13912/Limen` repo to avoid ambiguity (owner's call).

#### T0.5 — Adapt/verify Koko's shipped CI
- **Status:** Done
- **Depends on:** T0.4, T1.3 (resequenced: needs the scaffold in the repo; see roadmap change log)
- **Tool:** Gemini 4 Neon (Med) **[G:M]**, Claude reviews
- **Scope:** Koko ships `.github/workflows/pr_checks.yml` (spotlessCheck, then `:shared:jvmTest :shared:testAndroidHostTest`, then `:androidApp:assembleDebug`, working dir `MobileApp/`). Verify it passes on our repo, make it not depend on secrets, add a Desktop compile step (`:desktopApp:compileKotlin`, verified in T1.3), and later add `:server:test`. Do not write a CI from scratch.
- **Outcome:** A push to a branch triggers a green run with the steps above. Never uses `check`/`build`.
- **Report (2026-11-22):** CI green on push to main (run #2, 8m 32s cold cache): spotless, shared tests, `:desktopApp:compileKotlin`, `:androidApp:assembleDebug`, APK artifact. Edits: `setup-gradle/action.yml` cache-encryption key now optional; removed that secret input from `pr_checks.yml`; added desktop compile step. Executable bit set on `MobileApp/gradlew` and 10 scripts (commit fdb05b7). Other workflows are tag/manual-only. GitHub required manual approval of the first run because Koko's step passes `toJSON(secrets)`; to be removed in T1.5. Later: add `:server:test` when `:server` exists.

#### T0.6 — Verify AI tool access
- **Status:** Done
- **Depends on:** —
- **Tool:** Manual (you)
- **Scope:** Confirm Google AI Pro (Gemini 4 family; Argon retired, Neon is the replacement) and ChatGPT Pro trial are active; run one small throwaway task on each to sanity-check real capability.
- **Outcome:** Short note (can go straight into a report) on what each tool is actually good at in practice, confirming or correcting the assumptions in `ai-tooling-workflow.md`.
- **Report (2026-11-20):** Initial upload was a duplicate of ChatGPT's output; the real Gemini 4 Neon (High) report arrived later. Both tools: correct integer-paise `Money` (arithmetic hand-checked, not compiled) and a strong auth review, but **both missed the missing role claim in the JWT** (5 of 6 planted flaws) — authorization gaps need Claude review (T2.5). Neon: includes the `JvmInline` import, `ZERO`, `Comparable`, wider boundary tests. ChatGPT: broader review (12 vs 8 findings). Verdict: Neon High is the primary `[G:H]` tool; ChatGPT is an optional reviewer while the trial lasts. Argon no longer exists.


#### T0.7 — Koko go/no-go trial
- **Status:** Done
- **Depends on:** T0.2
- **Tool:** Manual (you)
- **Scope:** On the pristine Koko clone (`D:\PROJECTS\kmp-contest-starter-kit\MobileApp`), with **no version changes**: set Gradle JDK to Temurin 17; install Android SDK Platform 37; copy `local.properties.example` to `local.properties` (set `sdk.dir`); open `MobileApp/` in Android Studio, decline AGP/Gradle upgrade prompts; run `spotlessCheck`, `:shared:jvmTest :shared:testAndroidHostTest`, `:androidApp:assembleDebug`; run `:androidApp` on the emulator and `:desktopApp:run`. Timebox 90 minutes.
- **Outcome:** Pass = all three gates green and both apps launch. Report timings, errors, and whether Firebase/anonymous sign-in errors appear at launch. Fail = fall back to the wizard template at T0.1's versions and rewrite ADR-0001.
- **Report (2026-11-20):** PASS. Android SDK API 37 + Android 17 emulator. spotlessCheck, `:shared:jvmTest :shared:testAndroidHostTest`, `:androidApp:assembleDebug` all green; desktop run and Android emulator render cleanly. Timings: first Android build ~20 min (cold cache), first desktop ~4 min; later builds fast. Koko's `gradle/gradle-daemon-jvm.properties` pinned toolchain 25 and overrode `org.gradle.java.home`; fixed with `.\gradlew.bat updateDaemonJvm --jvm-version=17` (daemon now resolves Temurin 17). iOS-on-Windows, deprecation and native-access warnings are non-blocking. Not reported: whether Firebase/anonymous sign-in runs at startup — T1.1 agent must report it.

---

### Phase 1 — Project Scaffolding

#### T1.1 — Koko interview-driven setup
- **Status:** Done
- **Depends on:** T0.3
- **Tool:** Koko agent **[K]**
- **Scope:** Run Koko's setup per ADR-0001: copy the Koko tree into Limen (no Koko git history, symlinks preserved, `Documentation/` submodule excluded, MIT notice kept), run `refactor_package.sh --app-id … --app-name Limen`, then Koko agent writes only `prd.md`/`user_flow.md` from our requirements. No Firebase/auth/subscription/ads/credits; iOS/web left dormant. **Import cautions:** Koko's root `LICENSE` (MIT) must NOT overwrite our Apache-2.0 `LICENSE` — save ours first, move Koko's to `THIRD_PARTY_LICENSES/koko-MIT.txt`, restore ours; delete Koko's `.gitmodules` and empty `Documentation/`; re-run `updateDaemonJvm --jvm-version=17`; never commit an absolute `org.gradle.java.home` path (breaks CI).
- **Outcome:** Project skeleton generated and renamed correctly; builds targeted explicitly at Android + Desktop (not iOS).
- **Report (2026-11-21):** Koko imported by `git archive` (580 files, no Koko history), renamed (329 files) to app id `io.github.harshk160.limen`, PRD + user flow written, pushed to `https://github.com/harshk160/Limen` (local `D:\PROJECTS\Cloud\Limen`). Commits: d84ee71 initial, 59989cf import, 9c4c29a rename, e31e5ab docs. Problems fixed: 262-char iOS header path breaks Expand-Archive and `git add` (used `jar.exe`, repo-local `core.longpaths=true`); `refactor_package.sh` had CRLF endings (converted to LF); push 403 from wrong cached GitHub account. **Finding:** Koko signs in anonymously at startup on Android and Desktop (`AppInitializer.kt`, `UserRepository.kt` init); Android auto-initializes Firebase from Koko's leftover `androidApp/google-services.json`, and startup also runs analytics, feature-flag refresh and FCM listener. Desktop skips Firebase when no keys are set. Follow-ups: T1.5 (strip these), `.gitattributes` for LF scripts, long-path decision, confirm which GitHub account/repo is canonical (T0.4 recorded `Harsh13912/Limen`).

#### T1.2 — Verify clean build on both targets
- **Status:** Done
- **Depends on:** T1.1
- **Tool:** Koko / manual
- **Scope:** Build and run the unmodified scaffold on both Android emulator/device and Windows desktop.
- **Outcome:** Both targets launch without errors before any custom code is added — establishes a known-good baseline.
- **Report (2026-11-21):** Limen builds and runs on both targets. Desktop window titled Limen shows Koko's default starter UI (Home/Gallery/Profile) — to be replaced. Android verified via `:androidApp:assembleDebug` only (emulator launch deliberately skipped; proven in T0.7). `google-services.json` has `project_id` = placeholder `PROJECT_ID` (no live Firebase project) and package name already renamed. Git identity was split across two emails; repo-local identity now Harsh Kumar <harshkr1608@gmail.com>, history not rewritten (T1.1 commits carry 23bcs13912@gmail.com).

#### T1.3 — Set up Koko's quality gates locally
- **Status:** Done
- **Depends on:** T1.2
- **Tool:** Koko **[K]**
- **Scope:** Format check, unit tests, screenshot tests (local-only, no emulator), Android debug build + Desktop compile — all runnable locally. **Never** run `check`/`build`/`clean build` (they pull iOS targets and fail).
- **Outcome:** All four gates run and pass on the unmodified scaffold; documented command/script for each so later tasks can invoke them before being marked Done.
- **Report (2026-11-21):** spotlessCheck failed after rename (import order only, 15 files), fixed with planner-approved `spotlessApply` (commit 7722e12), then pass 12s. `:shared:jvmTest :shared:testAndroidHostTest` pass 3m27s. `:androidApp:assembleDebug` pass 35s. Desktop compile task for CI is `:desktopApp:compileKotlin` (pass 5s). Screenshot (Roborazzi) gate deferred until real screens exist.

#### T1.4 — Install Kotlin AI skills / MCP servers
- **Status:** Not Started (DEFERRED TO CAPSTONE — optional, skipped for the sprint)
- **Depends on:** T1.1
- **Tool:** Manual (you)
- **Scope:** `klibs.io` (library discovery) and Compose Hot Reload, per Koko's own references.
- **Outcome:** Both available in whatever coding-agent/IDE setup you're using for delegated tasks.

#### T1.5 — Strip Koko startup services (new)
- **Status:** Done
- **Depends on:** T1.3
- **Tool:** Gemini 4 Neon (Med) **[G:M]**, Claude writes the prompt and reviews the diff
- **Scope:** Remove or disable what Koko runs at startup that our design does not use: anonymous sign-in (`AppInitializer.onApplicationStart`, `UserRepository` init), analytics init, feature-flag refresh, FCM/KMPNotifier push listener, and Koko's leftover `androidApp/google-services.json` plus the google-services Gradle plugin if nothing else needs it. Keep the app launching on both targets with no network calls to Firebase. Leave a clean seam where our own session/token auth (T2.4/T4.1) plugs into `UserRepository`. Approach (time-boxed): neutralize startup *calls* and remove the google-services plugin/json; do NOT prune library dependencies in this task (list what remains unused for later). Untrack generated iOS `KotlinMultiplatformLinkedPackage` output if it is regenerable. Replace Koko's CI `toJSON(secrets)` step with empty-value writes from `local.properties.example` (security hygiene before any real secret is added).
- **Outcome:** App starts on Android and Desktop with no Firebase/Koko-project traffic; gates still pass; no Koko Firebase project id remains in the repo. Must be done before T2.4 and T4.1. **Urgency note (T1.2):** `google-services.json` is a placeholder, so there is no live-Firebase traffic risk; this is cleanup and an auth seam, not a hotfix. **Also fixes long paths:** 5 generated iOS SwiftPM files under `MobileApp/iosApp/KotlinMultiplatformLinkedPackage/subpackages/` (kmpauth_firebase, kmpauth_google, kmpnotifier_push_firebase; 203–238 chars) break Windows clones/judges. They belong to exactly the libraries this task removes: after removal, delete those obsolete subpackages (or the whole generated `KotlinMultiplatformLinkedPackage` directory if it is generated output) and confirm no tracked path is over 200 characters.
- **Report (2026-11-22):** Startup anonymous sign-in, analytics, feature flags, push, KMPAuth, ads and subscription init removed; Android Koin bindings switched to NoImpl*; `UserRepository` keeps its API with `TODO(T2.4/T4.1)` auth seam. `google-services` plugin application and placeholder json removed. 18 generated iOS `KotlinMultiplatformLinkedPackage` files untracked + gitignored (planner Option A); no tracked path over 200 chars. CI no longer passes `toJSON(secrets)`. All gates green; desktop console clean; Actions green 5m30s (commits 4025f05, 62e89de, a89f31b, fdd12e6). **Still compiled in but unused** (dependencies deliberately not pruned): Firebase SDKs incl. the Crashlytics Gradle plugin (still applied in androidApp — watch release builds, irrelevant for debug), KMPAuth, KMPNotifier (`api` in `:shared`), AdMob, subscription modules (Adapty/RevenueCat), in-app review, Replicate AI, credits, Room scaffolding. Prune in capstone or if build time hurts.

---

### Phase 2 — Backend Foundation (Ktor, modular monolith)

#### T2.1 — Define module boundaries
- **Status:** Done
- **Depends on:** T0.3
- **Tool:** Claude (design) + Gemini 4 Neon (High) (scaffolding) **[C]+[G:H]**
- **Scope:** Package/module structure for `users`, `shops`, `orders`, `payments`, `notifications` per `best-practices.md` §1. Also add Gradle modules `:libs:core` (via `create_module.sh`; verify its target set) and `:server` (Ktor JVM) per ADR-0001; `:server` must depend on `:libs:core` only, never `:shared`.
- **Also in scope (planner spec 2026-11-22):** `:server` skeleton on Ktor Netty with `GET /health`; port from `PORT` env var (default 8080) for Render; call-ID + structured request logging; consistent `ErrorResponse(code, message)` DTO in `:libs:core` mapped via StatusPages; add `:server:test` to CI. (Boundary-enforcement test deferred to capstone — module rule documented in ADR-0004 and followed by convention.) Logback: `ch.qos.logback:logback-classic:1.5.38` planner-approved (console logging only). Add `kotlin-jvm` plugin alias on the existing kotlin version; no Koin on the server (manual wiring); reuse existing Ktor/serialization aliases.
- **Outcome:** Each module has its own package (`<module>.api` public interfaces, `<module>.internal` implementation), no module imports another's internal classes (by convention for now); `:server` runs locally and answers `/health`; `:server` dependencies contain `:libs:core` but never `:shared`; this structure documented in ADR-0004.
- **Report (2026-11-28):** `:libs:core` (Android, JVM, dormant iOS/web; `jvmToolchain(17)`) and JVM-only `:server` (Netty) created; dependency check proves `:server` depends on `:libs:core` only. Skeleton: `/health`, `PORT` env, CallId + request-ID logging, StatusPages → `ErrorResponse`, five module packages (`api`/`internal`), server tests; `:server:test` added to CI (green, 6m51s). Only new version: logback 1.5.38. Deviations: `id("org.jetbrains.kotlin.jvm")` instead of the catalog alias (alias unused, harmless). Tidy later: duplicate `X-Request-ID` response header. Commits 9372e65..38dadea.

#### T2.2 — Database setup (H2 local/dev, PostgreSQL on Render) [REPLACED]
- **Status:** Done
- **Depends on:** T2.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per ADR-0002: Exposed with embedded H2 in PostgreSQL mode for local dev and tests (no system install; `./gradlew :server:run` works with zero setup), PostgreSQL JDBC selected via config for Render. Migration tooling chosen (Flyway or equivalent), SQL kept PostgreSQL-compatible.
- **Outcome:** Backend starts locally on H2 with no installs; the same migrations run on both H2 and a PostgreSQL instance; DB choice is configuration only.
- **Scope change (2026-11-28):** Replaced by in-memory stores behind repository interfaces + seed data (ADR-0005). No H2/Exposed/PostgreSQL for the contest; real database is capstone T12.8. Outcome now: each module exposes its store through an interface in `<module>/api`; in-memory implementations in `<module>/internal`; data seeded at startup.
- **Report (2026-11-28):** `ServerConfig` (env-driven, secrets redacted in `toString`, ephemeral JWT secret with WARN if unset), manual `AppContainer`, `Application.limenModule(config)`; duplicate `X-Request-ID` header fixed. 4 tests. Commit eab5051.

#### T2.3 — User data model with role field
- **Status:** Done
- **Depends on:** T2.2, T3.1
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** User entity including `isBuyer`/`isSeller` flags or role enum, per `architecture-evolution.md` §3.
- **Outcome:** Schema supports both roles even though MVP UI only ever uses one role per platform; migration applied cleanly.
- **Scope change (2026-11-28):** Roles use `UserRole` from `:libs:core` (T3.1); seeded buyer and shop accounts; in-memory store.
- **Report (2026-11-28):** Users module: `User`/`UserService` api (no password field), `InMemoryUserStore`, JDK PBKDF2-HMAC-SHA256 hasher (16-byte salt, 256-bit, 600k iterations default, constant-time compare, malformed hash -> false), dummy verification for unknown emails; seeded accounts buyer1/buyer2@limen.demo (u-buyer-1/2) and shop1..3@limen.demo (u-seller-1..3), password from config (default `limen-demo-1234`, demo only). 7 tests. Commit d333731.

#### T2.4 — Auth: registration, login, JWT
- **Status:** Done
- **Depends on:** T2.3
- **Tool:** Gemini 4 Neon (High) **[G:H]** (security-sensitive)
- **Scope:** Email/password registration, login, JWT issuance and validation middleware.
- **Outcome:** A client can register, log in, receive a JWT, and access a protected test endpoint with it; passwords hashed with bcrypt/argon2, never plaintext, never logged.
- **Scope change (2026-11-28):** Login only for seeded accounts (no registration); PBKDF2 from the JDK for password hashing; JWT through Ktor auth-jwt — verify the artifact names/versions under the existing Ktor version ref before adding. Claude reviews the role claim and authorization (both models missed it in T0.6).
- **Report (2026-11-28):** Login + JWT: deps `ktor-server-auth`, `ktor-server-auth-jwt` 3.5.2; java-jwt 4.6.0 and jwks-rsa 0.24.1 arrive transitively on both classpaths. HS256, claims iss/aud/sub/roles/iat/exp/jti; verifier enforces issuer, audience, expiry; `validate` loads the user and takes roles FROM THE STORE. `POST /auth/login` (400 on bad input, identical 401 for unknown email vs wrong password, `Cache-Control: no-store`, no emails/passwords logged), `GET /auth/me`; DTOs in `:libs:core` `dto` package. 10 tests. Commit d2acbff. Planner security review: PASSED. Follow-ups: minimum length for a supplied JWT secret (>= 32 chars) and a route-inventory test (added to the T2.6/T2.7 session).

#### T2.5 — Permission/role validation middleware
- **Status:** Done
- **Depends on:** T2.4
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Middleware/guard applied to every endpoint from here on, validating both auth and role.
- **Outcome:** Attempting a shop-only action with a buyer-only token (or vice versa) is rejected server-side, even if the client UI would never normally allow it.
- **Report (2026-11-28):** `Route.requireRole(vararg roles, build)` via `AuthenticationChecked` hook: 401 without principal, 403 `FORBIDDEN` without a listed role; applied to `/auth/me`. 6 tests incl. a forged seller role claim on a buyer account still yielding 403. Commit bdd2525. Also: `:libs:core:jvmTest` added to CI (commit 18d09f7); CI green 5m51s; core has 21 tests, server 28.

#### T2.6 — Shop data model + CRUD
- **Status:** Done
- **Depends on:** T2.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Register shop, location, basic info; basic CRUD endpoints.
- **Outcome:** A shop account can be created and its info updated via API, auth-gated to the owning shop only.
- **Scope change (2026-11-28):** Seeded shops with location/info; read endpoints and a status-toggle endpoint only; no CRUD/registration.
- **Report (2026-11-29):** `ShopStatus`, `CampusLocation` (placeholder centre 30.7333, 76.7794 — change later in one place), `ShopDto`, `UpdateShopStatusRequest` in `:libs:core`; shops module with thread-safe in-memory store, 3 seeded shops (shop-1 Campus Canteen ACCEPTING, shop-2 Chai Point RUSH, shop-3 Roll Express PAUSED; owners u-seller-1..3); `ShopService` api incl. `findMenuItem` for server-side order pricing; `ownerUserId` never in any DTO. Endpoints `GET /shops`, `/shops/{id}`, `/shops/{id}/menu`, `/me/shop`, `PUT /shops/{id}/status` (owner only, 403 otherwise). Fixed a StatusPages bug (explicit 404s were being overwritten with "Route not found") by using `unhandled`. Commits e112af9, 02d480c, 1e2068d.

#### T2.7 — Menu item data model + CRUD
- **Status:** Done
- **Depends on:** T2.6
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Manual menu item CRUD (name, price, image URL string — no file upload, no AI parsing for MVP).
- **Outcome:** A shop can add/edit/remove menu items via API; price stored as decimal-safe/integer type, not float.
- **Scope change (2026-11-28):** Seeded menus; read endpoints only; image URLs.
- **Report (2026-11-29):** Seeded menus: 5 items per shop, prices in paise, `imageUrl` null; `MenuItemDto`; menu endpoint + tests. Same commits as T2.6.

#### T2.8 — Order data model + state machine
- **Status:** Done
- **Depends on:** T2.7, T3.1
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Order entity and lifecycle per ADR-0003 (approve-before-pay): `CREATED → APPROVED → PAYMENT_CONFIRMED → PREPARING → READY → COMPLETED`, terminal `REJECTED`, `APPROVAL_TIMED_OUT`, `PAYMENT_TIMED_OUT`, `CANCELLED`. Transition rules come from `:libs:core` (T3.1), not re-implemented in the server. Server-side approval and payment windows (configurable, demo-friendly defaults) with authoritative timestamps; expiry evaluated on access and by a periodic job. All transitions timestamped and actor-recorded.
- **Outcome:** Invalid transitions are rejected (e.g. `CREATED → PAYMENT_CONFIRMED`, `APPROVED → PREPARING` without verified payment); expiries move orders to the correct timed-out state; payment attempts are refused unless the order is `APPROVED` and in-window.
- **Report (2026-11-29):** Orders module per ADR-0003. Core DTOs (`OrderItemRequest`, `PlaceOrderRequest`, `CompleteOrderRequest`, `OrderDto`); `ServerClock` + test `FakeClock`; `OrderService` api (placeOrder, buyer/shop reads, applyTransition, complete, expireDue, paymentGate, onPaymentVerified, `OrderEventListener`) and an in-memory store with one lock and an audit log. Every transition goes through the core `OrderStateMachine`; prices come from the server menu; amounts snapshotted at creation; expiry is lazy on every read/transition plus a background job (cancelled on stop). OTP: 4 digits, SecureRandom, generated at PAYMENT_CONFIRMED, shown only to the owning buyer while READY, constant-time compare, 5th wrong attempt locks the order. Routes: buyer `POST/GET /orders`, `/orders/{id}`, `/orders/{id}/cancel`; seller `GET /shop/orders`, `/shop/orders/{id}/approve|reject|prepare|ready|cancel|complete`. Foreign orders return 404. Planner code review: PASSED. Known demo risk: a locked order has no unlock path (restart resets in-memory data; capstone: timed unlock). 60 server tests, 28 core tests, CI green 2m52s. Commits 0a020ca..68d7681.

#### T2.9 — Payment + settlement data models
- **Status:** Done
- **Depends on:** T2.8, T3.2
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Payment status and settlement status as separate state machines, per `payment-flow.md` §6–7.
- **Outcome:** Payment attempts, verification state, and settlement records are stored independently of order status — never a single conflated field.
- **Scope change (2026-11-29):** Session D scope: payments module (attempts with the core PaymentStateMachine, report mapping from UPI results, simulated verification gated by config, late-payment flag, refund-pending on post-payment cancel) and settlement records created on order completion (SETTLEMENT_PENDING; mark-settled needs an admin role and moves to capstone); core `ReportedUpiResult`, payment/settlement DTOs and a pure `buildUpiPayUri`; payment routes; also T6.1 server side, T6.2, T6.3, T6.4 (backend), T8.1 and T8.2 integration tests.
- **Report (2026-11-29):** Payments module + settlement per ADR-0003/payment-flow. Core: `ReportedUpiResult`, `PaymentDto`, `PaymentInstructionsDto`, `CreatePaymentResponse`, `ReportPaymentRequest`, `SettlementDto`, pure `buildUpiPayUri` (integer paise formatting, UTF-8 percent-encoding). Server: config `LIMEN_PLATFORM_UPI_ID` (default placeholder `demo@upi`), `LIMEN_PLATFORM_UPI_NAME`, `LIMEN_SIMULATED_VERIFICATION`; `InMemoryPaymentStore` (single lock; attempts via the core `PaymentStateMachine`; amount always from the order snapshot; report mapping SUCCESS->PAYMENT_REPORTED, FAILURE->PAYMENT_FAILED, SUBMITTED/NO_RESPONSE->UNKNOWN, never downgrades, late success flags `requiresAttention`); simulated verification calls `orderService.onPaymentVerified` FIRST, then marks VERIFIED, `verificationMode` always "SIMULATED"; listeners create one SETTLEMENT_PENDING settlement per completed order and move a verified payment to REFUND_PENDING on post-payment cancel. Routes: `POST /orders/{id}/payments`, `GET /orders/{id}/payment`, `POST /payments/{id}/report`, `POST /payments/{id}/simulate-verification`, `GET /shop/settlements`. Planner code review: PASSED. Counts: core 34 tests, server 73 tests, CI green 2m35s. Commits c738903..7c2de92.

#### T2.10 — Idempotency handling
- **Status:** Done
- **Depends on:** T2.9
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Payment report and order approve safe against duplicate calls (idempotency key / payment-attempt ID); other endpoints rely on state-machine guards (invalid transitions rejected). Broader idempotency moves to capstone.
- **Outcome:** Sending the same payment-report request twice (same payment-attempt ID) does not double-process or duplicate records.
- **Report (2026-11-29):** Order approve/transition idempotency done (repeating the same transition returns the unchanged order; conflicting requests get 409 INVALID_TRANSITION). Payment-report idempotency is delivered with T2.9 (session D).
- **Report (2026-11-29):** Idempotency delivered: order transitions (repeat returns unchanged order) and payment report (duplicate/conflicting reports return Unchanged, never downgrade).

---

### Phase 3 — Shared KMP Code (domain/DTOs/money in `:libs:core`; API client + UI state in `:shared`, per ADR-0001)

#### T3.1 — Domain models/enums
- **Status:** Done
- **Depends on:** T2.1 (resequenced: runs before T2.3; the server uses these enums)
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Order/payment/settlement status enums, user role enum — defined once in `:libs:core` and used directly by `:server` and the apps (no mirroring). Also the pure, unit-tested order-transition rules from ADR-0003 (allowed transitions table; no I/O).
- **Outcome:** Shared enums compile and are used identically by both Android and Desktop code — no duplicated/divergent definitions per platform.
- **Report (2026-11-28):** Enums (`UserRole`, `OrderStatus`, `PaymentStatus`, `SettlementStatus`, `TransitionActor`, `OrderListSection`), `OrderStateMachine` (12 edges, 5 terminals), `PaymentStateMachine`, `SettlementStateMachine`, `TimeoutPolicy` (approval 180 s, payment 300 s, inclusive boundary), `expiredStatus`, `canStartPayment`, `listSection()`; package `...core.domain`. 10 tests (exhaustive 300-combination order table against a literal expected set, 81 payment pairs, 9 settlement pairs, boundaries, JSON round trip). Matches ADR-0003. Commit ec541d2.

#### T3.2 — Order + commission calculation logic
- **Status:** Done
- **Depends on:** T3.1
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Shared calculation logic, decimal-safe money type (no `Double`), per `payment-flow.md` §8.
- **Outcome:** Given an order amount and commission rate, produces correct customer amount / shop payable / platform commission; unit-tested against known examples (e.g. ₹105/₹100/₹5).
- **Report (2026-11-28):** `Money` (@Serializable value class, paise Long, half-up basis points, overflow checks, bare JSON number), `OrderLine` (qty 1..99), `OrderAmounts` (invariant enforced in `init`), `calculateOrderAmounts` (default 500 bps; customerPays = subtotal + commission, shopPayable = subtotal); package `...core.money`. 9 tests incl. a 10,005-case invariant sweep. Android target compiles. Commit 45497d1. **CI gap found:** `pr_checks.yml` runs `:shared:jvmTest`, `:shared:testAndroidHostTest` and `:server:test` but NOT `:libs:core:jvmTest`; fixed in the next backend session.

#### T3.3 — `PaymentRepository` interface
- **Status:** Done
- **Depends on:** T3.2
- **Tool:** Claude designs, Gemini 4 Neon (High) implements **[C]+[G:H]**
- **Scope:** Interface per `payment-flow.md` §9 (`createPayment`, `verifyPayment`).
- **Outcome:** Interface defined in `commonMain`; MVP implementation (UPI-intent-backed) and future-gateway implementation are both pluggable without changing callers.
- **Report (2026-11-29):** `PaymentRepository` interface in `:libs:core` (`createPayment`, `reportPayment`, `verifyPayment`, `latestPayment`, all `Result`), fake-implementation test. Commit 302ba91.

#### T3.4 — Shared API client
- **Status:** Done
- **Depends on:** T2.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** HTTP client wrapping all backend endpoints, shared across platforms.
- **Outcome:** Both Android and Desktop call the same client code for any backend interaction — no platform-specific duplicate networking code for shared endpoints.
- **Report (2026-11-29):** `:shared` now depends on `:libs:core` (`api(projects.libs.core)`, the only build edit; `:server` still has no `:shared`). Added `ApiException`, in-memory `SessionStore` (token redacted in toString, no disk persistence), `ServerEndpointStore` (defaults: Android `http://10.0.2.2:8080`, Desktop `http://localhost:8080`; editable), dedicated `LimenHttpClientFactory` with NO Logging plugin (Koko's `HttpClientFactory` logs everything at ALL and is left unused — prune later), `LimenApiClient` (one method per endpoint, bearer from session, 401 on an authenticated call signs out and emits `sessionExpired`), concrete `AuthRepository`, `ShopRepository`, `OrderRepository`, `RemotePaymentRepository : PaymentRepository`, Koin wiring, `UserRepository` seam over the session, debug-only `usesCleartextTraffic` manifest. 11 new shared tests incl. a log-capture test proving the JWT and password never reach any log. Commits 51f7563..977b0e6. **Flaky test fixed:** CI exposed that `AuthRoutesTest.meWithTamperedTokenReturnsUnauthorized` changed the LAST character of the base64url HMAC signature, whose last 2 bits are padding, so about 1 time in 16 the tampered token decoded to identical bytes and was (correctly) accepted. Now tampers the first character (all 6 bits are data); commit 47b4eff. Follow-up: scan the other tests for last-character tampering. CI green 3m07s (core 35 tests, server 73).

#### T3.5 — Shared UI state models [REMOVED]
- **Status:** Changed
- **Depends on:** T3.4
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** State classes representing screen state (loading/error/data) exposed from shared code.
- **Outcome:** Platform UIs consume these state models rather than re-deriving their own from raw API responses.
- **Scope change (2026-11-28):** Removed; UI state lives with each screen task.

#### T3.6 — Unit tests on shared module [MERGED INTO T3.1–T3.3]
- **Status:** Changed
- **Depends on:** T3.1–T3.5
- **Tool:** Gemini 4 Neon (Med) writes, Claude reviews coverage against known edge cases **[G:M]**
- **Scope:** Tests for state transitions, commission calc edge cases, serialization.
- **Outcome:** Highest-leverage test suite in the project (per `best-practices.md` §5) is green; includes at least the edge cases already identified in `payment-flow.md` §12.
- **Scope change (2026-11-28):** Merged: tests are written with T3.1–T3.3.

---

### Phase 4 — Android App (Buyer Flow)
*Use Koko's generators for initial screen scaffolding before handing structure to Gemini 4 Neon.*

#### T4.1 — Register/sign in + location permission
- **Status:** Done
- **Depends on:** T2.4, T1.3
- **Tool:** Koko generator → Gemini 4 Neon (Med) **[K]→[G:M]**
- **Scope:** Registration/login screens; location permission request with manual-entry fallback if denied.
- **Outcome:** A new user can register, log in, and either grant location or manually enter one, landing on the home screen either way.
- **Scope change (2026-11-28):** Sign-in only; no location permission; fixed campus point. Android must allow cleartext HTTP to `10.0.2.2`/localhost for local development (network security config scoped to those hosts, ADR-0005).
- **Report (2026-11-30):** Android entry shows only the buyer flow (`getPlatform() == Android` -> `BuyerNavigation`); `BuyerLoginScreen/ViewModel` requires the BUYER role (a seller session is rejected and signed out with the customer-app message), editable Server URL, session-expired message. No location permission (fixed campus point, per the cut list). Verified on the emulator. Commit 673e085.

#### T4.2 — Home screen: radius-based shop list
- **Status:** Done
- **Depends on:** T4.1, T2.6
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Shop list within a fixed 500m radius (no slider for MVP).
- **Outcome:** Only shops within 500m of the user's (or manually entered) location appear, matching the backend radius query.
- **Scope change (2026-11-28):** All seeded shops sorted by distance from a fixed campus point; no radius filter.
- **Report (2026-11-30):** Shop list sorted by haversine distance from the campus centre (`distanceMeters`/`formatDistance` in `:libs:core`, 9 tests), 10 s auto-refresh, failed refresh keeps data. Verified: Campus Canteen 67 m, Chai Point 145 m, Roll Express 193 m; a status change made from PowerShell appeared in about 10 s. Commits 8e72eb9, 133def2.

#### T4.3 — Shop list sort/filter
- **Status:** Done
- **Depends on:** T4.2
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Status tag, avg prep time, distance sort (default and only sort for MVP), hide-not-accepting-by-default filter.
- **Outcome:** Distance sort orders correctly; toggling the filter shows/hides not-accepting shops as specified in `functional-requirements.md` §1.1.
- **Report (2026-11-30):** Status tags (Accepting / Busy — slower / Not accepting), ~prep minutes, distance, "Show shops that aren't accepting orders" switch default OFF; distance is the only sort (alphabetical/rating cut). Verified.

#### T4.4 — Shop detail + menu display
- **Status:** Done
- **Depends on:** T4.3, T2.7
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Shop detail page listing menu items with name/price/photo.
- **Outcome:** Tapping a shop from the list shows its full current menu.
- **Report (2026-11-30):** Shop detail: header, menu with first-letter avatars, Add -> quantity stepper; PAUSED shop shows the banner and disabled controls; unavailable items have no control. Verified.

#### T4.5 — Cart (single-shop)
- **Status:** Done
- **Depends on:** T4.4
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Add/remove items, single-shop cart only.
- **Outcome:** Cart correctly totals items from one shop; attempting to add from a second shop is handled explicitly (e.g. prompt to clear cart) rather than silently mixing shops.
- **Report (2026-11-30):** Single-shop `CartStore` (1..99 per line, at most 20 lines, clears on sign-out, cross-shop dialog Keep/Start new), Cart screen with Subtotal / Platform fee (5%) / Total from the core calculator. Verified: 2 x Masala Dosa + 1 Veg Sandwich = ₹220 + ₹11 = ₹231.00. "Place order" is a disabled placeholder until F2. 108 shared JVM tests, CI green 3m29s. Live check found and fixed two UI bugs (literal `\'` in Compose string resources; IME inset padding pushing screens up) in 46792b9. **Connectivity finding:** the emulator could NOT reach `http://10.0.2.2:8080` (timeout) although the server listened on 0.0.0.0; `adb reverse tcp:8080 tcp:8080` plus Server URL `http://127.0.0.1:8080` worked at once. README must document this fallback (also the route for a physical phone over USB). Possible Windows firewall cause, not investigated.

#### T4.6 — Place order → pending state
- **Status:** Done
- **Depends on:** T4.5, T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Order placement flow, pending/approval-wait UI.
- **Outcome:** Placing an order creates a backend order record in `CREATED` state and shows the user a waiting state.
- **Report (2026-12-01):** Cart "Place order" enabled: sends only menuItemId + quantity (test asserts no price fields), busy guard, friendly error mapping, clears the cart and navigates to `OrderStatus(orderId)` replacing the Cart so Back returns to the shop list. Commit efaa55d.

#### T4.7 — UPI intent payment module
- **Status:** Done
- **Depends on:** T4.6, T3.3
- **Tool:** Gemini 4 Neon (High) (security/correctness-sensitive) **[G:H]**
- **Scope:** `androidMain` UPI intent builder, app chooser launch, activity-result parsing, per `payment-flow.md` §3–5.
- **Outcome:** Tapping Pay launches the device's installed UPI apps with the correct amount/payee; all response cases from §5 (success/failure/submitted/closed/no-response) are handled without crashing or mis-recording status.
- **Report (2026-12-02):** Android launcher in `App.android.kt`: `ActivityResultLauncher`, `Intent.createChooser` over `ACTION_VIEW upi://pay`, `resolveActivity` check with `<queries>` for the `upi` scheme, single in-flight guard, raw response never logged; pure `parseUpiResponse` (case-insensitive keys, first occurrence wins, unknown status -> NO_RESPONSE, ref truncated to 64). Real handoff verified on a phone with Google Pay, BHIM and Amazon Pay: the chooser lists all three and they open with the right amount and note. Commits 4ea5142, d63b404. Known issue: `buildUpiPayUri` percent-encodes `@` in `pa` (`%40`); BHIM showed it literally and rejected the payee (fix in the next session, ADR-0006).

#### T4.8 — Payment status UI
- **Status:** Done
- **Depends on:** T4.7
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** UI states: reported/pending, failed, processing/unknown, verified.
- **Outcome:** Each backend payment status maps to a distinct, correctly-labeled UI state — simulated-verification state is honestly labeled, not presented as a real bank confirmation.
- **Report (2026-12-02):** Payment panel for every PaymentStatus plus the "No UPI app found" dialog with a clearly labeled DEMO fallback, self-reported "I completed the payment", DEMO "simulate bank verification" and the persistent "Verification mode: SIMULATED (demo)" label. Emulator (no UPI app) full loop PASSED (approve -> demo payment -> demo verify -> prepare -> ready -> OTP -> picked up). Gap found: after UNKNOWN or PENDING there is no way to retry except cancelling the order (fix next session: confirmed self-reported "I didn't pay — try again"). Commits 56b7898, 8118d25, cda0141 (buyer login keyboard layout), 68da0f1.

#### T4.9 — Order status tracking screen
- **Status:** Done
- **Depends on:** T4.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Approved → paid → preparing → ready → picked up, reflected live (via polling, per T7.1).
- **Outcome:** Screen updates to match backend order status within one polling interval.
- **Report (2026-12-01):** `OrderStatusScreen`/`ViewModel`: 2 s polling that stops on terminal status, 404 or VM clear; six-step stepper; red failure cards (rejected / approval timed out / payment timed out / cancelled); server-clock countdown; server amounts; buyer cancel only in CREATED/APPROVED with confirmation and INVALID_TRANSITION refresh. Disabled "Pay with UPI" placeholder in APPROVED (payment arrives in F2b). Commits a53c4ff, 5e01d66. Verified on the emulator: approval timeout card at 25 s, full happy path, buyer cancel, shop reject.

#### T4.10 — OTP pickup screen
- **Status:** Done
- **Depends on:** T4.9
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Display 4-digit OTP to the user once order is ready.
- **Outcome:** OTP shown clearly; matches the OTP the shop will enter to close the order.
- **Report (2026-12-01):** Pickup code card shown only when status is READY and an OTP is present; OTP stripped from the stored `OrderDto` copy, redacted in `toString()`, absent from logs (capturing logger test). Verified live: 4 digits at READY, removed after pickup.

#### T4.11 — Order history + Timed Out list
- **Status:** Done
- **Depends on:** T4.10
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** History (paid/valid orders only), separate Timed Out list per `functional-requirements.md` §1.1.
- **Outcome:** A timed-out order never appears in history; a completed/paid order never appears in Timed Out.
- **Report (2026-12-02):** My Orders screen (entry from the shop list top bar): sections Active / Completed / Timed out / not completed, newest first, 5 s polling, empty and connection states; pure `groupBuyerOrders`; tapping a row opens `OrderStatus`. Verified on the phone: after swiping the app away and signing in again, the APPROVED order was under Active with a working Pay button. Commit f8ec6c9.

#### T4.12 — Timeout handling UI
- **Status:** Done
- **Depends on:** T4.11
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Approval-timeout and payment-timeout UI, one-tap re-order.
- **Outcome:** An expired order visibly moves to Timed Out and offers a one-tap path back to ordering the same items again.
- **Report (2026-12-02):** "Order again" on timed-out/rejected/cancelled orders via pure `buildReorder` (current names and prices, skips missing/unavailable items, refuses a PAUSED shop, caps) with a cart-replace confirmation and cart notices for changed prices/skipped items. Verified on the phone after a 40 s approval timeout. Also in session F3: `@` kept literal in the UPI payee (`buildUpiPayUri`), confirmed self-reported "I didn't pay — try again" for PENDING/UNKNOWN, DEMO banner on the shop app, connection hint on buyer login. BHIM now shows the payee correctly but briefly says "request type not supported" and does not return; cause not established (ADR-0006). 159 shared tests, CI green 4m55s. Commits 54044b2..3f9e687.

---

### Phase 5 — Windows Desktop App (Shop Counter Flow)
*Same note as Phase 4 — Koko generators first for screen scaffolding.*

#### T5.1 — Shop register/sign in
- **Status:** Done
- **Depends on:** T2.4, T1.3
- **Tool:** Koko generator → Gemini 4 Neon (Med) **[K]→[G:M]**
- **Scope:** Registration/login for shop accounts, basic info + location entry.
- **Outcome:** A shop can register, log in, and set up basic profile info from the desktop app.
- **Scope change (2026-11-28):** Sign-in only (seeded shop account).
- **Report (2026-11-29):** Desktop entry shows only the shop flow (`getPlatform() == Desktop` -> `ShopNavigation` with `ShopLogin` and `ShopDashboard`; Koko starter tabs unreachable; Android unchanged). `ShopLoginScreen`: email, masked password, collapsed Server URL section, error messages from the server, Enter submits, rejects non-SELLER sessions (signs out, shop-app message), session-expired message, footer "Customer payments are supported on the Android app only." Window "Limen Shop" 1200x760. 5 tests. Commit c4cef05.

#### T5.2 — Manual menu upload UI [REMOVED]
- **Status:** Changed
- **Depends on:** T5.1, T2.7
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Add/edit/remove menu items with name, price, image URL (no file upload for MVP).
- **Outcome:** Changes made here are reflected in the Android buyer app's menu view.
- **Scope change (2026-11-28):** Removed; menus are seeded. Moves to capstone.

#### T5.3 — Live status toggle
- **Status:** Done
- **Depends on:** T5.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Accepting / Paused / Rush toggle.
- **Outcome:** Toggling status here changes what buyers see on the Android shop-list/detail screens in near-real-time (per polling interval).
- **Report (2026-11-29):** Status chips Accepting/Paused/Rush update from the server response; failure keeps the old value and shows the message. Verified live. Part of commit f9c2783/e6812ac.

#### T5.4 — Order queue screen
- **Status:** Done
- **Depends on:** T5.3, T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Incoming order queue, Approve/Reject, alert on new order.
- **Outcome:** A new order appears in the queue promptly with a noticeable alert; approve/reject correctly updates order state.
- **Report (2026-11-29):** Read-only board done: columns New / Waiting for payment / To prepare / Preparing / Ready for pickup plus a collapsed Recent (last 10); cards show short id, buyer, items, "You receive" (shopPayable), server-clock countdown (pure `OrderCountdown` helper); polling every 3 s with a connection-lost banner. Verified live: order appeared in about 3 s and the countdown ticked down. 66 shared JVM tests, CI green 3m31s. Remaining (session E2): approve/reject/prepare/ready/cancel actions, OTP dialog, new-order alert, settlement summary. Notes: `generate_screen.sh` was skipped (bash script, Gemini had no bash) and the feature layout was created by hand with Koko's insertion markers preserved. Seed inconsistency to fix later: shop1's account display name is "Campus Chai & Snacks" while its shop is "Campus Canteen" (align seller display names with shop names in the users seed).
- **Report (2026-11-30):** Session E2: per-status actions (Approve/Reject; Start preparing/Cancel with confirmation; Mark ready/Cancel), per-order busy guard, "This order just changed. Refreshing…" on INVALID_TRANSITION/NOT_FOUND, new-order banner + NEW chip (10 s) + one sound per poll batch, first poll silent, Sound on/off toggle, header "Pending settlement: ₹X (n orders)" polled every 15 s. Sound is a `NewOrderAlert` interface with a no-op default and a JDK `Toolkit.beep()` desktop binding (no expect/actual, no dependency). Manual end-to-end check on the user's machine passed (banner, beep, approve -> waiting -> paid -> preparing -> ready -> wrong OTP twice (4 then 3 attempts left) -> correct OTP -> Recent/Completed, settlement ₹160.00; reject path also verified). 85 shared JVM tests, CI green 3m38s. Commits bf54c4e..478e2f8.

#### T5.5 — Mark "Prepared" action
- **Status:** Done
- **Depends on:** T5.4
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Action that flips order to "ready," triggers buyer notification.
- **Outcome:** Buyer's Android app reflects "ready for pickup" promptly after this action.
- **Report (2026-11-30):** "Start preparing" / "Mark ready" actions on the card (PAYMENT_CONFIRMED -> PREPARING -> READY); verified live.

#### T5.6 — OTP entry at pickup
- **Status:** Done
- **Depends on:** T5.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Shop enters the OTP shown on the buyer's phone to close the order.
- **Outcome:** Correct OTP closes the order (`COMPLETED`); incorrect OTP is rejected with a clear error, no silent failure.
- **Report (2026-11-30):** Pickup OTP dialog: digits only, max 4, enabled at exactly 4, INVALID_OTP keeps it open with attempts left, OTP_LOCKED disables input; OTP redacted in UiState toString, cleared after every outcome, never logged (log-capture test); the OTP is never displayed on the shop side.

#### T5.7 — Shop order history [REMOVED]
- **Status:** Changed
- **Depends on:** T5.6
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Plain list of past orders for the shop (no filtering/search).
- **Outcome:** Matches the buyer-side history for the same orders (status-consistent across both apps).
- **Scope change (2026-11-28):** Removed; moves to capstone.

#### T5.8 — Payment-screen placeholder
- **Status:** Done
- **Depends on:** T5.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Honest "Payments are currently supported on the Android app only" message, per `payment-flow.md` §2.
- **Outcome:** No broken or fake payment control ever appears on the Windows build; message reads as intentional design, not a missing feature.
- **Report (2026-11-30):** Login footer "Customer payments are supported on the Android app only." present and verified.

---

### Phase 6 — Payment Flow Integration

#### T6.1 — Wire Android UPI flow to backend end-to-end
- **Status:** Done
- **Depends on:** T4.7, T2.9, T2.10
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Full connection from intent launch through to backend `PAYMENT_REPORTED` recording.
- **Outcome:** A real UPI payment attempt (even a small real-money test) correctly reaches `PAYMENT_REPORTED` in the backend with correct amount and order linkage.
- **Report (2026-11-29):** Server side done (payment endpoints, `buildUpiPayUri` in core). Android intent launch and result parsing remain (T4.7/T6.1 client).
- **Report (2026-12-02):** Client side done and verified on a device: real UPI intent launch, response parsing, reporting, simulated verification. Real money transfer was NOT demonstrated: Google Pay showed "You've exceeded the bank limit for this payment" after the PIN (also with the placeholder payee), Amazon Pay showed a technical error and returned an explicit FAILURE (recorded as PAYMENT_FAILED; Try again worked), BHIM rejected the payee because of the `%40` encoding. Back/cancel without a response was recorded as UNKNOWN, never as failed. The causes of the Google Pay and Amazon Pay rejections are NOT established (ADR-0006). CI green 3m04s.

#### T6.2 — Simulated-verification action
- **Status:** Done
- **Depends on:** T6.1
- **Tool:** Gemini 4 Neon (High) implements, **Claude reviews specifically for honest labeling before merge**
- **Scope:** Explicit, clearly-labeled manual/demo action moving `PAYMENT_REPORTED → VERIFIED`.
- **Outcome:** The action is unmistakably labeled as simulated in any UI/admin surface that triggers it — never presented as if it were an automated bank confirmation.
- **Report (2026-11-29):** Simulated verification: explicit endpoint, config-gated, labeled `verificationMode: "SIMULATED"`, logged by attempt id. UI must label it DEMO (T4.8).

#### T6.3 — Shop "paid" signal only after VERIFIED
- **Status:** Done
- **Depends on:** T6.2
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** The "order is paid, start preparing" signal and the `APPROVED → PAYMENT_CONFIRMED → PREPARING` gate are triggered strictly by `VERIFIED` payment status. (The earlier new-order approval alert, T5.4, is sent at `CREATED` by design and carries no payment claim.)
- **Outcome:** A shop never sees an order as paid, and cannot move it to `PREPARING`, before verification has actually happened — testable by holding verification and confirming the order stays `APPROVED`.
- **Report (2026-11-29):** Shop gets no "paid" state and cannot `prepare` before verification (409 INVALID_TRANSITION); covered by the T8.1 test.

#### T6.4 — Manual shop settlement recording
- **Status:** Done
- **Depends on:** T6.3
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Record settlement amount/status manually for MVP.
- **Outcome:** Settlement record exists per completed order, status moves `NOT_DUE → SETTLEMENT_PENDING → SETTLED` correctly.
- **Scope change (2026-11-28):** Backend-only settlement record + mark-settled endpoint; no UI.
- **Report (2026-11-29):** Backend-only settlement: one SETTLEMENT_PENDING record per completed order (amount = shopPayable); `GET /shop/settlements` for the owning seller. Mark-settled needs an admin role — capstone.

#### T6.5 — Automate 4 MVP payment test cases [MERGED INTO T8.1/T8.2]
- **Status:** Changed
- **Depends on:** T6.1–T6.4
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Automate `payment-flow.md` §12 cases #1 (simulated success → PAYMENT_CONFIRMED), #6 (duplicate Pay tap), #7 (duplicate report idempotency), #8 (shop notified only after verification). Cases #2–5, #9, #10 are documented as manual/capstone checks.
- **Outcome:** The 4 automated cases pass; any failure is logged as a report with error + fix per `task-tracking-workflow.md` §3.
- **Scope change (2026-11-28):** Merged into T8.1/T8.2.

---

### Phase 7 — Notifications

#### T7.1 — Polling-based status updates
- **Status:** Done
- **Depends on:** T3.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Client-side polling at a reasonable interval for order/payment status.
- **Outcome:** Status changes on one platform are reflected on the other within one polling interval; documented in code comments as an intentional MVP shortcut (per `tech-stack.md` §6), with the queue-based replacement already scoped as T15.5.
- **Report (2026-11-29):** Shop side polling done (3 s). Buyer-side order status polling comes with the Android screens.
- **Report (2026-11-30):** Shop side done (3 s order polling, 15 s settlements). Buyer-side polling comes with the Android order status screen.
- **Report (2026-12-01):** Polling in both apps: shop dashboard 3 s, buyer order status 2 s; documented MVP shortcut (queue-based delivery is capstone T15.5). 124 shared JVM tests, CI green 4m08s. Polish noted: `BuyerLoginScreen` still uses `safeDrawingPadding()` and stays shifted after the keyboard closes on API 37 (fix in F2b); emulator restarts reset `adb reverse` and the in-memory Server URL.

---

### Phase 8 — Quality Gates & Testing

#### T8.1 — Integration tests on the core loop
- **Status:** Done
- **Depends on:** T6.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Automated test of place order → approve → pay → pickup.
- **Outcome:** Test suite passes reliably (not flaky) against the backend.
- **Report (2026-11-29):** `CoreLoopIntegrationTest`: place → approve → pay → report → premature prepare 409 → simulated verify → prepare → ready → OTP visible to buyer only → wrong OTP 400 → correct OTP completes → settlement 16000 paise. Nov 30 checkpoint met on Nov 29.

#### T8.2 — Edge-case tests
- **Status:** Done
- **Depends on:** T8.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Expired approval, expired payment window, duplicate payment report. Order-flooding limits moved to capstone (T13.6) and documented as an MVP shortcut.
- **Outcome:** Each of the three loopholes (the payment-timeout race, duplicate delivery and expired-approval cases named in `best-practices.md` §5) has a passing test. (Capstone tasks that cited the missing `System Analysis & Improvements.md` now cite `functional-requirements.md` §2.)
- **Report (2026-11-29):** `EdgeCaseIntegrationTest` (5 tests): approval timeout, payment timeout, late payment (`requiresAttention`, verification refused, order stays PAYMENT_TIMED_OUT), duplicate report idempotent, re-order after timeout.

#### T8.3 — Full Koko quality gate run
- **Status:** Not Started
- **Depends on:** T8.2
- **Tool:** Koko **[K]**
- **Scope:** Format, unit, screenshot, Android debug build + Desktop compile — whole project (never `check`/`build`).
- **Outcome:** All four gates pass clean.

#### T8.4 — Fix issues from T8.1–T8.3
- **Status:** Not Started
- **Depends on:** T8.3
- **Tool:** Whichever tool is appropriate per the specific failure
- **Scope:** Address anything surfaced.
- **Outcome:** All gates green, all tests passing, before moving to deployment.

---

### Phase 9 — Hosting & Deployment (Contest)

#### T9.1 — Provision DB + deploy to Render
- **Status:** Changed
- **Depends on:** T8.4
- **Tool:** Manual (you) + Gemini 4 Neon (Med) for config
- **Scope:** Production Postgres + Ktor backend on Render free tier, migrations run.
- **Outcome:** Backend reachable at a public Render URL, schema matches latest migrations.
- **Scope change (2026-11-28):** STRETCH only (Dec 4 checkpoint). Dockerfile + Render with the in-memory seeded store; no PostgreSQL.

#### T9.2 — Point clients at Render, smoke-test
- **Status:** Changed
- **Depends on:** T9.1
- **Tool:** Manual (you)
- **Scope:** Update Android/Desktop build configs to the Render URL; run the full core loop against it.
- **Outcome:** Complete order loop works end-to-end against the real deployed backend, not just localhost.
- **Scope change (2026-11-28):** STRETCH. Default path is the README local-run instructions.

#### T9.3 — Seed demo data [MERGED INTO T2.6/T2.7]
- **Status:** Changed
- **Depends on:** T9.2
- **Tool:** Manual (you) + Gemini 4 Neon (Med) for a seed script
- **Scope:** Demo shops/menus for the screencast.
- **Outcome:** A believable, varied set of shops/menus exists in the deployed environment, ready for recording.
- **Scope change (2026-11-28):** Merged into T2.6/T2.7 seeding; demo accounts listed in the README.

---

### Phase 10 — Documentation & Submission Prep

#### T10.1 — README
- **Status:** Not Started
- **Depends on:** T9.3
- **Tool:** Claude drafts and reviews **[C]**
- **Scope:** Install/run instructions for both targets, key feature walkthrough.
- **Outcome:** A judge with zero prior context can follow it and get both apps running, per contest rules' explicit requirement.

#### T10.2 — Screencast (3–5 min)
- **Status:** Not Started
- **Depends on:** T9.3 **(∥ with T10.1)**
- **Tool:** Manual (you)
- **Scope:** Demonstrate main features using seeded data.
- **Outcome:** Recording covers the full core loop on both platforms within the time limit.

#### T10.3 — 300-word essay
- **Status:** Not Started
- **Depends on:** —
- **Tool:** Claude drafts, you finalize **[C]**
- **Scope:** Background, idea, tech stack, per contest Step 3.
- **Outcome:** Essay is exactly within the word limit, truthful, and covers all required elements.

#### T10.4 — Final repo/license check
- **Status:** Not Started
- **Depends on:** T10.1–T10.3
- **Tool:** Claude reviews **[C]**
- **Scope:** Confirm no pre-contest commits, LICENSE present and correct.
- **Outcome:** Repo is fully contest-compliant per `Kmp_requirements.txt`.

#### T10.5 — Resume update (contest-stage)
- **Status:** Not Started
- **Depends on:** — **(∥ with T10.1–T10.3)**
- **Tool:** Claude drafts **[C]**
- **Scope:** Initial capstone project entry reflecting MVP state.
- **Outcome:** Resume line ready; will be revised again at full capstone completion (T17.3).

---

### Phase 11 — Contest Submission

#### T11.1 — Submit
- **Status:** Not Started
- **Depends on:** T10.4
- **Tool:** Manual (you)
- **Scope:** Submit GitHub link + essay via the official form before Dec 7, 2026, 23:59 CET.
- **Outcome:** Submission confirmation received.

---

## PART 2 — CAPSTONE TRACK

### Phase 12 — AWS Migration

#### T12.1 — Review project for AWS deployment changes
- **Status:** Not Started
- **Depends on:** T11.1
- **Tool:** Claude **[C]**
- **Scope:** List concrete changes needed vs. the Render setup.
- **Outcome:** Written list, becomes the basis for T12.2–T12.6.

#### T12.2 — AWS account + least-privilege IAM
- **Status:** Not Started
- **Depends on:** T12.1
- **Tool:** Manual (you), Claude reviews policy design **[C]**
- **Scope:** Account setup, IAM users/roles scoped to what's actually needed.
- **Outcome:** No IAM user/role has broader permissions than its task requires; documented.

#### T12.3 — Manual EC2 deploy (no Docker)
- **Status:** Not Started
- **Depends on:** T12.2
- **Tool:** Manual (you)
- **Scope:** Launch EC2, get Ktor running on it directly.
- **Outcome:** Backend reachable via the EC2 instance's address, running without containerization.

#### T12.4 — Dockerfile + local WSL run
- **Status:** Not Started
- **Depends on:** T12.3
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Working Dockerfile, verified locally in WSL.
- **Outcome:** Container runs identically to the manual EC2 setup.

#### T12.5 — Push to ECR, deploy on EC2/ECS
- **Status:** Not Started
- **Depends on:** T12.4
- **Tool:** Manual (you) + Gemini 4 Neon (Med) for scripts
- **Scope:** Registry push, container deployment.
- **Outcome:** Backend running as a container on AWS, reachable publicly.

#### T12.6 — CI/CD auto-deploy on push to main
- **Status:** Not Started
- **Depends on:** T12.5
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** GitHub Actions: build image, push, redeploy on push to `main`.
- **Outcome:** A push to `main` results in a redeployed, updated container without manual steps.

#### T12.7 — Pause/resume cost pattern
- **Status:** Not Started
- **Depends on:** T12.6
- **Tool:** Manual (you)
- **Scope:** Process for stopping EC2/scaling ECS to zero between sessions; Render kept running as the public demo.
- **Outcome:** Documented routine; AWS costs stay controlled, Render link stays always-available.

---

### Phase 13 — Capstone Phase A (Harden the Core)

#### T13.1 — KYC/business registration
- **Status:** Not Started
- **Depends on:** — (external, parallel to everything else in Phase 13+)
- **Tool:** Manual (you) — external process, not delegable
- **Scope:** Required before any real payment gateway integration.
- **Outcome:** Business legally able to onboard with a payment aggregator. **Status tracked as Blocked until resolved — not estimated as a dev task.**

#### T13.2 — Real payment gateway integration
- **Status:** Not Started
- **Depends on:** T13.1, T3.3
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Replace MVP `PaymentRepository` implementation with Razorpay Route (or chosen aggregator).
- **Outcome:** Real, verified (not simulated) payment confirmation via gateway webhook; order-management code unchanged.

#### T13.3 — Transaction-fee-aware logic
- **Status:** Not Started
- **Depends on:** T13.2
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Minimum order value for card payments, or wallet batching.
- **Outcome:** Small orders don't lose money to gateway fees.

#### T13.4 — In-app wallet
- **Status:** Not Started
- **Depends on:** T13.3
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Closed-loop balance, load once, spend across orders.
- **Outcome:** Users can load balance and pay from it with zero per-order gateway fees; instant refunds possible from wallet balance.

#### T13.5 — GPS-verified "order not ready" dispute
- **Status:** Not Started
- **Depends on:** T13.2
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per `functional-requirements.md` §2 Phase A (GPS-verified dispute flow).
- **Outcome:** User can dispute a falsely-marked-prepared order only when GPS-verified at the shop location.

#### T13.6 — Fraud/abuse controls
- **Status:** Not Started
- **Depends on:** T2.10
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Pending-order limits, auto-suspend after repeated no-pay timeouts, per `functional-requirements.md` §2 Phase A (fraud/abuse controls). Also owns the order-flooding rate limits moved out of MVP T8.2.
- **Outcome:** A scripted flood of fake orders is throttled; repeat offenders are suspended automatically.

#### T13.7 — Scheduled "break slot" booking
- **Status:** Not Started
- **Depends on:** T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per `functional-requirements.md` §2 Phase A — order enters kitchen queue at `break_time - avg_prep_time`.
- **Outcome:** Food scheduled for a future break isn't started immediately; arrives fresh near pickup time.

#### T13.8 — Partial rejection / substitution
- **Status:** Not Started
- **Depends on:** T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per `functional-requirements.md` §2 Phase A (partial rejection / item substitution).
- **Outcome:** Shop can reject one item in a multi-item order without rejecting the whole order.

#### T13.9 — Unclaimed food holding-window logic
- **Status:** Not Started
- **Depends on:** T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per `functional-requirements.md` §2 Phase A — defined holding window, auto-complete with no refund after.
- **Outcome:** An order not picked up within the configured window auto-resolves per policy, without manual intervention.

---

### Phase 14 — Capstone Phase B (Product Depth)

#### T14.1 — Reviews + reputation
- **Status:** Not Started
- **Depends on:** Phase 13 stable
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Acceptance-rate and on-time-delivery based scoring.
- **Outcome:** Shops display a reputation signal derived from real order history, not just star ratings.

#### T14.2 — Live queue token board
- **Status:** Not Started
- **Depends on:** T2.8
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** "Preparing" / "Ready for Pickup" columns.
- **Outcome:** Matches the live queue token board described in `functional-requirements.md` §2 Phase B.

#### T14.3 — Dine-in vs. takeaway toggle
- **Status:** Not Started
- **Depends on:** T4.6
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Checkout toggle + packaging cost.
- **Outcome:** Takeaway orders correctly add packaging cost to the total.

#### T14.4 — AI menu upload
- **Status:** Not Started
- **Depends on:** T2.7
- **Tool:** Gemini 4 Neon (High) (vision-capable task) **[G:H]**
- **Scope:** Image → structured menu items.
- **Outcome:** A photographed menu produces reasonably accurate structured item/price data, reviewable/editable by the shop before publishing.

#### T14.5 — Auto-accept mode
- **Status:** Not Started
- **Depends on:** T5.4
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Per `functional-requirements.md` §2 Phase B (auto-accept for trusted/high-volume shops).
- **Outcome:** Orders within inventory limits auto-approve without manual shop action.

#### T14.6 — Multi-shop cart with split payment
- **Status:** Not Started
- **Depends on:** T4.5
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Cart spanning multiple shops, separate payment sections.
- **Outcome:** Each shop's portion is paid and tracked independently within one checkout session.

#### T14.7 — Windows QR payment flow
- **Status:** Not Started
- **Depends on:** T13.2 (real gateway should exist by now — revisit whether this still targets simulated or real verification)
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Full build of the deferred design in `payment-flow.md` §13.
- **Outcome:** Windows customer-facing payment works via QR scan + self-report, feeding the same backend state machine as Android.

#### T14.8 — Admin Panel decision point
- **Status:** Not Started
- **Depends on:** —
- **Tool:** Claude (decision support) **[C]**
- **Scope:** Decide whether the web Admin Panel becomes its own scoped capstone deliverable now.
- **Outcome:** Written decision + scope, feeding into T16.3 if yes.

---

### Phase 15 — Capstone Phase C (Cloud/Platform Maturity)

#### T15.1 — Structured logging
- **Status:** Not Started
- **Depends on:** T12.6
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Request-ID-tagged structured logs, replacing any remaining `println`-style logging.
- **Outcome:** A single request's full log trail is traceable by request ID.

#### T15.2 — Metrics on time-sensitive paths
- **Status:** Not Started
- **Depends on:** T15.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Approval-window breach rate, payment-timeout rate, OTP mismatch rate.
- **Outcome:** Dashboards/numbers exist for exactly these three metrics, not generic infra-only metrics.

#### T15.3 — Basic alerting
- **Status:** Not Started
- **Depends on:** T15.2
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Slack/email webhook on error-rate spike.
- **Outcome:** A deliberately induced error spike in a test environment triggers the alert.

#### T15.4 — Autoscaling for break-time spikes
- **Status:** Not Started
- **Depends on:** T12.6
- **Tool:** Claude designs, Gemini 4 Neon (High) implements **[C]+[G:H]**
- **Scope:** Scaling policy tuned to the app's known spiky load pattern.
- **Outcome:** Load test simulating a break-time spike triggers scale-out and recovers without manual intervention.

#### T15.5 — Queue-based notifications
- **Status:** Not Started
- **Depends on:** T7.1
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Replace polling with SQS + worker + push (FCM).
- **Outcome:** Status changes push to clients without polling; polling code removed or fallback-only.

#### T15.6 — Infrastructure as Code
- **Status:** Not Started
- **Depends on:** T12.7
- **Tool:** Gemini 4 Neon (High) **[G:H]**
- **Scope:** Whole AWS stack reproducible from code (Terraform/CDK/CloudFormation — choice TBD at this task).
- **Outcome:** Infra can be destroyed and recreated from code alone, matching the running environment.

#### T15.7 — Second capstone project: AWS automation script
- **Status:** Not Started
- **Depends on:** T12.2 **(∥ with most of Phase 15)**
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Cost checker, backup tool, or health-check+alert script per original capstone notes.
- **Outcome:** Standalone working tool with its own README, genuinely separate deliverable from the main app.

#### T15.8 — Security hardening pass
- **Status:** Not Started
- **Depends on:** T15.6
- **Tool:** Claude reviews, Gemini 4 Neon (High) implements fixes **[C]+[G:H]**
- **Scope:** IAM review, secrets management audit, basic threat-modeling writeup.
- **Outcome:** Written findings + fixes applied; no secrets in source, IAM re-confirmed least-privilege.

#### T15.9 — Monitoring setup
- **Status:** Not Started
- **Depends on:** T15.2
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** CloudWatch baseline; evaluate Grafana/Prometheus if time allows.
- **Outcome:** Core metrics visible in CloudWatch dashboards at minimum.

---

### Phase 16 — Architecture Evolution

#### T16.1 — Unified Buyer/Seller mode-switch UI
- **Status:** Not Started
- **Depends on:** T2.3 (role field already exists)
- **Tool:** Claude designs, Gemini 4 Neon implement **[C]+[G:M]/[G:H]**
- **Scope:** Per `architecture-evolution.md` §4 — single app, mode switch, remembered last mode.
- **Outcome:** A dual-role user can switch modes from their profile and land back in their last-used mode next session.

#### T16.2 — Seller verification + admin-approval workflow
- **Status:** Not Started
- **Depends on:** T16.1 or independently on current structure
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Pending state, admin review/approve/reject.
- **Outcome:** A new seller cannot sell until explicitly approved; approval/rejection is auditable.

#### T16.3 — Web Admin Panel
- **Status:** Not Started
- **Depends on:** T14.8 decision = yes
- **Tool:** Claude designs, Gemini 4 Neon build **[C]+[G:M]/[G:H]**
- **Scope:** User/seller/order/payment/commission/settings management, Super Admin role.
- **Outcome:** Full scope per `architecture-evolution.md` §1, properly access-controlled, backend-validated.

#### T16.4 — Remember last-used mode + profile UI
- **Status:** Not Started
- **Depends on:** T16.1
- **Tool:** Gemini 4 Neon (Med) **[G:M]**
- **Scope:** Persistence of last mode, related profile-page elements.
- **Outcome:** Covered functionally by T16.1's acceptance criteria — this task is about the supporting profile UI polish specifically.

---

### Phase 17 — Final Capstone Wrap-up

#### T17.1 — Finish READMEs (both projects)
- **Status:** Not Started
- **Depends on:** All above substantially complete
- **Tool:** Claude **[C]**
- **Scope:** Main app + automation script READMEs, final state.
- **Outcome:** Both reflect the actual final capstone scope, not the contest-MVP scope.

#### T17.2 — Record capstone demo videos
- **Status:** Not Started
- **Depends on:** T17.1
- **Tool:** Manual (you)
- **Scope:** Demonstrate full capstone-complete state.
- **Outcome:** Recording(s) reflect the real final feature set and AWS deployment.

#### T17.3 — Final resume update
- **Status:** Not Started
- **Depends on:** T17.2
- **Tool:** Claude **[C]**
- **Scope:** Replace the contest-stage resume entry (T10.5) with the full capstone outcome.
- **Outcome:** Resume entry accurately reflects the complete project — architecture, scale, and depth — ready to show to employers.

---

## Maintenance Notes
- Every status change here should trace to a specific report per `task-tracking-workflow.md` §3 — don't hand-edit a status to Done without one.
- When a report reveals a change, update the specific task's Scope/Outcome here first, then check the propagation list in `task-tracking-workflow.md` §5 before moving to the next task.
- If a task's dependency list turns out wrong (discovered mid-build), fix it here immediately — this field is what the parallelization check in §6 of that doc actually relies on.
