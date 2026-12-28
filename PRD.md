# NaatBook — Product Requirements Document

> Living document. Update it whenever scope, priorities, or shipped status change.
> Last updated: 2026-12-28. Status reflects `main` at versionName 1.0.0
> (versionCode 1), Room DB schema v9. Rewritten from the code on `main`;
> unmerged branch work is deliberately not described here until it merges.

## 1. Product overview

**NaatBook** is an **offline-first, privacy-focused Android notebook** for
writing, reading, recording, and organizing Naat, Hamd, and other devotional
poetry.

- **Platform:** Android only (minSdk 24, targetSdk/compileSdk 36)
- **Language/stack:** Kotlin, Jetpack Compose (Material3), Hilt (DI), Room
  (persistence, schema v9), Preferences DataStore (settings), Media3 (audio
  playback)
- **Package:** `com.aaqib.naatbook` (applicationId — Play Store identity).
  Kotlin namespace: `com.aistudio.mynaatnotebook`.
- **UI languages:** English and Urdu strings. Selecting Urdu changes strings
  only; layout direction is always pinned LTR and never mirrors.

## 2. Goals

1. A beautiful, dependable place to keep devotional poetry — text and voice.
2. **Fully usable offline.** Every core feature works with no network at all.
   The network is used only for the optional, user-enabled Google Drive
   backup/sync (§4.8); nothing else in the app needs it.
3. **Privacy by construction:** no analytics, no ads, no app accounts. The
   notebook and voice recordings never leave the device except by explicit
   export or the opt-in Drive backup/sync the user turns on.

## 3. Non-goals

- No required cloud sync and no multi-device support beyond the optional
  Drive backup/restore the user enables. No sharing/social features.
- No NaatBook accounts or sign-in. The only sign-in in the app is the Google
  sign-in the user performs themselves to connect their own Drive for the
  optional backup/sync.
- No server-side components, no push notifications for content.
- `android:allowBackup="false"` — Android Auto Backup is deliberately disabled
  so the OS never silently uploads the database or recordings to Google Drive.
- No content analytics, ever.

## 4. Feature requirements

### 4.1 Library
- Browse entries grouped by the nine-category taxonomy (single source of truth
  in `NaatCategories`):
  `Naat, Hamd, Manqabat, Salam, Qasida, Nasheed, Nazm, My Kalam, Others`
- Favorites filter, "Recent" ordering by last-edit time, category counts and
  empty-state guidance.
- **Search over title and lyrics only** (no poet search, no in-reader find),
  with Arabic-script folding: harakat/tatweel ignored and Urdu/Arabic letter
  variants folded the same way on query and stored text, so spelling variants
  of the same word still match.

### 4.2 Editor
- Create/edit entries: title, poet, category, lyrics.
- **Draft autosave** with unsaved-changes detection and a safe discard policy —
  closing the editor must never silently lose work.
- Attach up to **two audio files** per entry (primary + secondary): record
  in-app or import a local file.

### 4.3 Audio recording
- In-app recording (mic) with pause/resume, live recording meter, and
  elapsed-time accounting that survives pauses.
- Recordings stored in app-private storage; orphaned files are cleaned up by
  the audio lifecycle coordinator (no storage leaks).

### 4.4 Playback
- Media3-based playback: in-app preview, background playback, lock-screen
  controls, global mini-player.
- Playback must survive back-navigation, minimize, and screen lock.
- Pause automatically when audio output is disconnected (wired/Bluetooth).

### 4.5 Reader
- Immersive reading mode for lyrics with proper **Nastaliq/RTL** rendering for
  Urdu text.
- Adjustable font size, auto-scroll, light/dark/system theme.

### 4.6 Settings
- Theme mode (system/light/dark), language (English/Urdu), typography
  (including custom fonts, §4.9), app lock (§4.10), local backup, Drive
  backup/sync (§4.8), intro/onboarding replay, data management, about.
- Settings persist via Preferences DataStore.

### 4.7 Local backup & restore (user-controlled)
- Export the whole notebook (entries + audio + imported fonts) as a **ZIP
  archive** to a user-chosen location; import it back from a user-chosen file.
- Format v2: JSON manifest (`naatbook_data.json`) + content-hashed audio paths
  (`audio/<sha256>.<ext>`).
- Import must be **safe against malicious archives**: reject Zip-Slip paths,
  enforce entry-count (10k), JSON-size (16 MB), and total-size (2 GB) budgets.
- Export must be **atomic**: stage and fsync the complete archive before
  touching the destination, so a failure can never truncate a previously
  valid backup.

### 4.8 Google Drive backup & sync (optional, user-enabled)
- Off by default. The user connects their own Google account in Settings
  (Google sign-in); only then is `INTERNET` used, and only for Drive
  backup/sync/restore.
- Backup uploads the same ZIP format as local backup to the user's Drive;
  restore downloads and imports it. Newest backups are kept (older ones
  pruned, a pinned backup is never pruned).
