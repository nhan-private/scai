# Phase 15 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Value |
|---|---|
| Version | 0.6.2-beta (versionCode 10) |
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Duration | 18 min 36 s |
| Gradle result | BUILD FAILED — only because of the test failure P15-K8 (see the automated test report); all assemble and lint tasks succeeded |
| Tests | 510: 508 passed, 1 failed (P15-K8, environment; isolated afterwards), 1 skipped |
| Lint | 0 errors, 51 warnings, 9 hints |
| Release APK | `app-release.apk`, 3,706,000 bytes, SHA-256 `7b79afc82fdf65e2733222a8b470be7e3468a7a09966fbafc922c9d4478f0624` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as all earlier releases; installs over 0.6.1-beta) |
| Dependencies / permissions | None added |
| After the build | `MonitorWithCameraTest` re-run alone with the dialog test isolated: 6 tests, 0 failures, 1 skipped. The next full build (Phase 16) runs the whole suite again. |

Hardware install: NOT VERIFIED (no phone).
