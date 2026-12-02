# ADR-0003: Order lifecycle is approve-before-pay

- **Status:** Accepted (2026-11-22)

## Context
Two documents disagreed. `functional-requirements.md` §0/§1.1, `best-practices.md` §1, the Android tasks (T4.6, T4.9, T4.12) and the core-loop test (T8.1) describe *place → shop approves → user pays → preparing → ready → picked up*, with separate approval and payment timeouts. `payment-flow.md` §3/§6 and task T2.8 described *pay first, then seller accepts* (`CREATED → PAYMENT_CONFIRMED → ACCEPTED_BY_SELLER → IN_PROGRESS`).

## Decision
**Approve-before-pay.** Reasons: no money is collected for orders a shop will reject or ignore, so no refund workflow is needed for the common failure; it matches the buyer-facing requirements and timeout design; and with real UPI money going into one account (payment-flow §10) avoiding avoidable refunds lowers risk.

## Order status machine (authoritative; transition rules live in `:libs:core`)
Happy path: `CREATED → APPROVED → PAYMENT_CONFIRMED → PREPARING → READY → COMPLETED`

| From | To | Actor |
|---|---|---|
| CREATED | APPROVED / REJECTED | shop |
| CREATED | APPROVAL_TIMED_OUT | system (approval window) |
| CREATED, APPROVED | CANCELLED | buyer |
| APPROVED | PAYMENT_CONFIRMED | backend, only when payment is `VERIFIED` |
| APPROVED | PAYMENT_TIMED_OUT | system (payment window) |
| PAYMENT_CONFIRMED, PREPARING | CANCELLED | shop (cannot fulfil); payment moves to `REFUND_PENDING` |
| PAYMENT_CONFIRMED | PREPARING | shop |
| PREPARING | READY | shop ("Prepared") |
| READY | COMPLETED | shop, with correct 4-digit OTP |

Terminal: `REJECTED`, `APPROVAL_TIMED_OUT`, `PAYMENT_TIMED_OUT`, `CANCELLED`, `COMPLETED`.

## Rules
- The shop gets an approval request at `CREATED` (new-order alert). It is told an order is **paid**, and may start preparing, only after `PAYMENT_CONFIRMED`. The backend rejects `PREPARING` unless the order is `PAYMENT_CONFIRMED`.
- Payment attempts are refused unless the order is `APPROVED` and the payment window is open.
- A payment reported after `PAYMENT_TIMED_OUT` stays recorded on the payment (state machine separate from the order) and is flagged for manual resolution/refund; it never revives the order. This is the "payment timeout race" tested in T8.2.
- Windows (approval, payment) are server-authoritative, configurable, with demo-friendly defaults; expiry is evaluated on access and by a periodic job.
- The 4-digit OTP is generated server-side at `PAYMENT_CONFIRMED` and shown to the buyer from `READY`.
- Buyer "My Orders" sections (one screen, decided 2026-11-28): *Active* = `CREATED`, `APPROVED`, `PAYMENT_CONFIRMED`, `PREPARING`, `READY`; *Completed* = `COMPLETED`; *Timed Out* = `APPROVAL_TIMED_OUT`, `PAYMENT_TIMED_OUT`, `REJECTED`, `CANCELLED`. The mapping lives in `:libs:core` (`OrderListSection`).
- Payment status and settlement status remain separate state machines (`payment-flow.md` §6).
