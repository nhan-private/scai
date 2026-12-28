# Phase 12 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Result |
|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks` |
| Result | **BUILD SUCCESSFUL** in 15 m 23 s (105 tasks executed) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21; minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), unchanged |
| Debug APK | 65,117,233 bytes |
| Release APK | 3,689,616 bytes (Phase 11: 3,607,696; +82 kB) |
| Release SHA-256 | `fd47d42828d25318492e99eb0ff440aa291604bc4bb545197a0c0e9a6c44225b` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7`, the **same certificate** as before, so it installs over earlier builds |
| Tests | 465: 464 passed, 0 failed, 1 skipped |
| Lint | 0 errors, **51 warnings** (same as Phase 11), 9 hints |
| New dependencies | None |
| New permissions | None |

Lint: a first full build of Phase 12 showed 55 warnings. Four were new style hints in Phase 12 code (`Bitmap.scale`, `String.toUri` ×2, `SQLiteDatabase.transaction`). They were fixed and the full build was run again; the figures above are from that second build, which matches the committed code.

Signing credentials are read from environment variables and are not stored in the repository.
