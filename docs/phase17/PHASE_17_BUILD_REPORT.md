# Phase 17 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Value |
|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Result | **BUILD SUCCESSFUL in 17 m 8 s** |
| Version | 0.6.4-beta, versionCode 12 |
| Release APK | 3,706,868 bytes, SHA-256 `4781c41e96a4cef85be8e0255b9010f0bdbcb593b39799e1661a911c4243a31d` |
| Signing | same certificate `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (installs over earlier builds) |
| Tests | 533 / 0 failed / 2 skipped |
| Lint | 0 errors, 52 warnings, 9 hints |
| New dependencies / permissions | none |
| New resources | `res/xml/data_extraction_rules.xml` |
| Build blockers | none |

Not installed on a phone (no device available). Signing key still only in this cloud session.
