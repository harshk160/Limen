# Tech Stack — Options & Tradeoffs

Format: for each layer, the realistic options, tradeoffs, and a recommendation. Recommendations are defaults, not locked-in — flag if you want to go a different direction.

---

## 1. Client / UI Framework

**Constraint: must satisfy KMP contest rules, must build on Windows (no Mac).**

| Option | Pros | Cons |
|---|---|---|
| **Compose Multiplatform** (Android + Desktop/Windows) | Single UI codebase for both targets, builds fully on Windows, strong Kotlin Foundation backing (good optics for a KMP-sponsored contest), mature enough for production UI | Desktop/Windows target is less battle-tested than Android; some platform-specific polish needed |
| KMP shared logic + separate native UIs (Jetpack Compose + WinUI/WPF) | "Most native" feel per platform | Doubles UI work, undermines the KMP showcase angle (judges want to see shared-code value), not worth it for this timeline |
| Add Web (Wasm) as a 3rd target later | Compose Multiplatform supports it; could be a capstone-phase "stretch" to widen reach | Not needed for contest (2 platforms required, you have 2); adds build complexity now |

**Recommendation:** Compose Multiplatform, Android + Desktop(Windows). This is effectively decided already by your constraints — listed here for completeness and so the rationale is documented.

---

## 2. Backend Framework

| Option | Pros | Cons |
|---|---|---|
| **Ktor** | Kotlin-native, pairs naturally with KMP (can even share DTOs/serialization code with the client), lightweight, good for a modular-monolith structure, already named in your capstone notes | Smaller ecosystem than Spring Boot; fewer batteries-included features (need to add things like validation, auth libs yourself) |
| Spring Boot (Kotlin) | Huge ecosystem, enterprise-standard, lots of tutorials/support | Heavier, slower startup, less "showcase Kotlin/KMP synergy," and you already planned around Ktor |

**Recommendation:** Ktor — already your working assumption, and the shared-serialization synergy with the KMP client is a genuine technical advantage worth highlighting in the essay/README.

---

## 3. Database

| Option | Pros | Cons |
|---|---|---|
| **PostgreSQL** | Strong relational guarantees (important: orders/payments need real transactions, not eventual consistency), excellent AWS support (RDS), mature Kotlin drivers (Exposed, jOOQ, raw JDBC) | Slightly more setup than a managed NoSQL option |
| DynamoDB | Fully managed, scales effortlessly, "cloud-native" optics | Relational order/payment data with multiple linked entities (users, shops, orders, items, payments) is awkward in a key-value model; adds complexity for little real benefit at this scale |
| SQLite (local only) | Zero setup | Not viable beyond local dev — no concurrent write story for a real backend |

**Dev/test note (ADR-0002, 2026-11-21):** local development and tests use embedded H2 in PostgreSQL mode via Exposed (no system install, one-command run for judges); real PostgreSQL runs on Render for the contest and RDS for the capstone.

**Recommendation:** PostgreSQL via RDS on AWS. Order/payment data is inherently relational and needs transactional integrity (e.g., "approve order AND decrement a pending-order counter" as one atomic operation) — this is the textbook case for Postgres over NoSQL, and it's also the more defensible choice to explain in a capstone writeup.

---

## 4. Authentication

| Option | Pros | Cons |
|---|---|---|
| **Custom email/password + JWT** (via Ktor auth plugin) | Full control, no external dependency, simplest to reason about for MVP | You own password security correctly (hashing, reset flows) |
| AWS Cognito | Managed, offloads security concerns, integrates cleanly with AWS IAM, good "cloud engineer" showcase item | Extra service to configure and understand before Nov 30 — real cost under contest deadline |
| OAuth (Google Sign-In) only | Fast to implement, no password management at all | Excludes users without Google accounts; still need *a* session/JWT story for the backend either way |

**Recommendation:** Simple email/password + JWT for MVP (keep it in scope). Move to **Cognito** as a capstone-phase upgrade — it's a natural "we hardened auth using a managed AWS service" story for the cloud capstone, without blocking the contest deadline.

---

## 5. Payments

**Decision for MVP: Platform's own UPI ID + Android UPI intent handoff, with simulated (manually triggered) payment verification — not a third-party payment gateway.**

