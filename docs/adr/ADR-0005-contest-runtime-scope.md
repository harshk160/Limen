# ADR-0005: Contest runtime scope — in-memory stores, seeded data, local run

- **Status:** Accepted (2026-11-28); supersedes ADR-0002 for the contest

## Context
Submission is due Dec 7, 23:59 CET; the developer has about 4 hours a day. A database layer, migrations, hosting and registration flows cost more time than they add to the contest requirements (a working order loop on two platforms, a README, a video, an essay).

## Decision
- Each backend module hides its data behind a repository interface in `<module>/api`; the contest uses in-memory implementations in `<module>/internal`, seeded at startup (shops, menus, one or more buyer accounts, one shop account). Data resets when the server restarts.
- Login only; no registration, GPS permission, shop CRUD or menu-editing UI for the contest.
- The README's primary path is a local run: `./gradlew :server:run`, the desktop shop app on `localhost`, the Android emulator at `http://10.0.2.2:8080`. A Render deploy (Dockerfile, still in-memory) is a stretch if the Dec 4 checkpoint is met.
- Passwords use the JDK's PBKDF2; JWT uses Ktor's auth-jwt.

## Consequences / exceptions
- **Plain HTTP exception:** `best-practices.md` §4 says HTTPS everywhere. Local development uses plain HTTP to `localhost`/`10.0.2.2` only. Android must allow cleartext to those hosts through a network security config scoped to them; any public deployment must use HTTPS. Documented as a known MVP exception in the README.
- Restart loses orders; acceptable for the demo and stated in the README.
- Capstone T12.8 adds Exposed + PostgreSQL behind the same interfaces, so logic does not change.

## Addendum 2026-12-01 — phone testing and the Render option
- **Real UPI testing happens on a physical phone** with the debug APK sideloaded (no USB debugging). The phone reaches the PC server over the same Wi-Fi at `http://<PC LAN IP>:8080` (the debug build allows cleartext HTTP); `adb reverse` is not available in this setup. The emulator cannot complete real UPI, so it uses the labeled demo fallback. If Windows Firewall blocks Java, allow it on Private networks only. Diagnostic: open `http://<PC LAN IP>:8080/health` in the phone's browser.
- **The real UPI test uses the tester's own VPA** via `LIMEN_PLATFORM_UPI_ID` (default `demo@upi` is a placeholder and real UPI apps will reject it). Results differ per UPI app; some apps refuse intent payments to personal VPAs. The README says so.
- **Render, if time allows (stretch):** Docker is not installed locally and building the Gradle project inside a container needs an Android SDK (the build configures the Android modules). So: build the server distribution in GitHub Actions (`:server:installDist`), package it with a small JRE-only Dockerfile, push to GHCR (public image), and deploy that image on Render. The free tier sleeps after about 15 minutes idle and the in-memory data resets on wake. This also gives an HTTPS URL and avoids the LAN/firewall issues.
