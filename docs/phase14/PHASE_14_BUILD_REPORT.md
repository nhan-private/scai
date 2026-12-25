# Phase 14 — Build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

## Final build

| Item | Value |
|---|---|
| Source commit | `d0d94d7` (app sources; later commits change documentation only) |
| Command | `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks --continue` |
| Result | **BUILD SUCCESSFUL in 18 m 31 s** |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21; minSdk 29, targetSdk / compileSdk 36 |
| Version | **0.6.1-beta, versionCode 9** (was 0.6.0-beta, 8) |
| Release APK | `app/build/outputs/apk/release/app-release.apk`, 3 706 000 bytes, R8-minified |
| Release APK SHA-256 | `3e741b35811726782954567c587c1c44c45e7c98cdac0efa47228cdd9fea85e9` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` — same as every release since 0.5.x, so it installs over 0.6.0-beta |
| Debug APK | 65 166 385 bytes (`-debug` suffix) |
| Tests | 488, 0 failed, 1 skipped (manual simulator tool) |
| Lint | 0 errors, 51 warnings, 9 hints (unchanged) |
| New dependencies | None |
| New permissions | None (battery and thermal readings use APIs that need no permission) |

An earlier full build of the same phase (commit `d238970`, before the peaking change) was also successful:
19 m 37 s, 488 tests, 0 failed, release APK SHA-256
`a1f78f11e7cfdb7085750b31e02aa0915d0147897b0783c20b18f16f4642cab5`. It is superseded by the build above.

## Changed source files (app)

| File | Change |
|---|---|
| `core/live/MonitorPipeline.kt` | Sharpening reads known pixels; unused transformed-image write skipped (JPEG and UVC paths) |
| `core/analysis/MonitorTools.kt` | Branch-free absolute value in the peaking edge test |
| `core/diag/DeviceHealth.kt` | New: device health sample, summary and tracker |
| `domain/LiveViewController.kt` | Optional health tracker; reset at live-view start, sample every 10 s |
| `ScaiApplication.kt` | Creates the tracker; adds the device health block to the export |
| `app/build.gradle.kts`, `RELEASE_NOTES.md` | Version 0.6.1-beta (9) and notes |

Test sources: `ToolKernelBenchmark.kt` (new), `Phase14PipelineEquivalenceTest.kt` (new),
`LongSessionSoakTest.kt` (new), `DeviceHealthTest.kt` (new), `MonitoringToolsBenchmark.kt`
(`phase14Report`, `SCAI_BENCH_REPEATS`).

## Signing

The release keystore and its password stay in this session's scratchpad and were never printed or
committed. It is still the only copy (user action D14 / K-10).

## Not verified

The APK was not installed on a phone in this phase (no device). Installation, start-up and every
hardware behaviour are **NOT VERIFIED**.
