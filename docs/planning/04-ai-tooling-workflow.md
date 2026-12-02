# Effective AI Tooling & Task Division

Goal: use multiple AI tools in parallel without losing consistency, without violating the architecture/best-practices docs, and without duplicating work. One rule above all others:

> **The three planning docs (`functional-requirements.md`, `best-practices.md`, `tech-stack.md`) are the single source of truth.** Every AI tool, on every task, gets pointed back at them. If a tool's output conflicts with them, the docs win — or we deliberately update the docs and say why.

---

## 1. Available Tools & Their Role

| Tool | What it's good for here | What to avoid using it for |
|---|---|---|
| **Claude (this chat)** | Architecture and design decisions, task breakdown, reviewing output from other tools for consistency with the docs, writing/maintaining the planning docs, spotting loopholes/edge cases (like the payment-timing analysis already done), README/essay structure and editing | Not writing the implementation code directly in this flow — you've said I design, other tools execute |
| **Gemini 4 family** (Google AI Pro): **Neon** (default), **Hydrogen** (fast/cheap), **Carbon** (heavy, only when stuck) | Neon: Kotlin/KMP generation, multi-file refactors, agentic coding, 1M context. Hydrogen: boilerplate, Gradle/Compose lookups, small fixes. Carbon: gnarly Gradle/KMP conflicts or large redesigns | Don't use for final architecture calls — bring decisions here. Quota figures Gemini quoted about itself are unverified; measure real burn |
| ~~Argon~~ | Retired by Google; replaced by Gemini 4 Neon. Closed. | — |
| **ChatGPT (Pro trial, 1 month)** | Good second opinion on code Gemini produces, strong for Ktor/backend boilerplate, useful for generating test cases against the acceptance criteria in `functional-requirements.md` | Time-boxed — don't build a dependency on it for anything needed *after* the trial ends (e.g., don't make the only copy of important reasoning live in a ChatGPT thread you'll lose access to) |
| **Canva Pro (Lite)** | App icon, screenshot polish for the README, screencast thumbnail/intro card, essay-accompanying visuals, simple architecture diagrams for the README | Not a dev tool — keep it to README/submission polish, not system design diagrams that need to stay accurate as the system changes (those are better as text/Mermaid so they don't go stale) |
| **KMP Contest Starter Kit ("Koko")** | See section 2 — scaffolding, project structure, built-in quality gates | Don't treat it as optional reading — it's specifically built for this contest and already solves setup problems you'd otherwise burn days on |

---

## 2. KMP Contest Starter Kit ("Koko") — why it matters

Confirmed from the Kotlin Foundation's own materials: the kit is an agent-driven starter project, not a tutorial or empty template. Relevant points for our plan:

- It works **without a Mac** for the non-iOS targets — directly compatible with your Android + Windows plan.
- Setup is interview-driven: the agent asks about the app idea before generating anything, then renames the project (app name + app id) via its own rename script — don't hand-roll a project skeleton if this already does it correctly.
- It ships its own **generators** for screens — use these instead of asking a general-purpose AI tool to invent structure from scratch, so the project stays consistent with what judges reviewing contest submissions will recognize as good KMP practice.
- It has **built-in quality gates**: code formatting, unit tests, UI/screenshot tests (the screenshot tests run without an emulator), and a full build — run these before considering any AI-generated chunk "done," regardless of which tool wrote it.
- It tracks **progress via checklist files inside the project**, not just conversation history — this is directly useful for your "task progress and reporting" system once we define it; we should adopt this pattern rather than inventing a separate one.
- It references **Kotlin AI skills** (a skills repository maintained by the Kotlin team) and MCP servers (`klibs.io` for library discovery, Compose Hot Reload for UI iteration) — worth installing into whichever coding agent/IDE setup you end up using, since they're purpose-built for this exact contest context.

**Action before writing any code:** clone the starter kit, read its own README/AGENTS.md fully, and decide whether we scaffold the whole project from it (recommended) or just borrow specific pieces (generators, quality gate scripts). This decision should get its own line in an ADR per `best-practices.md` section 7.

---

## 3. Division-of-Labor Principle

Match task type to tool strength, not availability:

1. **Design/architecture/edge-case analysis** → Claude. This includes anything touching the order state machine, payment flow timing, or module boundaries — the stuff that's expensive to get wrong.
2. **Scaffolding and structural generation** → Koko's own generators first, general AI tools second.
3. **Bulk code generation within an established structure** (a screen, a repository class, a test suite for a known spec) → Gemini / ChatGPT, working from a spec Claude has written, not from a vague prompt.
4. **Code review for correctness against the spec** → whichever tool didn't write it, where practical (cheap cross-check), with Claude doing the final check against `best-practices.md` and the acceptance criteria before you consider it mergeable.
5. **Documentation, README, essay drafting/editing** → Claude, since this needs to stay consistent with the planning docs and the actual contest rules (300-word limit, required sections, etc.).
6. **Visual polish for submission** (icon, screenshots, thumbnail) → Canva.

---

## 4. Guardrails (non-negotiable regardless of which tool is used)

- **Never paste real secrets, API keys, or payment credentials into any AI tool**, including these — use placeholders when asking for help with config/code that touches credentials.
- Every AI-generated chunk of backend code that touches **orders, payments, or auth** gets reviewed against `best-practices.md` section 4 (Security) and section 1 (module boundaries) before merging — no exceptions for time pressure, since this is exactly where contest-embarrassing or capstone-undermining bugs hide.
- If two tools produce conflicting approaches to the same problem, bring the conflict here — don't silently pick one. It's often a sign the spec Claude wrote was ambiguous, which is worth fixing at the source.
- Keep the **shared KMP module** the authority for business logic. If a tool generates logic that duplicates a rule already defined there (e.g., re-implementing the payment timeout check inside a UI layer), that's a bug to fix, not a style choice.
- Run Koko's quality gates (format, unit tests, UI tests, build) before calling anything "done," regardless of which AI wrote it.

---

## 5. Open Items
- ~~Confirm Argon~~ — closed 2026-11-20: Argon retired, replaced by Gemini 4 Neon.
- Decide (after reading Koko's own docs) whether to scaffold the whole project from it or cherry-pick pieces — log the decision as an ADR.
- Task-progress/reporting format between you and me is still to be defined (you mentioned you'll specify this later) — once defined, check whether it can reuse Koko's in-project checklist-file pattern rather than inventing a parallel system.

---

## 6. Model & Thinking-Level Policy (added 2026-11-20)

Any Gemini 4 model may be used; pick by task criticality, not tool identity.

| Work type | Model / thinking | Roadmap tag |
|---|---|---|
| Screens, ViewModels, repositories, CRUD, tests from a given spec | Neon @ Medium | `[G:M]` |
| Auth, state machines, money/commission, payments/UPI, idempotency, anything in `best-practices.md` §4 | Neon @ High | `[G:H]` |
| Boilerplate, Gradle syntax, small lookups | Hydrogen | `[G:M]` (note model in report) |
| Stuck after one High attempt (dependency conflicts, build failures) | Carbon, or Neon @ Extra High — sparingly | note in report |

- Fresh thread per task; long threads burn quota fast (each turn resends history).
- Quota (5-hour rolling window + weekly cap) is the binding constraint in the 10-day sprint. Record observed burn in reports; if High work exhausts quota, Claude re-plans the split.
- ChatGPT Pro (trial) is an optional cross-checker, never a dependency.
- Guardrails in §4 are unchanged and apply to every model.
