# Payment Flow Design (MVP: Own UPI + Simulated Verification)

This is the authoritative design for payments. `tech-stack.md` §5 and `functional-requirements.md` §1.3 summarize the decision; this file owns the actual state machines, data model, and security rules. Adapted from the uploaded payment-flow spec, tightened to this project's specifics (modular monolith backend, KMP shared module, Android + Windows targets).

**Status:** MVP design, locked for contest. **Revised 2026-11-22:** order lifecycle is approve-before-pay (ADR-0003); §3, §6, §9, §11, §12 updated accordingly. Explicitly not a production payment arrangement — see §10.

---

## 1. Why This Model

A compliant payment gateway (Razorpay, Stripe, etc.) needs KYC, business registration (GST), and merchant onboarding — not realistic before Nov 30. Rather than block the contest on that, or fully fake the payment step with a button that always succeeds, this model does a **real UPI payment-app handoff** (the customer genuinely pays a real UPI ID through a real UPI app) with **verification simulated and clearly labeled as such** — since independently confirming bank-side receipt without a gateway/bank integration isn't something that can be done honestly yet.

This is a demo/project workflow, not an approved production marketplace payment arrangement — collecting money into one account on behalf of independent shops and redistributing it is a payment-aggregation arrangement with its own regulatory requirements (see §10). Capstone Phase A replaces this with a real, compliant gateway once that's in place.

---

## 2. Platform Scope — Decided: Android-Only Payment for MVP

The UPI intent handoff (`upi://pay` URI → launch installed UPI app → get activity result) is an **Android-specific mechanism** — there is no equivalent "launch installed UPI app" flow on Windows desktop, since UPI apps are mobile. This is a normal, acceptable multiplatform pattern (the KMP contest requires running on at least two platforms, not identical feature parity across them — `expect`/`actual` platform-specific capability differences are standard practice) and is not a contest-eligibility concern.

**Decision:**
- **Android** is the only platform where a customer can actually place and pay for an order in MVP. Full flow per §3 below.
- **Windows (Compose Desktop)** is positioned as the **shop-side counter/queue display** — order queue, approve/reject, status control, OTP entry at pickup (all per the existing shop-side flows in `functional-requirements.md`). It does not offer a customer-facing payment path in MVP.
- If a customer somehow reaches a payment-related screen on the Windows build (e.g. the build is also used to browse as a customer), it shows a clear, honest placeholder message — something like **"Payments are currently supported on the Android app only"** — rather than a broken or fake-looking payment control. This should be a real, deliberate UI state (not just an omitted feature), so it reads as "designed this way" rather than "didn't get to it" in a judge's eyes.

**Deferred to capstone backlog (not MVP):** the Windows **QR-code payment flow** — generate a UPI QR (platform UPI ID + amount), customer scans with their own phone's UPI app, pays, returns to the Windows app, taps "I've completed the payment" (self-reported, then simulated-verified same as the Android path). This is a legitimate design and will be preserved here for later rather than discarded — see §13.

---

## 3. End-to-End Flow (assuming scope decision 2(a): customer pays via Android)

1. Customer selects items, places an order (backend creates the order as `CREATED`, starting the **approval window**).
2. Backend calculates and stores, server-side only:
   - Customer payment amount (e.g. ₹105)
   - Shop payable amount (e.g. ₹100)
   - Platform commission (e.g. ₹5)
   as a **snapshot at order time** — never recalculated later if commission settings change, never trusted from client input.
