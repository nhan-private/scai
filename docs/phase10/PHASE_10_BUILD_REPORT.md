# Phase 10 build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

## 1. Final build

Command (clean rerun of every task, signed release):

```
./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks
```

| Item | Result |
|---|---|
| Result | **BUILD SUCCESSFUL** in 15 m 37 s |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21, minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), **not bumped** |
| Debug APK | 64,609,329 bytes |
| Release APK | 3,542,160 bytes (Phase 09: 3,476,624; +64 KB) |
| Release SHA-256 | `8f1f35334fb2c4dc8d781f3791e9b7758af10b72f0692ce31ca33dcdad1d0362` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as Phases 05–09, so it updates an installed build in place) |
| Unit tests | 427: 426 passed, 0 failed, 1 skipped (manual simulator tool, as before) |
| Lint | 0 errors, 51 warnings, 7 hints |
| New dependencies / permissions | None |

- Lint has one more warning than Phase 09: `UseKtx` in `LutLibrary.kt` (suggests the KTX `Bitmap.scale` helper). It is a style hint, not a defect.
- Lint ran last and analysed the source tree as it stood then. By that time the first Phase 11 files were in the working tree (not committed with Phase 10). The warning list contains nothing from those files; the Phase 11 build reruns lint on its own.
- Signing passwords were read from a local file into environment variables, and were never printed or committed.
- **The APK was not installed on a phone and was not run with a camera.**

## 2. Builds in this phase

| Build | Result |
|---|---|
| First full build | Failed: 426 tests, 1 failed (`TranslationFormatTest`, a caption read as a format specifier; see test results §3) |
| Final full build | Passed (above) |

Targeted test runs were used in between.

## 3. Live-view engine regression check

`scai-liveview-engine.txt` from this build (copied to `benchmarks/engine-after-phase10.txt`) against Phase 09 (`docs/phase09/benchmarks/engine-after-phase09.txt`). Simulator on the host JVM, not a camera.

| Scenario | Phase 09 displayed / p50 | Phase 10 displayed / p50 |
|---|---|---|
| L1 instant camera | 167.7/s · 3.7 ms | 177.2/s · 3.0 ms |
| L2 33 ms GetObject | 29.4/s · 3.5 ms | 29.6/s · 3.5 ms |
| L3 busy until next frame | 28.8/s · 3.2 ms | 29.0/s · 3.2 ms |
| L5 66 ms frames | 14.6/s · 3.3 ms | 14.8/s · 3.5 ms |
| L9 | 23.0/s · 3.3 ms | 23.0/s · 3.6 ms |
| L10 tools on | 29.6/s · 8.9 ms | 29.6/s · 8.4 ms |
| L11 instant + tools | 127.4/s · 10.7 ms | 158.6/s · 9.3 ms |

There is no regression. The differences are within the run-to-run variation seen in earlier phases. The L11 gain is not attributed to Phase 10: L11 varies a lot between runs.