- The app must remain fully usable with Drive never connected.

### 4.9 Custom fonts
- Users can import their own font files; imported fonts are stored in
  app-private storage, listed in the font picker, applied to lyrics text, and
  included in backups so they survive restore.
- A bundled Nastaliq font is the default for Urdu text.

### 4.10 App lock
- Optional PIN lock with a lockout after repeated wrong attempts.
- Optional **biometric unlock** (fingerprint/face via the system
  `BiometricPrompt`) alongside the PIN; PIN entry always remains available as
  fallback.
- Lockout recovery: the lock screen offers emergency export of the current
  library before any data-clear — an **AES/GCM-encrypted** file whose key is
  app+device-bound in the Android Keystore (never written into the file or any
  backup), plus Drive restore when connected. The encrypted emergency file is
  unrecoverable after uninstall or factory reset; Drive backup is the primary
  safety net.

## 5. Quality requirements

- **Correctness first:** every DB schema change ships an explicit Room
  migration; `fallbackToDestructiveMigration` is forbidden — a missing
  migration must fail loudly, never erase the notebook. Current schema: **v9**.
- **Resource safety:** native resources (MediaRecorder, ExoPlayer) must be
  released on every path, including failure paths.
- **Tests:** JVM/Robolectric unit tests cover migrations, DAO correctness,
  backup atomicity, draft policies, search folding, lock, and playback
  policies (142 `@Test` methods across 33 test files on `main` at this
  writing). CI runs `testDebugUnitTest` before every `assembleDebug`.
- **Release builds:** R8 code shrinking + resource shrinking on `debug`
  (release-like test APK) and `release`; narrow, deliberate ProGuard rules.
- **Verification gate:** `./scripts/verify-p4.sh` runs the test suite, builds
  both optimized APKs, checks patch whitespace, and fails if the branch
  changes `.github/workflows/` (immutable CI contract).

## 6. Build & release

- Variants: `dev` (unminified, `.dev` suffix, for Android Studio), `debug`
  (R8-optimized, debug-signed, **not** debuggable — the CI-published test
  artifact), `release` (R8-optimized, signed only when a real upload key is
  supplied).
- **Signing:** release keystore is provided exclusively via environment
  variables (`ANDROID_SIGNING_KEYSTORE_PATH`, `ANDROID_SIGNING_STORE_PASSWORD`,
  `ANDROID_SIGNING_KEY_ALIAS`, `ANDROID_SIGNING_KEY_PASSWORD`) or GitHub
  Secrets in CI. **Never commit a keystore, password, API key, or R8 mapping
  file** (enforced by `.gitignore`: `*.jks`, `*.keystore`). Never commit
  personal information such as email addresses either; commits use a noreply
  address.
- CI (`.github/workflows/`):
  - `build.yml` — builds the optimized debug APK on every push to `main`, on
    PRs, and on manual dispatch; uploads `naatbook-debug-apk`.
  - `release.yml` — manual; decodes the base64 keystore from secrets into
    `RUNNER_TEMP` and publishes a signed release.
  - `strix.yml` — manual AI-assisted security pentest (Strix).

## 7. Shipped status (as of 2026-12-28, `main`)

- **Release v1.0.0** published on GitHub (2026-11-13). `versionCode` 1 /
  `versionName` 1.0.0 on `main`; Room schema **v9**.
- Everything in §4 is implemented on `main`: nine-category library with
  title+lyrics search, editor with draft autosave and two-audio attach,
  recording, Media3 playback, reader with auto-scroll, English/Urdu UI,
  local ZIP backup/restore (format v2), optional Google Drive backup/sync,
  custom font import, and PIN + biometric app lock with encrypted emergency
  export.
- Work on unmerged branches is not shipped and is not described here; it
  enters this document only after it merges to `main`.

## 8. Known gaps / suggested next steps

1. **Play Store release:** bump `versionCode`/`versionName` deliberately
   before the first store upload.
2. **Maintainability:** `NaatViewModel` is large and owns too much; consider
   splitting recording/playback/draft responsibilities into dedicated
   ViewModels. Treat it as legacy-to-split; don't make it bigger without
   reason.

## 9. Maintenance rules

- After every major merge, reconcile `PRD.md` and `AGENTS.md` against the code
  — docs describe `main` as it is, never as planned.
- Once a month, clean the whole repo: stale documents, dead links, outdated
  dates, and open pull requests that have gone stale.
- Never commit personal information (emails, keys, passwords).
- At the end of every task, report what changed and what remains.

## 10. Glossary

- **P2/P3/P4** — development phases used in this repo's history (see
  `AGENTS.md`). Lettered sub-phases (P4a…P4g) are incremental
  hardening/polish milestones.
- **P4 contract** — the immutable CI + verification discipline: `assembleDebug`
  artifact, `verify-p4.sh` gate, no workflow changes without explicit process.