3. Shop receives the new-order alert (approval request — no money has moved yet) and approves or rejects within the approval window. Approve → order `APPROVED` and the **payment window** starts; reject or no response → `REJECTED` / `APPROVAL_TIMED_OUT`.
4. Customer sees the approval and taps "Pay ₹105" in the Android app. The backend refuses to create a payment attempt unless the order is `APPROVED` and the payment window is still open.
5. `androidMain` payment module builds a UPI intent URI addressed to the platform's UPI ID (see §4) and launches the device's UPI app chooser (GPay/PhonePe/BHIM/etc., whatever's installed).
6. Customer completes (or cancels) payment in the UPI app.
7. The UPI app may return a response to the Android app. Android parses whatever it gets and sends the **reported** result to the backend as `PAYMENT_REPORTED` — never as `VERIFIED`.
8. App shows one of: *reported successful, verification pending* / *failed* / *processing, status unknown*.
9. Backend performs **simulated verification** — an explicit, clearly-labeled manual/demo action (not automated, not disguised as real bank-side confirmation) — moving the payment to `VERIFIED`.
10. Order moves to `PAYMENT_CONFIRMED` **only now**. The shop is told the order is **paid** and may start preparing only after this point — never off step 7 alone. (The earlier approval request in step 3 is by design and carries no payment claim.)
11. Shop prepares (`PREPARING`), marks ready (`READY`); customer picks up with the OTP (`COMPLETED`).
12. Shop settlement (₹100) and platform commission (₹5) are recorded — manual settlement for MVP.

---

## 4. UPI Intent (Android)

Conceptual URI shape:

```
upi://pay?pa=platform@upi&pn=PlatformName&am=105.00&cu=INR&tn=Order123
```

- `pa` — payee UPI ID (the platform's own, configured per environment — never hardcode a real one in source; use env config, same rule as any other credential)
- `pn` — payee display name
- `am` — amount
- `cu` — currency (INR)
- `tn` — transaction note / order reference

Build this with a properly encoded URI in code. UPI app availability and exact response behavior vary by device/app — build defensively, not against one app's assumed behavior.

---

## 5. UPI Response Handling Rules

Do **not** assume:
- Every UPI app returns the same response shape.
- A SUCCESS callback proves the recipient's bank account was credited.
- SUBMITTED means the payment failed.
- A missing callback means no payment occurred.

Handling:
- **SUCCESS callback** → record `PAYMENT_REPORTED`, proceed to (simulated) verification.
- **FAILURE callback** → record reported failure; let the customer check their own bank app before retrying.
- **SUBMITTED/processing** → leave status unresolved; give a way to check again.
- **App closed / no callback** → record `UNKNOWN` or leave pending. **Never auto-mark as failed.**

Prevent duplicates: every payment attempt gets its own payment-attempt ID tied to the order ID. Before allowing a retry, show the customer that a previous attempt may still be processing — don't silently allow stacking attempts.

---

## 6. Status Models (three separate state machines — do not conflate)

**Payment status:**
`CREATED → PENDING → PAYMENT_REPORTED → VERIFICATION_PENDING → VERIFIED`
(with `PAYMENT_FAILED`, `UNKNOWN`, `REFUND_PENDING`, `REFUNDED` as the other reachable states)

**Order status:**
`CREATED → APPROVED → PAYMENT_CONFIRMED → PREPARING → READY → COMPLETED`
(terminal: `REJECTED`, `APPROVAL_TIMED_OUT`, `PAYMENT_TIMED_OUT`, `CANCELLED` — full transition table in ADR-0003)
(approve-before-pay: matches the buyer-facing flow in `functional-requirements.md`; `PAYMENT_CONFIRMED` is the gate between approval and preparation)

**Shop settlement status:**
`NOT_DUE → SETTLEMENT_PENDING → SETTLED`

An order only reaches `PAYMENT_CONFIRMED` after `VERIFIED` (or MVP's simulated-verification equivalent) — never earlier.

---

## 7. Backend Data to Store

**Per order:** order ID, customer ID, shop ID, item(s), order amount, shop payable amount, platform commission, order status, created timestamp.

**Per payment attempt:** payment-attempt ID, order ID, amount, payee UPI ID used, UPI response payload (store only what's needed — not a raw dump), UPI transaction reference if returned, reported status, verification status, created/updated timestamps.

**Per shop settlement:** settlement ID, order ID, shop ID, amount payable, settlement status, settlement reference/note if applicable, settlement timestamp.

**Never store:** UPI PINs, passwords, or any other authentication secret. Collect only what's needed.

---

## 8. Commission Calculation Rules

- Calculated **on the backend only** — never trust or merely mirror an Android-side calculation.
- Use an integer-paise or decimal-safe money type — **not** floating point — for every amount field.
- Snapshot the calculation against the order at creation time; never retroactively recalculate an old order if commission settings change later.

---

## 9. Module Responsibilities

**Shared KMP (`commonMain`):**
- Payment domain models and enums (all three status models above)
- Order + commission calculation logic
- `PaymentRepository` interface (shown below) — the seam that lets capstone Phase A swap in a real gateway without touching order management
- Payment state handling, backend API client, UI state exposed to shared UI

**Android-specific (`androidMain`):**
- Launching the UPI intent, discovering/launching installed UPI apps
- Receiving and parsing the activity result
- Handling lifecycle/cancellation (user backgrounds the app mid-payment, etc.)

**Desktop/Windows (`desktopMain` or equivalent):**
- No payment-initiation role under scope decision 2(a) — consumes the same shared order/payment status models for the shop-side queue/counter display

**Backend (Ktor, within the `payments` module per the modular-monolith boundaries in `best-practices.md`):**
- Creating orders and payment attempts
- Calculating/storing commission (server-side authority)
- Receiving payment-result reports from the app
- Managing verification state (including the simulated-verification action for MVP)
- Notifying shops that an order is paid only after verification (approval requests precede payment by design)
- Recording settlement
- Enforcing authorization, idempotent updates, duplicate-prevention

```kotlin
// Illustrative — commonMain
interface PaymentRepository {
    suspend fun createPayment(orderId: String, amount: Money): PaymentResult
    suspend fun verifyPayment(orderId: String): PaymentStatus
}
```

(`Money` here meaning a decimal-safe type / integer paise — not `Double` — per §8.)

---

## 10. Compliance Note (documented, not glossed over)

Collecting payment into the platform's own UPI ID on behalf of independent shops, then separately recording and later settling each shop's payable amount, is functionally a **payment-aggregation arrangement**. These typically carry their own regulatory requirements (RBI payment-aggregator rules in India, for instance) that a side/demo project is not set up to satisfy.

For the MVP/contest, this is mitigated by:
- Using simulated/manual verification rather than claiming independently-verified real-money collection
- Being explicit in the README/essay that this is a demonstrated workflow and UX, not a production payment-collection system
- Framing the real-gateway integration (capstone Phase A) as explicitly gated on resolving this properly (KYC, business registration, and likely a licensed aggregator or approved bank integration) rather than quietly scaling up the UPI-ID approach with real strangers' money

This should get its own short ADR per `best-practices.md` §7 — one paragraph, same content as this section, so the reasoning is traceable later.

---

## 11. Security & Reliability Checklist

- Never let the client set an order's verified status.
- Never treat a UPI callback alone as authoritative bank-credit proof.
- Verify (or simulate-verify, for MVP) before telling the shop an order is paid; refuse payment attempts for orders that are not `APPROVED` or whose payment window has expired.
- Unique order IDs and payment-attempt IDs, always.
- Idempotent backend updates — no duplicate processing on retry/duplicate callback.
- Customer cannot alter amount or shop-payable amount — these are server-calculated and server-owned.
- Authenticate every customer and shop API request.
- Keep payment and settlement records auditable.
- Handle delayed, missing, duplicate, and conflicting UPI responses gracefully — don't assume the happy path.
- Don't auto-retry a payment while a previous attempt is unresolved.
- Never store UPI PINs or credentials.

---

## 12. MVP Test Cases (minimum set)

1. Simulated payment success → simulated verification → order reaches `PAYMENT_CONFIRMED`.
2. UPI app reports failure.
3. UPI app returns a processing/submitted response.
4. Customer closes the UPI app before returning.
5. No response received at all.
6. Customer taps Pay more than once (duplicate-attempt prevention).
7. Duplicate callback/report received for the same attempt (idempotency).
8. Shop is told the order is **paid** (and may start preparing) **only after** verification, never before; a payment attempt on an order that is not `APPROVED` is refused.
9. Shop settlement recorded manually.
10. Order cancelled; demo refund state recorded correctly.

These should become explicit entries in `task-details.md`'s acceptance criteria for the payments module, not left implicit.

---

## 13. Deferred Design: Windows QR Payment Flow (Capstone Backlog)

Not built for MVP (see §2) — preserved here so the design isn't lost.

1. Windows app generates a UPI QR code encoding the platform's UPI ID and the exact order amount (same server-calculated, snapshotted amount as the Android path — never client-calculated).
2. Customer scans the QR with their own phone's UPI app (GPay/PhonePe/BHIM, etc.) and completes payment there — outside the Windows app entirely, same as the Android flow is outside the Android app during the actual UPI handoff.
3. Customer returns to the Windows app and taps **"I've completed the payment."** This is a pure self-report — there's no activity-result callback at all on this path (unlike Android, which at least sometimes gets a callback from the UPI app), so it's a strictly weaker verification signal than the Android path and should be labeled as such in any judge/demo-facing material once built.
4. Backend records this as `PAYMENT_REPORTED` (identical to the Android path's naming — same state machine, same rules from §6), then goes through the same simulated-verification step before `VERIFIED` and shop notification.
5. Everything downstream (order status, shop settlement, security checklist, test cases) is identical to the Android path — this is purely an alternate *payment-initiation* mechanism feeding the same backend state machine, not a parallel system.

Implementation notes for when this is picked up: QR generation can run entirely client-side (desktop-specific code, e.g. a QR library generating the image from the same URI shape in §4) with no new backend endpoint beyond what Android already needs — the backend doesn't care which platform reported the payment, only that it did.