Reason: a compliant payment-aggregator/gateway integration (Razorpay, Stripe, etc.) realistically requires KYC, business registration (GST), and merchant onboarding that can't be completed before Nov 30. Rather than block the MVP on that, or fake the payment step entirely, the design below is a real, working UPI-intent handoff — the customer genuinely leaves the app, pays via a real UPI app (GPay/PhonePe/BHIM), and the amount is genuinely correct — with verification simulated and clearly labeled as such, since independently confirming bank-side receipt without a gateway/bank integration isn't something we can do honestly for real money yet.

| Option | Pros | Cons |
|---|---|---|
| **Own UPI ID + `upi://pay` intent (Android), simulated verification** | No KYC/GST/merchant onboarding needed, real UPI-app handoff for an honest demo, zero transaction fees, directly reusable UI/UX once a real gateway is added later | Not a production-safe way to collect real money from strangers at scale (see compliance note below) — explicitly a demo-only arrangement, documented as such |
| Razorpay / Stripe (real gateway) | Proper merchant-of-record handling, independent verification via webhook, production-viable | Blocked by KYC/GST/business-registration lead time; not realistic before Nov 30 |
| Fully mocked "Pay" button (no real UPI intent at all) | Fastest to build | Weaker demo than a real UPI handoff — judges can tell the difference between "button always succeeds" and an actual payment-app round trip |

**Key design points carried over from the payment-flow spec (full detail in `/docs/payment-flow.md` once created):**
- **Payment status is tracked separately from order status and seller settlement status** — three independent state machines, not one conflated flag. Payment statuses: `CREATED → PENDING → PAYMENT_REPORTED → VERIFICATION_PENDING → VERIFIED` (or `PAYMENT_FAILED` / `UNKNOWN` as terminal-ish states pending retry/manual resolution).
- **The backend — never the client — decides when a payment is `VERIFIED`.** A UPI app's SUCCESS callback is recorded as `PAYMENT_REPORTED`, not treated as proof of money received. For MVP, moving `PAYMENT_REPORTED → VERIFIED` is an explicit, clearly-labeled simulated/manual action (not automated, not hidden as if it were real verification).
- An order only moves to `PAYMENT_CONFIRMED` after `VERIFIED` (or the simulated-verification equivalent) — the shop is never told an order is paid based on a client-reported status alone. Lifecycle is approve-before-pay (ADR-0003).
- All money fields calculated and stored server-side (customer amount, seller payable, platform commission) as a **snapshot at order time** — never recalculated later if commission settings change, and never trusted from client input.
- Use an integer-paise or decimal-safe money type, not floating point, for all amounts.
- `PaymentRepository` is defined as a clean interface (`createPayment`, `verifyPayment`) in the shared KMP module specifically so a real gateway can be substituted in later (capstone Phase A) without touching order-management code.
- Compliance note, documented plainly in an ADR: collecting money into a platform account on behalf of independent sellers and redistributing it is a payment-aggregation arrangement with its own regulatory requirements — this is why MVP uses simulated verification rather than real-money collection at scale, and why "real payments" is explicitly a capstone-phase milestone gated on getting that arrangement right (likely via Razorpay Route/a licensed aggregator), not something to quietly bypass.

**Recommendation:** UPI intent + simulated verification for MVP, exactly as above. Capstone Phase A swaps `PaymentRepository`'s implementation for a real gateway once KYC/business registration is in place — document this as a dependency/blocker in `task-details.md` when we get there, not an assumption.

---

## 6. Notifications (order status updates)

| Option | Pros | Cons |
|---|---|---|
| **Polling (short interval) for MVP** | Trivial to implement, no extra infra, fine for contest-scale demo traffic | Not how a "real" product should work at scale — explicitly a shortcut |
| WebSockets / Server-Sent Events | Real-time, better UX, more "proper" | More backend complexity than needed for MVP demo |
| Push notifications (FCM) + queue-driven backend | Production-correct pattern, decouples notification sending from the request path | Real infra lift (queue + worker + FCM setup) — capstone-phase, not MVP |

**Recommendation:** Polling for MVP is an acceptable, explicitly-documented shortcut (note it in the ADR as a known tradeoff). Capstone Phase C introduces queue-based notification handling (e.g., SQS + a worker) — this is also where the "don't do time-sensitive processing synchronously in the request path" best practice becomes real infrastructure.

---

## 7. Hosting / Cloud (capstone focus, but worth deciding direction now)

