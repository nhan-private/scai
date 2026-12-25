# Phase 17.5 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

| Item | Result |
|---|---|
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Result | **BUILD SUCCESSFUL** in 17 min 26 s, exit 0 |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21; minSdk 29, targetSdk 36 |
| Version | 0.6.5-beta, versionCode 13 (`aapt2 dump badging`) |
| Release APK | 3,739,636 bytes, R8 minified |
| Release APK SHA-256 | `39f2bd1beff92055387e60ca2bc82ed1447e077f67085b667964e4d68e1cdef0` (rebuilt after the lint fix below) |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7`: the same as every earlier release, so the APK updates in place |
| Debug APK | built (65 MB, unminified) |
| Tests | 553, 0 failed, 3 skipped (test results report) |
| Lint | 0 errors, **52 warnings**, 9 hints. This matches Phase 17. The full build first reported 53; the extra one was `ObsoleteSdkInt` in the new `DecoderSupport.kt`. It was fixed, then lint and the release APK were rerun. |
| New dependencies | **None** |
| New permissions | **None** |
| Size change | Release APK +~0.33 MB compared with 0.6.4-beta (Phase 17: 3.41 MB), from the new code and strings. |

**Remaining lint warnings:**
- Newer library versions available, as in earlier phases. They were not upgraded, to avoid untested changes.
- Two `ModifierParameter` warnings.
- One `UseKtx` warning.
- All of these warnings existed before Phase 17.5.

**Signing key:** it still exists only in this cloud session (handoff §4).
