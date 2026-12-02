# Architecture Evolution: MVP Split → Target Production Architecture

This is an ADR-style record of a real architectural decision: what we're building for the contest MVP, what the eventual production shape of this product looks like, and exactly which pieces of that future shape we're adopting *now* (cheap, foundational) versus deferring (real scope, not needed for Nov 30).

---

## 1. Context

The natural end-state for this product is a unified marketplace app:

- **One mobile application with two modes — Buyer and Seller** — behind a single authentication system and shared backend/database.
- Users register as Buyer, Seller, or both; a **"Switch to Buyer/Seller"** control on the profile page for dual-role users, remembering their last-used mode.
- **Seller accounts require verification and admin approval** before they can sell.
- A **separate web-based Admin Panel** for managing users, sellers, restaurants, orders, payments, commissions, and platform settings, with a Super Admin role having full control.
- **All roles and permissions validated by the backend**, never trusted from the client.

This is a legitimate, well-formed production architecture — the kind of thing a real marketplace (think Swiggy/Zomato's internal structure) actually looks like. The question isn't whether this is the right end-state; it's whether it's the right **MVP** given the Nov 30 contest deadline.

---

## 2. Current MVP Decision (unchanged, reaffirmed here)

- **Android** = buyer/customer flow (browse, order, pay via UPI intent, track, pickup).
- **Windows (Compose Desktop)** = shop-side counter/queue display (order queue, approve/reject, live status control, OTP entry at pickup).
- No mode-switching UI, no unified single app, no admin panel, no seller approval workflow for MVP.

Reasoning: the mode-switch unified-app design roughly doubles UI work across both platforms (both platforms would need both buyer and seller UI plus mode-switch navigation plus persisted mode state) for no contest-eligibility benefit — the KMP contest only requires two platforms, not that every platform exposes every role. The current Android/Windows split is already a strong, genuine multiplatform story (shared order/payment/commission logic running on two platforms doing two different real jobs) without that added cost.

Seller verification/admin-approval and a full admin panel are real, necessary production features — but a judge evaluating a 3–5 minute screencast will never see an approval workflow exercised, and seeded demo data (already decided) makes it unnecessary for the demo to work.

The web Admin Panel specifically doesn't count toward the contest's platform requirement at all (web isn't one of our two chosen targets), so for contest purposes it's pure added scope with zero contest-side benefit. It is, however, a strong candidate for a **capstone deliverable** — possibly even replacing or complementing the "Project 2: automation script" idea in the original capstone notes, since it's a more substantial, more relevant piece of real system design. That's a decision for later, not now.

---

## 3. What We Adopt Now (cheap, foundational, prevents a future rewrite)

These cost almost nothing to include in the MVP backend/data model, and turn the future upgrade into an **additive** change rather than a rewrite — same pattern already used for the `PaymentRepository` seam in `payment-flow.md`:

1. **Single shared auth system and single backend/database** — already true in our modular-monolith design; nothing new to do, just confirmed as correct and intentional here.
2. **Role field on the user model from day one** — e.g. a role enum or `isBuyer` / `isSeller` flags on the user entity, even though MVP UI only ever exercises one role per platform. This means "register as both, switch modes" later is a UI/navigation addition on top of existing data, not a schema migration plus data backfill.
3. **Backend-side permission validation on every endpoint, always** — already a standing rule in `best-practices.md` §4; this decision doesn't change it, just reinforces that it applies to roles specifically, not just authentication.

These three should appear as explicit line items in the early "backend foundation" tasks in `task-roadmap.md` / `task-details.md` — not assumed, written down.

---

## 4. What We Defer to Capstone

- Unified single-app Buyer/Seller mode-switch UI (on whichever platform(s) make sense once revisited — not necessarily tied to the current Android/Windows split).
- Seller verification + admin-approval workflow (pending state, admin review/approve, rejection handling).
- Web-based Admin Panel (user/seller/restaurant/order/payment/commission/settings management, Super Admin role) — candidate for a standalone capstone project/deliverable, decision pending.
- "Remember last-used mode" persistence and related profile-page UI.

None of these are required for MVP acceptance criteria in `functional-requirements.md`, and none of them block the contest submission.

---

## 5. Decision

Proceed with the MVP split exactly as currently designed. Adopt the three foundational items in §3 into the backend/data-model tasks now. Track everything in §4 as capstone-phase backlog, to be sequenced properly once we build `task-roadmap.md`'s capstone section.
