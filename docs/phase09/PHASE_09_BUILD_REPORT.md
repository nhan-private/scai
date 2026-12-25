# Phase 09 build report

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
| Result | **BUILD SUCCESSFUL** in 13 m 45 s (105 tasks executed) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21, minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), **not bumped** |
| Debug APK | 64,429,105 bytes |
| Release APK | 3,476,624 bytes (Phase 08: 3,460,240; +16 KB) |
| Release SHA-256 | `16b6808d1eb2b8ffa827558ae9d3a38a48a41a3257695bb06875cca6cf47ea50` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as Phases 05–08, so it updates an installed build in place) |
| Unit tests | 398: 397 passed, 0 failed, 1 skipped (manual simulator tool, as before) |
| Lint | 0 errors, 50 warnings, 7 hints (unchanged) |
| New dependencies / permissions | None |

- Signing passwords were read from a local file into environment variables, and were never printed or committed.
- The build took longer than in Phase 08 (11 m 24 s) because the new monitoring benchmark runs about 2 minutes.
- **The APK was not installed on a phone and was not run with a camera.**

## 2. Builds in this phase

There was one full build, and it passed. Before it, targeted test runs were used while developing. A first version of the toggle test failed: it counted the bitmaps re-allocated when pool sizes changed during toggling, which is expected behaviour and not a leak. The test was changed to assert zero allocation in steady state, and now passes.

## 3. Changed source files

| File | Change |
|---|---|
| `core/analysis/MonitorTools.kt` | Peaking noise filter (mask/draw); new `ClipWarningTool`, `SharpenTool`; two `MonitorTool` entries |
| `core/analysis/FrameAnalyzer.kt` | Overlay order zebra → warning → peaking; filtered peaking pass; `wantsOverlayLayer`, `activeTools` |
| `core/live/MonitorPipeline.kt` | Display sharpening stage (pooled, two bands); `processingWidthFor` direct pixel read; shared helper thread |
| `core/live/GuideGeometry.kt` | Uses `aspectRatio`, so the custom frame is included |
| `settings/Settings.kt` | New monitor fields (warning levels, noise filter, histogram channels, sharpening, guide colour, custom aspect), new aspect guides, JSON and clamping |
| `ui/screens/MonitorScreen.kt` | New controls in the existing tools panel; single-channel histogram; lock button and lock layer; guide colour |
| `ui/Vi.kt` | Vietnamese for the new strings |
| `ScaiApplication.kt` | Monitoring lines in the diagnostics report |
| Tests | New `MonitoringPhase09Test`, `MonitoringToolsBenchmark`; `MonitoringPerformanceTest` measures the noise filter on JPEG bars |

No camera communication, control, transfer or storage code changed. No screen layout, navigation, theme or animation changed.

## 4. Live view regression

See [benchmarks](PHASE_09_PERFORMANCE_BENCHMARKS.md) §5. L1–L10 are within variation; L11 (tools on) rose from 92.4 to 127.4 displayed fps [SIM].
