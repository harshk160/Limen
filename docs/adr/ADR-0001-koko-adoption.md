# ADR-0001: Koko Adoption Scope and Gradle Module Layout

- **Status:** Accepted (2026-11-20) — T0.7 trial passed; resolves T0.3
- **Date:** 2026-11-20

## Context (facts from the T0.2 report)
- Koko is an MIT-licensed monorepo: `MobileApp/` (Gradle root; `:androidApp`, `:desktopApp`, `:webApp`, `:shared`, `:designsystem`, `:libs:subscription:*`), `Web/` (Firebase Cloud Functions), `Documentation/` (git submodule), `skills/` and `AiGuidelines/` for coding agents.
- It is built around Firebase auth, Room (local DB), Adapty/RevenueCat, AdMob and credits. It has **no Ktor/Postgres backend**.
- It ships generators (`generate_screen.sh`, `make_local.sh`, `create_module.sh`, `refactor_package.sh`), a CI workflow (`pr_checks.yml`) and four quality gates. Its docs forbid `./gradlew check|build|clean build` because they pull in iOS targets.
- On Windows it needs Developer Mode + `core.symlinks=true` (agent skill discovery) and Git Bash/WSL with perl.

## Decision
1. **Full scaffold, not cherry-pick.** Generators, gates, CI, conventions and agent skills are exactly the contest-aligned value; rebuilding them wastes days we don't have.
2. **Import by file copy, never by git history.** Contest rules forbid pre-contest commits, so do not merge or fetch Koko history into `Limen`. Copy the tree (preserving symlinks), excluding `.git` and the `Documentation/` submodule. Keep Koko's MIT notice in `THIRD_PARTY_LICENSES/koko-MIT.txt`; project LICENSE stays Apache-2.0.
3. **Targets:** Android (buyer) + Desktop/Windows (shop counter). iOS and web code stay in the repo, dormant: never built, tested or claimed. The README states supported targets explicitly. Delete them only if they block the build.
4. **Koko features disabled/unused:** Firebase, KMPAuth social login, subscriptions, AdMob, credits, push, AI proxy, `Web/`. Keep `PREMIUM_FEATURES_ENABLED=false` and `AUTH_SOCIAL_LOGIN_ENABLED=false`. Our auth is Ktor email/password + JWT; Koko's `UserRepository` is re-implemented over our API client. Koko's startup anonymous sign-in must be confirmed off in T1.2.
5. **Module layout** (Gradle root stays `MobileApp/`):
   - `:libs:core` — new pure-KMP library (via `create_module.sh`): Money, status enums/state machines, commission calculation, serializable DTOs, `PaymentRepository` interface.
   - `:shared` — Koko's app layer: UI, ViewModels, API client, platform actuals; buyer and shop entry composables.
   - `:server` — Ktor, JVM-only; depends on `:libs:core` **only**, never `:shared` (Firebase/Room/Koin baggage).
   - `:androidApp` launches the buyer flow; `:desktopApp` launches the shop flow.
   - Rationale: one source of truth for money/DTOs/state rules across client and server (`tech-stack.md` §2). *To verify in T2.1:* the target set of `create_module.sh`'s convention plugin.
6. **Conventions:** adopt Koko's (generators, dual-overload screens, Koin, Navigation 3, `BackgroundExecutor`). Deviations: (a) `PaymentRepository` stays an interface — it meets Koko's own "2+ implementations" test (simulated-UPI now, real gateway later); (b) Room is unused in MVP, the server is the source of truth; (c) `:libs:core` DTOs are `@Serializable` and shared by server and client, and enums/Money are used without remapping; Koko's domain/DTO split applies inside `:shared` only.
7. **Quality gates (exact, from `MobileApp/`):** `./gradlew spotlessCheck`; `./gradlew :shared:jvmTest :shared:testAndroidHostTest`; `./gradlew :androidApp:assembleDebug`; screenshots (local-only, optional) `:shared:recordRoborazziAndroidHostTest` / `verifyRoborazziAndroidHostTest`. Add a Desktop compile check and, later, `:server:test`. Never `check`/`build`.
8. **Process:** Koko's `PROGRESS_*.md` files (git root) are agent working files. `task-details.md` stays authoritative.

