# ADR-0006: Real UPI handoff — findings and stance

- **Status:** Accepted (2026-12-02)

## Context
The Android buyer app starts a real `upi://pay` intent (own receiver UPI ID from `LIMEN_PLATFORM_UPI_ID`, amount from the server's order snapshot). Verification is simulated (ADR-0003, `payment-flow.md`). Tested on a physical phone with Google Pay, BHIM and Amazon Pay; payer and receiver were different bank accounts; order total ₹15.75.

## Observed (by the tester)
| App | Result |
|---|---|
| Google Pay | Opened with receiver, amount and note. After the PIN: "You've exceeded the bank limit for this payment" (also with the placeholder payee). Back returned with no `response` extra -> Limen recorded UNKNOWN. |
| Amazon Pay | Opened correctly, accepted the PIN, then "Payment failed — technical error"; "Back to Limen" returned an explicit FAILURE -> PAYMENT_FAILED -> Try again worked. |
| BHIM | Showed the payee as `name%40bank` and rejected it as invalid; no result returned. |

## Verified vs not verified
- Verified: the handoff opens the apps with the right amount and note; empty/missing callbacks are recorded as UNKNOWN (never failed); an explicit FAILURE is recorded as PAYMENT_FAILED; the server never treats a callback as verification.
- Verified bug: `buildUpiPayUri` percent-encodes `@` in `pa`; BHIM does not decode it.
- NOT established: why Google Pay reported a bank limit and why Amazon Pay failed. An earlier note blaming "NPCI/PSP blocks unsigned personal-VPA intents" is a hypothesis, not a finding. Google's documentation describes an integration for verified merchants (merchant code, transaction reference, server-side status check); it does not prove why these two attempts failed. We do not invent merchant parameters (`mc`, `tr`, `url`, `sign`, `orgid`).

## Decisions
1. Keep `@` literal in `pa` (all other values stay percent-encoded); add tests; retest BHIM.
2. Never auto-fail: no callback stays UNKNOWN/PENDING. Add a confirmed, self-reported "I didn't pay — try again" for PENDING and UNKNOWN (reports FAILURE; the core state machine allows both transitions), with a warning to check the bank app first.
3. Do not change task flags to "fix" BHIM navigation (could break activity results); recovery is via the in-app buttons and My Orders.
4. The demo stays labeled SIMULATED in both apps (buyer panel and a shop-side banner).
5. README states the limitation honestly: the handoff is real, real settlement was not demonstrated, cause undetermined.
6. A real gateway / verified-merchant setup remains capstone Phase A.

## Continuity (from the review)
Orders and payment attempts live on the server, so reopening either app after login shows the current state; the missing piece is an entry point to an existing order on the buyer side (My Orders, session F3). The buyer's session, cart and an in-flight UPI callback are in memory only and are lost when the app is killed.
