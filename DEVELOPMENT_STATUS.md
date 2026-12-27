# Phase 1 • foundation

Implemented in [PR #1](https://github.com/squidman777/System/pull/1). Awaiting approval. Phases 2–10 have not started.

- Kotlin, Compose, Room with exported schema v1, local first-open date, backup exclusions, original launcher icon, Gradle wrapper and Android CI. See README.md for phone and ADB tests.
- Local JDK 21 / SDK 36 validation passed. Two JVM tests per variant passed with no skips. Android lint reported zero errors and two Kotlin plugin version notices. Debug assembly and apksigner verification passed. APK targets 36, minimum 30. No internet or device administration requested.
- The first CI attempt failed at SDK setup. [Corrected run](https://github.com/squidman777/System/actions/runs/52146091077) passed. Check the latest PR checks for the revision with pinned actions, Room schema management and backup rules. Each run publishes System-debug and validation-reports on success.
- No physical phone or emulator test performed. JVM tests use a fake DAO. Real Room persistence, appearance and Realme compatibility require the phone check. Debug signing is for testing only. No release key was generated. No navigation, quests, authorizations or restrictions are active.
