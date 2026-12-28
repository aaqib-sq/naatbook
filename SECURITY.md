# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy issue in NaatBook, please **do not** open a public issue. Email the details to:

- **naatbooksupport@gmail.com**

Include steps to reproduce, the affected app version or commit, and any relevant impact details (without sending private user entries or credentials).

## Security & Privacy Model

- **Local-first storage:** entries, folders, recordings, and imported fonts stay on the device unless the user explicitly enables Google Drive backup.
- **No auto-backup:** `android:allowBackup="false"` prevents Android Auto Backup from uploading app data automatically.
- **Minimal Drive scope:** optional Drive backup uses `drive.file` only, so the app can access only files it created.
- **Release signing isolation:** production signing keys are never committed to this repository; `.github/workflows/release.yml` loads them exclusively from GitHub Secrets (`ANDROID_SIGNING_*`).
- **Shared debug keystore note:** `app/debug.keystore` (standard debug password `"android"`) is intentionally committed so CI debug builds share one signature for in-place test upgrades. It is never used for production Play Store releases.
- **Automated security scan:** a manual Strix workflow (`.github/workflows/strix.yml`) is available for deeper security audits when dispatched with an API key secret.

## Supported Versions

Security fixes target the latest commit on `main` and the latest published release.
