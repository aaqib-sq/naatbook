# NaatBook

An offline-first, privacy-focused Android notebook for writing, reading, recording, and organizing Naat, Hamd, and other devotional poetry.

## Run Locally

**Prerequisites:** [Android Studio](https://developer.android.com/studio)

1. Open Android Studio.
2. Select **Open** and choose the directory containing this project.
3. Let Gradle sync the project.
4. Run the app on an emulator or physical device.

## Build variants

P4f keeps the repository's immutable CI contract intact: CI runs `assembleDebug`
and uploads `app-debug.apk`. That artifact is intentionally a **debug-signed,
release-like test APK**:

- R8 code shrinking and optimization are enabled.
- Unused resources are shrunk.
- `debuggable` is disabled.
- It keeps the regular application ID so it exercises the real upgrade/data path.

Use it for release-like device validation:

```bash
./gradlew assembleDebug
```

For ordinary Android Studio work, use the separate unminified `dev` variant. It
uses an `.dev` application-ID suffix so it can coexist with the test build:

```bash
./gradlew assembleDev
```

The production `release` variant uses the same optimizer policy. It is signed
only when a real upload key is supplied outside the repository through
`ANDROID_SIGNING_KEYSTORE_PATH`, `ANDROID_SIGNING_KEY_ALIAS`,
`ANDROID_SIGNING_STORE_PASSWORD`, and `ANDROID_SIGNING_KEY_PASSWORD` (with
fallback support for `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`):

```bash
./gradlew assembleRelease
```

Without that private key, Gradle can still validate R8 and emits an unsigned
release APK. Never commit a release keystore, signing password, or R8 mapping file.

## Build from CI

The **Android APK Build** workflow (`.github/workflows/build.yml`) runs
`./gradlew assembleDebug --stacktrace` on every push to `main`, on pull requests,
and on manual dispatch. Because `assembleDebug` depends on `testDebugUnitTest` in
`app/build.gradle.kts`, CI also runs the unit test suite (and `lintVitalDebug`)
before uploading the `naatbook-debug-apk` artifact.

CI debug builds are signed with the shared `app/debug.keystore` (standard debug
password `"android"`) so consecutive CI artifacts can update in place without
forcing an uninstall. If you previously installed a build signed with a different
debug key, export a backup before uninstalling it.

## Verification

Run the repository verification gate before handing off a P4 build:

```bash
./scripts/verify-p4.sh
```

The script runs the focused JVM/Robolectric suite, builds both optimized debug
and release APKs, checks that APKs were emitted, checks patch whitespace, and
fails if the branch contains changes under `.github/workflows/`. Individual
tests can be run with `./gradlew testDebugUnitTest`; reports are written beneath
`app/build/reports/tests/testDebugUnitTest/`.
