# Contributing to NaatBook

Thanks for helping improve NaatBook. Please read [AGENTS.md](AGENTS.md) and [PRD.md](PRD.md) for architecture notes, non-negotiables, and current conventions.

## Workflow

1. Create a focused branch from `main` (one unit of work per PR).
2. Keep changes minimal — touch only what the task requires.
3. Add or update focused unit tests in `app/src/test/` for behavior changes.
4. Run verification before opening a PR:

   ```bash
   ./scripts/verify-p4.sh
   ```

   This runs `testDebugUnitTest`, builds both optimized `debug` and `release` APKs, checks whitespace (`git diff --check`), and verifies that `.github/workflows/` was not modified unexpectedly.
5. Open a pull request against `main` using the PR template. Do not push directly to `main`.

## Build Variants

- **`dev`** (`./gradlew assembleDev`): unminified, debuggable build with `.dev` application-ID suffix for everyday Android Studio development.
- **`debug`** (`./gradlew assembleDebug`): R8-optimized, non-debuggable test APK signed with the shared debug key (`app/debug.keystore`). Running `assembleDebug` also runs `testDebugUnitTest`.
- **`release`** (`./gradlew assembleRelease`): production R8-optimized build. Signed only when `ANDROID_SIGNING_*` (or fallback `KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD`) env vars point to a private upload keystore.

## Core Rules

- **Offline-first & private:** no analytics, no ads, no accounts. `INTERNET` is used only for optional user-opted Google Drive backup/sync. Keep `android:allowBackup="false"`.
- **Database migrations:** every Room schema change requires an explicit `Migration`. Never use `fallbackToDestructiveMigration()`.
- **CI workflow contract:** do not modify `.github/workflows/` unless explicitly discussed and aligned with `scripts/verify-p4.sh`.
- **No secrets:** never commit release keystores, passwords, API keys, or R8 mapping files.
