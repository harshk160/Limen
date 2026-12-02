# Shared Kotlin Code Measurement

- **Measured on:** 2026-12-02
- **Scope:** Non-blank, non-comment-only Kotlin (`*.kt`) lines in active production source sets under `MobileApp/`.

## Summary

| Metric | Formula | Lines | Share |
|---|---|---:|---:|
| Client-side shared share (Android + Windows desktop) | `A / (A + B)` | `18,066 / 18,957` | **95.3%** |
| Overall shared share (including JVM Ktor server) | `A / (A + B + C)` | `18,066 / 21,347` | **84.6%** |

## Production Code Breakdown

| Category | Module | Source set | Files | Lines |
|---|---|---|---:|---:|
| **(A) Common** | `:libs:core` | `commonMain` | 16 | 537 |
| **(A) Common** | `:shared` | `commonMain` | 171 | 17,529 |
| **Subtotal (A) Common** | | | **187** | **18,066** |
| **(B) Client platform-specific** | `:shared` | `androidMain` | 14 | 468 |
| **(B) Client platform-specific** | `:shared` | `jvmMain` | 8 | 154 |
| **(B) Client platform-specific** | `:shared` | `nonWebMain` | 1 | 146 |
| **(B) Client platform-specific** | `:shared` | `mobileMain` | 1 | 11 |
| **(B) Client platform-specific** | `:shared` | `nonMobileMain` | 1 | 8 |
| **(B) Client platform-specific** | `:androidApp` | `main` | 1 | 83 |
| **(B) Client platform-specific** | `:desktopApp` | `main` | 1 | 21 |
| **Subtotal (B) Client platform-specific** | | | **27** | **891** |
| **(C) Server (JVM only)** | `:server` | `main` | 26 | 2,390 |
| **Subtotal (C) Server** | | | **26** | **2,390** |
| **Client total (`A + B`)** | | | **214** | **18,957** |
| **Overall total (`A + B + C`)** | | | **240** | **21,347** |

## Active Test Code (Counted Separately)

| Module | Source set | Files | Lines |
|---|---|---:|---:|
| `:libs:core` | `commonTest` | 13 | 849 |
| `:shared` | `commonTest` | 23 | 5,696 |
| `:shared` | `androidHostTest` | 2 | 192 |
| `:shared` | `jvmTest` | 3 | 175 |
| `:server` | `test` | 18 | 3,250 |
| **Total active test lines** | | **59** | **10,162** |

## Counting Rules

1. **Line filter:** Only Kotlin (`*.kt`) files are counted. Blank lines, single-line comments (`// ...`), and block/KDoc comments (`/* ... */`) are excluded; lines containing code plus a trailing comment are counted once.
2. **Categories:**
   - **(A) Common:** `MobileApp/libs/core/src/commonMain` + `MobileApp/shared/src/commonMain`.
   - **(B) Client platform-specific:** `MobileApp/shared/src/{androidMain,jvmMain,mobileMain,nonMobileMain,nonWebMain}` + `MobileApp/androidApp/src/main` + `MobileApp/desktopApp/src/main`. (No non-dormant platform source sets exist in `:libs:core`.)
   - **(C) Server:** `MobileApp/server/src/main` (JVM only), counted as platform-specific in the overall percentage.
3. **Excluded from production counts:** `build/`, `generated/`, `.gradle/`, test source sets (reported separately above), dormant iOS/web modules and source sets (`iosApp`, `webApp`, `iosMain`, `webMain`, `wasmJsMain`, `jsMain`), `libs/subscription`, `designsystem`, `build-logic`, and starter-kit shell scripts.
4. **Honesty note on starter-kit scaffolding:** Retained Kotlin Foundation starter-kit scaffolding that lives inside `:shared` (unused screens/repositories left in place when startup services were neutralized in T1.5) is included in the `:shared` counts above and was not separated out.
