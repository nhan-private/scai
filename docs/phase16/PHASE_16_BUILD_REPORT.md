# Phase 16 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Value |
|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Result | **BUILD SUCCESSFUL in 17 m 17 s** |
| Version | 0.6.3-beta, versionCode 11 (Phase 15: 0.6.2-beta / 10) |
| Release APK | `app-release.apk`, 3,706,352 bytes (+352 B), SHA-256 `5ff74ea9eaff4a0f25805b56925609a82442397b1fce2b8336fc9025c259a5d1` |
| Signing | same certificate, SHA-256 `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` → installs over earlier versions |
| minSdk / targetSdk | 29 / 36 |
| Tests | 525 / 0 failed / 2 skipped |
| Lint | 0 errors, 52 warnings, 9 hints |
| New dependencies / permissions | none |
| New resources | `res/xml/network_security_config.xml` |

The signing key still exists only in this cloud session (Phase 13 D14). Not installed on a phone (no device).