| Option | Pros | Cons |
|---|---|---|
| **AWS EC2 → ECS/Fargate** (as laid out in your capstone notes) | Matches your stated learning path exactly (manual EC2 → Docker → registry → ECS automation), clear incremental story, strong "cloud engineer" resume signal | More manual setup than a PaaS |
| AWS Elastic Beanstalk | Faster initial setup | Abstracts away the exact IAM/EC2/Docker learning you're trying to demonstrate — works against your stated capstone goal |
| Render / Railway / Fly.io | Very fast to deploy, good for MVP demo hosting if AWS isn't ready by Nov 30 | Doesn't serve the cloud capstone goal at all — would be throwaway infra |

**Decision:** Contest demo runs on **Render**; AWS work is entirely capstone-phase, run deliberately in short, paused sessions to control cost.

- **Contest (by Nov 30):** deploy the Ktor backend to Render for the demo/screencast. Render is free-tier viable and removes all AWS cost/IAM/setup risk from the contest deadline — the contest only requires a working GitHub repo + install instructions, not a specific hosting provider, so this is zero downside for contest scoring.
- **Capstone:** follow the original plan — manual EC2 first (understand the primitives), then Docker, then registry (ECR), then ECS/Fargate with CI/CD-triggered redeploy. Since AWS charges even when idle, the working pattern is: stand up/test on AWS in focused sessions, then **stop/pause the EC2 instance or scale ECS to zero** between sessions rather than leaving it running continuously.
- **Both can coexist long-term:** keep the free Render deployment running as the always-available public demo link (for README/resume/recruiters to click), while AWS is the environment where the actual cloud-engineering capstone work happens and gets paused when not actively being demoed or tested. Document this dual-hosting setup explicitly in the README so it reads as an intentional cost-management decision, not an inconsistency.

---

## 8. Containerization & CI/CD

| Option | Pros | Cons |
|---|---|---|
| **Docker + GitHub Actions** | Already your stated plan, free for public repos, integrates directly with ECR/ECS deploy, huge documentation/community support | None significant for this use case |
| GitLab CI, Jenkins | Viable alternatives | No real advantage over GitHub Actions here, and GitHub is already where the contest repo lives |

**Recommendation:** Docker + GitHub Actions — already decided by your capstone notes, confirmed here.

---

## 9. Monitoring / Observability (capstone phase)

| Option | Pros | Cons |
|---|---|---|
| **CloudWatch** (AWS native) | Zero extra infra, integrates directly with EC2/ECS, sufficient for solo-project scale | Less powerful querying/dashboards than dedicated tools |
| Grafana + Prometheus | Industry-standard, more impressive portfolio signal, full control over dashboards | Extra infrastructure to run and maintain — real cost for a solo project on a deadline |

**Recommendation:** CloudWatch for MVP/early capstone (lowest friction). Grafana/Prometheus is a legitimate later upgrade to mention as a roadmap item in the capstone README if time allows — don't commit to building it until the core system is stable.

---

## 10. Summary Table

| Layer | MVP (Contest) | Capstone Evolution |
|---|---|---|
| Client | Compose Multiplatform (Android + Windows) | + Web (Wasm) possible stretch |
| Backend | Ktor, modular monolith | Same, refined module boundaries |
| Database | In-memory repositories behind interfaces, seeded at start (ADR-0005) | PostgreSQL (RDS) |
| Auth | Email/password + JWT | AWS Cognito |
| Payments | Own UPI ID + Android UPI intent, simulated verification | Real gateway (Razorpay/Stripe) once KYC/GST done, + wallet, split payouts |
| Notifications | Polling | SQS + worker + FCM push |
| Hosting | Local run per README; Render only as a stretch (ADR-0005) | AWS EC2 → Docker → ECR → ECS/Fargate, paused between sessions to control cost; Render kept running in parallel as the public demo |
| CI/CD | GitHub Actions (lint + test) | Full build-push-deploy pipeline |
| Monitoring | Structured logs | CloudWatch → optionally Grafana/Prometheus |

---

## Decisions Since Locked
- Payments: own UPI ID + Android intent + simulated verification (§5); no sandbox gateway.
- Hosting: Render for the contest, AWS for the capstone (§7).
- Database for dev/tests: H2 in PostgreSQL mode (ADR-0002).
