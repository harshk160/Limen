# Functional Requirements

Project: Campus Pre-Order & Pickup Food App
Two tracks, one codebase, built incrementally:

- **MVP (Contest)** — deadline: feature-complete **Nov 30, 2026**, submit by **Dec 7, 2026**
- **Full Capstone** — starts after submission, no hard deadline, built as an incremental real-world product

Rule for this doc: a feature only belongs in MVP if removing it would break the core order loop (browse → order → pay → pickup) or make the demo unconvincing. Everything else defaults to capstone backlog.

---

## 0. Core Loop (must work end-to-end for MVP)

1. User browses shops near them → picks items → places order
2. Shop approves/rejects within a time window
3. User pays through the platform's own UPI ID (Android UPI intent; verification simulated and labeled — see §1.3)
4. Shop prepares, marks ready
5. User picks up, verified via OTP
6. Order lands in history

If this loop doesn't work reliably on both platforms, nothing else matters for the contest.

---

## 1. MVP Scope — Contest (Android + Windows via Compose Multiplatform)

### 1.1 User (Student) Side
- Register / sign in (email or simple auth — no social login needed for MVP)
- Location permission request; manual location entry fallback if denied
- Home screen: shops within a fixed 500m radius (adjustable slider moved to capstone)
- Shop list: status tag (Accepting / Rush / Not Accepting), avg prep time, distance
- Sorting: distance only for MVP (rating placeholder and alphabetical moved to capstone)
- Filtering: hide "not accepting" shops by default (toggle to show)
- Shop detail page: menu with name, price, photo
- Cart: add/remove items, single-shop cart only for MVP (multi-shop split-cart deferred)
- Place order → see pending/approval state
- Payment screen (Android UPI intent to the platform's UPI ID; simulated verification — see §1.3)
- Order status screen: Approved → Paid → Preparing → Ready → Picked Up
- 4-digit OTP shown to user at pickup, entered by shop to close order
- Order history (valid/paid orders only)
- Timeout handling: expired approval or expired payment window → order moves to a separate "Timed Out" list, not history; user can re-order in one tap

### 1.2 Shop (Business) Side
- Register / sign in, basic shop info, location on map
- Manual menu entry: name, price, image URL per item — no file upload for MVP (AI-assisted parsing **deferred**)
- Live status toggle: Accepting / Paused / Rush (slower prep)
- Order queue screen: incoming orders with Approve / Reject
- Audible/visual alert on new incoming order
- Mark order "Prepared" → triggers user notification
- Enter pickup OTP to close order
- Basic order history

### 1.3 Payments (MVP)
- **No third-party payment gateway** — KYC/GST/merchant onboarding isn't realistic before Nov 30. Instead: platform's own UPI ID, with the Android app launching a real `upi://pay` intent (GPay/PhonePe/BHIM) for a genuine payment-app handoff.
- **Verification is simulated, not automated**, and clearly labeled as such in the UI and in any demo/judge-facing material — the backend, never the client, is the authority on whether a payment is `VERIFIED`; a UPI app's success callback is recorded as `PAYMENT_REPORTED` only.
- Payment status, order status, and seller settlement status are tracked as **three separate state machines** (full statuses defined in the payment-flow design doc / ADR), not one conflated flag.
- Order lifecycle is approve-before-pay (ADR-0003). An order only reaches `PAYMENT_CONFIRMED` — and the shop is only told it is paid and may start preparing — after the simulated-verification step, never off a client-reported status alone.
- Flat/simple commission display (menu price + platform cut shown transparently), calculated and snapshotted server-side at order time.
- Seller settlement recorded manually for MVP — no automated payout.
- No wallet, no multi-currency, no real gateway integration yet — these remain capstone-phase (see Section 2, Phase A), explicitly gated on completing KYC/business registration and choosing a compliant aggregator arrangement.

### 1.4 Explicitly Out of Scope for MVP
These are real features from the original notes — they're product roadmap, not contest MVP:
- AI-based menu upload/parsing
- Reviews and reputation scoring
- Scheduled "break slot" pre-booking (order-now flow only for MVP)
- Partial item rejection / substitution
- Dine-in vs takeaway toggle
- Live queue token/board screen
- In-app wallet (closed-loop payments)
- Real Stripe Connect / Razorpay Route split payouts
- International payment support
- GPS-gated "order not ready" dispute flow
- Multi-shop cart with split payment
- Cancellation policy / refund workflows beyond the basic timeout-refund case

---

## 2. Full Capstone Scope (post-contest, incremental)

Builds on MVP. Grouped roughly by the order they'd realistically get picked up, not a strict roadmap.

### Phase A — Harden the core
- **Real payment gateway integration** (Razorpay Route for India, evaluate Stripe Connect for international) — gated on completing KYC/business registration (GST) first; this is a known external dependency/blocker, not just a dev task. The `PaymentRepository` interface from MVP is designed specifically so this swap doesn't require rewriting order management.
- Transaction-fee-aware logic: minimum order value for card payments, or wallet to batch fees
- In-app wallet (closed-loop balance) to solve micro-transaction fee problem and enable instant refunds
- GPS-verified "order not ready" dispute flow
- Fraud/abuse controls: limit active pending orders per user, auto-suspend after repeated no-pay timeouts
- Scheduled "break slot" booking — order enters kitchen queue at `break_time - avg_prep_time`, not immediately
- Partial rejection / item substitution on shop side
- Unclaimed food holding-window logic (auto-complete, no refund after window)

### Phase B — Product depth
- Reviews + reputation (based on acceptance rate and on-time delivery, not just star ratings)
- Live queue token board ("Preparing #102, #103" / "Ready #99, #101")
- Dine-in vs takeaway toggle with packaging cost
- AI menu upload (image → structured menu items)
- Auto-accept mode for trusted/high-volume shops
- Multi-shop cart with per-shop split payment sections

### Phase C — Cloud/platform maturity (this is where "cloud engineer capstone" really lives)
- Move from manual EC2 deploy → containerized, CI/CD-driven deploy (per best-practices.md)
- Observability: structured logging, metrics, alerting on the time-sensitive paths (approval window, payment window, pickup OTP expiry)
- Autoscaling story for break-time traffic spikes (this app's natural load pattern is genuinely spiky — use it)
- Queue-based decoupling for notifications and timeout processing (don't do these synchronously in the request path)
- Infrastructure as Code (whole stack reproducible, not hand-clicked)
- Cost monitoring / automation script (second capstone project item — AWS cost checker or health-check+alert tool)
- Security hardening pass: least-privilege IAM review, secrets management, basic threat-modeling writeup

---

## 3. Acceptance Criteria for "MVP is contest-ready"

- [ ] Full order loop completable on **both** Android and Windows builds without manual DB edits
- [ ] Real UPI intent handoff working on Android (genuine `upi://pay` launch to an installed UPI app, not a button that always succeeds client-side), with simulated verification clearly labeled as such
- [ ] OTP pickup verification working
- [ ] Timeout logic working (approval timeout, payment timeout) and visibly separate from order history
- [ ] README with install/run instructions for both targets, written for a judge who has never seen the project
- [ ] LICENSE file (MIT, Apache 2.0, or BSD 3-clause — required by contest rules)
- [ ] 300-word essay drafted
- [ ] 3–5 min screencast recorded
- [ ] Repo is original work created within the contest period (no pre-contest commits)

---

## 4. Decisions Locked (previously open questions)
- **Payments:** own UPI ID + Android UPI intent handoff, simulated verification (not a gateway) — see Section 1.3 and `tech-stack.md` Section 5.
- **Auth:** email/password only for MVP, no OAuth.
- **Demo data:** seeded shops/menus ahead of the screencast, not live data entry during recording.
- **Hosting:** the contest build is run locally per the README (server `:server:run`, desktop on localhost, Android emulator at `10.0.2.2:8080`); Render deploy is a stretch only (ADR-0005). AWS (paused between sessions) for the capstone — see `tech-stack.md` Section 7.

## 5. Still Open
- Exact field names/payloads for UPI response handling may vary by installed UPI app — build defensively per the payment-flow doc's "Recommended handling" table rather than assuming one app's behavior generalizes.
- When KYC/business registration for a real gateway becomes realistic (capstone timing) — track as an external dependency, not a dev estimate.

---
## Scope Trims (2026-11-21)
To fit the Nov 30 / Dec 7 window: fixed 500m radius, distance sort only, image URLs instead of uploads, idempotency on payment report + approve only, order-flooding rate limits deferred to capstone Phase A (documented MVP shortcut). The core loop and §3 acceptance criteria are unchanged.

Addendum 2026-11-28 (ADR-0005): contest data is in-memory and seeded at server start (resets on restart); login only with seeded buyer and shop accounts; no GPS permission (fixed campus point); no shop registration or menu-editing UI. These return in the capstone with a real database.
