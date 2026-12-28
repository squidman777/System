# Phase 1 • foundation

Implemented in [PR #1](https://github.com/squidman777/System/pull/1). Approved by the user after successful final validation in [run 52146807186](https://github.com/squidman777/System/actions/runs/52146807186).

- Kotlin, Compose, Room with exported schema v1, local first-open date, backup exclusions, original launcher icon, Gradle wrapper and Android CI. See README.md for phone and ADB tests.
- Local JDK 21 / SDK 36 validation passed. Two JVM tests per variant passed with no skips. Android lint reported zero errors and two Kotlin plugin version notices. Debug assembly and apksigner verification passed. APK targets 36, minimum 30. No internet or device administration requested.
- The first CI attempt failed at SDK setup. [Corrected run](https://github.com/squidman777/System/actions/runs/52146091077) passed. Check the latest PR checks for the revision with pinned actions, Room schema management and backup rules. Each run publishes System-debug and validation-reports on success.
- No physical phone or emulator test performed. JVM tests use a fake DAO. Real Room persistence, appearance and Realme compatibility require the phone check. Debug signing is for testing only. No release key was generated. No navigation, quests, authorizations or restrictions are active.

# Phase 2 • interface

Four destinations with Daily Quests as home, system Back handling, saved player name, accent and motion preferences, empty history and unassigned progression. Original Compose glyphs and window styling. Reusable in-app notice component is dormant. Room storage and its first-open date remain accessible in Settings.

Local validation passed on JDK 21 and SDK 36. Four tests per variant (two navigation and two storage), no skips. Lint passed with two Kotlin update notices. Debug assembly passed. Two local signing passes with a disposable key matched the expected certificate. A mismatched certificate was rejected.

See the PR's Android check for the emulator navigation test and its four actual captures. Physical Realme testing remains outstanding. The preview uses a temporary CI identity. Stable signing requires the protected main workflow and owner configuration in SIGNING.md. No live signing credentials verified. No Phase 3 work, policy enforcement, quest assignment or progress simulation. Await explicit approval.

## Accelerated Stage 1
User superseded individual phase gates with three sequential stages. Player system added with Room v2 automatic migration, per-date transactional completion, 90-day progression, study sessions, health modes and weekly adaptation. Local full build passed 8 tests per variant, lint and assembly. On-device checks deferred to Stage 3.

## Accelerated Stage 2
Implemented trusted-person verification, protected policy changes, constrained selection, shared elapsed-time window, independent DNS and Chrome policy requests, strict consent and recovery. Initial full build passed 11 tests in each variant, lint and debug assembly. These tests validate logic only. No device provisioning or policy activation occurred. Candidate and debug artifacts exclude enforcement. Development is separately marked testOnly. Device tests and private signing remain release gates.

## Accelerated Stage 3 • RC1
The earlier interface-only Actions run failed at emulator startup with no captures. Candidate CI uses a pinned emulator runner, a real enabled quest, persistence and XP assertions, and screenshot collection.

Local regression passed on debug, release, development and candidate, each with 11 tests, zero skips and lint showing only two version notices. All four APKs assembled. SQLite executed Room's generated migration with a populated installation table. Date, schema keys, columns and integrity passed. Verified APK alignment, certificate match between local candidate and local debug, non-debuggable candidate manifest and testOnly development manifest. Recovery now checks actual suspended state before the drill and verifies DNS rollback. Uninstall broadcasts remove selections where Android delivers them. See ACCEPTANCE.md for residual risks.

Use the candidate PR checks for the current CI result. No personally signed owner build, Realme hardware, enforced DNS/Chrome, 30-minute enforcement or strict recovery has been validated. A production release is not authorized.

Candidate run 52151337434 passed packaging, JVM tests, lint and migration but the Google APIs emulator timed out before boot. Retrying the same checks with Android 16 AOSP on Ubuntu 24.04 and software rendering.

Run 52153890820 booted Android 16 but a Quickstep launcher ANR blocked navigation. Candidate code was unchanged. The CI revision reduces emulator load and handles only the launcher dialog, retaining all app assertions.

## RC2 • functionality correction
RC1 exposed excused illness/injury study as 0/0 and recomputed earlier attributes using the latest health mode. Recovery and walking legitimately earned completion XP without STR. No physical record was examined. Room v3 preserves RC1 rows and stores exercise entries and earned-credit flags. Recovery no longer assigns mandatory zero-minute study or rewards excused work. Daytime eligibility excludes sleep, with authorization for reduced commitments. Exercise guidance, actionable quest rows, conditional notices and compact sections replace the previous category list.

Protection center reads Android state, separates Family and Adult endpoints, and adds reviewed social apps to independent restrictions. System Trial is a separate data-safe install with no admin receiver. The standard non-debug candidate supports owner checks. Strict activation remains unavailable there. Never enroll an ephemeral build. The temporary RC1 CI signing key is unavailable, so in-place upgrade from that CI build cannot be guaranteed.

Local targeted regressions and full validation passed. Each of five variants passed 16 tests with no skips, no lint errors and two version notices. All APKs assembled. SQLite migration preserved a seeded workout and first-open date. Trial and candidate passed signature and alignment checks. Prior RC1 automation was obstructed by Android's launcher and System UI dialogs. See the RC2 PR checks for emulator results. The installed phone, real filtering, Chrome policy behavior, exact alarms, enrollment, signing continuity and strict recovery require physical verification.

## RC3 • Device Owner corrections
RC2 Trial omitted its admin receiver, debug refused policies and standard required actual ownership. RC2 also rejected manual provider mode and omitted the internet permission for Android's TLS preflight. RC3 accepts Automatic or known CleanBrowsing hosts, checks policy readbacks, reconciles policy drift at restart, retains explicit signer-bound selections and gates strict activation on a fresh authenticated recovery drill plus physical confirmation. TestOnly and release signing instructions are in RC3.md. No changes to the player, navigation or database schema.

All five local variants passed 21 tests each, no skips, with two plugin version notices per lint report and zero errors. Migration passed. Candidate signature and alignment verified. Development and release signing helper tested with one disposable identity, not the user's permanent private key. See PR checks for the isolated Android 16 test-only owner probe. No Realme provisioning, DNS filtering proof, strict activation or production signing claimed.

## RC4 · integration candidate
Standard DNS-only VPN, foreground limits, authorization wizard, owner integration, and alternating workouts are implemented. Room 1 → 4 migration SQL passed locally. CI runs the Android 16 Standard tunnel probe, navigation and temporary owner checks. See RC4_PROTECTION_REPORT.md for acceptance gates. No Realme tests, enrollment or permanent signing have been performed. Do not rely on protection until device checks pass.

The first RC4 AVD run 52228928073 reported SERVFAIL on both virtual DNS routes despite passing transport checks. Added same-profile HTTPS upstream and made valid positive answers mandatory for both routes. Local suite passed 26 tests per variant and the signing tool passed with a disposable identity. Physical proof remains pending.

Run 52230942549 failed the tightened gate with HTTPS timeout and IllegalStateException in the direct TLS path. The direct path now uses the physical Network socket factory instead of protecting an uninitialized socket. Both answer assertions remain mandatory.

## System MAX · physical acceptance pending
Built on RC4 08ec015, whose corrected DNS probe passed in run 52233063373. Audit found an online recovery gate, unbound recovery evidence, VPN retry state loss, strict configuration drift, and an entertainment alarm crossing midnight. MAX binds the offline drill to the build, signer and policy profile, checks effective restrictions, protects System app controls, and keeps lockdown off. No player or database changes. See MAX_MANAGED.md and the current PR workflow for validation. Personal signing, ownership, Realme DNS and app denial, reboot and recovery remain unverified.

MAX run 52236626926 caught a managed VPN authorization conflict. Android clears ordinary VPN authorizations on DISALLOW_CONFIG_VPN. The managed path now uses the DPM always-on grant with lockdown false. The probe starts without an ordinary grant and requires a live service, policy readback and offline removal.

## MAX 1.0.1 · version 8
Targeted legacy administrator enrollment and deactivation warnings, code-checked removal and VPN controls, explicit tunnel shutdown, alerts and Android 16 test coverage. Standalone unsigned release artifact added. See ANTI_TAMPER.md for setup, verification scope and Android limits. No player or schema changes. Realme testing remains pending.