## Consequences / risks
- Dependency versions: trust `MobileApp/gradle/libs.versions.toml`, not the docs (README says Kotlin 2.3.20; AGENTS.md lists CMP 1.11.1 and 1.10.3). Koko pins Gradle 9.7.1 / AGP 9.3.1 / Kotlin 2.4.10 — newer AGP than the T0.1 template; confirm Android Studio accepts it in T1.2.
- `compileSdk 37` requires Android SDK Platform 37 (T0.1 has 36.1).
- Tests run on a JDK 21 JVM auto-provisioned by the foojay resolver (needs network on first run); first builds are slow.
- Large unused surface area (Firebase, ads, iOS, web) adds noise and build time; accepted as cheaper than stripping it.

## Go/no-go gate (T0.7) and fallback
Koko is **optional** for the contest (listed as a "Getting started" resource; requirements are KMP, at least two platforms, created for the contest, public GitHub + README). It is adopted only if the pristine clone builds and runs here within a 90-minute timebox with no version changes. Otherwise fall back to the Android Studio KMP wizard template at the T0.1-verified versions (Gradle 9.5.1, AGP 9.1.1, Kotlin 2.4.21, CMP 1.12.2), keep the same module layout (`:libs:core`, `:shared`, `:server`), and add Spotless/CI ourselves.

## Version policy
Do not bump any Koko version. Environment changes only: Gradle JDK = Temurin 17; install SDK Platform 37 (AGP 9.3 supports up to API 37). AGP 9.3.0–9.3.1 lint crashes on JDK 17 (fixed in 9.3.2+); lint is not one of Koko's gates, so leave 9.3.1 unless lint is added, then move to 9.3.3. Server dependencies (Ktor etc.) must reuse Koko's `libs.versions.toml` entries (Ktor 3.5.2).

## T0.7 result and environment notes
Trial passed on the pristine clone with no version changes. Notes: (1) Koko pins `gradle/gradle-daemon-jvm.properties` to JDK 25; we set it to 17 with `updateDaemonJvm --jvm-version=17` to match AGP 9.3's default JDK and Koko's CI (Zulu 17) — commit that file. (2) Machine-specific settings (`org.gradle.java.home`, `local.properties`, `GRADLE_USER_HOME=D:\Gradle_Cache`) stay out of git; keep them in user-level Gradle config. (3) Expect a ~20 min cold first Android build; warm builds are fast. (4) Unresolved: whether Firebase/anonymous sign-in executes at startup — checked in T1.1.

## T1.1 result and follow-ups (2026-11-21)
Imported without history, renamed to `io.github.harshk160.limen`, repo at `harshk160/Limen`. (1) Koko's startup runs anonymous sign-in, analytics, feature-flag refresh and an FCM listener, and Android auto-initializes Firebase from the leftover `google-services.json` — contradicts decision 4; removal is task T1.5. (2) A 262-character iOS header path breaks Windows tooling (`Expand-Archive`, `git add` without `core.longpaths`); a judge cloning on Windows could hit this, so either remove/ignore that generated path or document `git config core.longpaths true` in the README. (3) Koko's shell scripts arrived with CRLF; add a `.gitattributes` forcing `*.sh text eol=lf` so generators and CI keep working.

## T1.2/T1.3 result (2026-11-21)
Gates pass on Limen. Note: after `refactor_package.sh`, run `spotlessApply` once (renamed packages change import order). CI desktop compile task: `:desktopApp:compileKotlin`. Long-path fix is folded into T1.5 (the offending iOS subpackages belong to the Firebase/auth/push libraries being removed); README fallback remains `git config core.longpaths true`. Commit authorship: T1.1 commits carry a different email than the rest; add that email to the GitHub account (no history rewrite) so contributions attribute correctly.

## JDK launcher decision (2026-11-27)
Gradle's daemon is pinned to JDK 17 by `gradle/gradle-daemon-jvm.properties`; the shell launcher defaults to Android Studio's JBR (JDK 25). Decision: leave Windows `JAVA_HOME` untouched, stop overriding it per shell (overriding changes the launcher JVM and invalidates the configuration cache), and accept the harmless JDK-25 launcher warning. New modules set `jvmToolchain(17)` so bytecode matches CI (Zulu 17). `:server` uses only the existing version catalog; no Koin on the server.
