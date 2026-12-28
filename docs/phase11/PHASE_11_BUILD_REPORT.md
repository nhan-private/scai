# Phase 11 build report

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

## 1. Final build

```
./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks
```

| Item | Result |
|---|---|
| Result | **BUILD SUCCESSFUL** in 15 m 18 s (105 tasks executed) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21, minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), **not bumped** |
| Debug APK | 64,855,089 bytes |
| Release APK | 3,607,696 bytes (Phase 10: 3,542,160; +64 KB) |
| Release SHA-256 | `a4a5e7ce219f21b9fb902b6e7777ac222b3687efaa5d7e8b370de2009edf9d2a` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as Phases 05–10; installs over the previous build) |
| Unit tests | 445: 444 passed, 0 failed, 1 skipped |
| Lint | 0 errors, 51 warnings, 7 hints (same as Phase 10; none from new Phase 11 files) |
| New dependencies / permissions | None |

- Signing passwords were read from a local file into environment variables, and were never printed or committed.
- **The APK was not installed on a phone and was not run with a camera.**

## 2. Changed source files

| File | Change |
|---|---|
| `core/camera/WorkflowSupport.kt` (new) | Photo/video mode split, cinema features and extras classification, diagnostics text |
| `domain/PresetController.kt` (new) | Preset model, plan, apply with verification, JSON store |
| `domain/CameraControlsController.kt` | `setVerifiedExclusive` (preset apply under the per-setting lock) |
| `settings/Settings.kt` | `InterfaceSettings.stripLayout`, persisted in "v4.ui" |
| `ui/components/CameraSettingsUi.kt` | `stripLayoutOf`, `ExposureStrip(layout = …)` |
| `ui/screens/MonitorScreen.kt` | Strip uses the saved layout |
| `ui/screens/WorkflowPanels.kt` (new) | Workflow card, colour card, preset / strip / support dialogs |
| `ui/screens/ControlScreen.kt` | Cards added to the Photo and Video tabs |
| `ui/screens/LutLibrary.kt` | `TextInput` made internal (reused) |
| `ui/Vi.kt` | Vietnamese strings and patterns |
| `ScaiApplication.kt` | `presets` in `AppGraph`; workflow and preset lines in diagnostics |
| Tests | `Phase11WorkflowTest` (new), `WorkflowUiTest` (new), `AppIntegrationTest` (extended) |

## 3. Live-view regression check

`benchmarks/engine-after-phase11.txt` against Phase 10 (simulator on the host JVM, not a camera):

| Scenario | Phase 10 displayed / p50 | Phase 11 displayed / p50 |
|---|---|---|
| L1 instant camera | 177.2/s · 3.0 ms | 173.4/s · 3.7 ms |
| L2 33 ms GetObject | 29.6/s · 3.5 ms | 29.4/s · 3.8 ms |
| L3 busy until next frame | 29.0/s · 3.2 ms | 28.8/s · 3.6 ms |
| L5 66 ms frames | 14.8/s · 3.5 ms | 14.6/s · 3.6 ms |
| L9 | 23.0/s · 3.6 ms | 23.0/s · 3.8 ms |
| L10 tools on | 29.6/s · 8.4 ms | 29.4/s · 9.4 ms |
| L11 instant + tools | 158.6/s · 9.3 ms | 141.4/s · 10.0 ms |

The differences are within the run-to-run variation recorded in Phases 06–10: L11 ranged 127–159/s, and L10 p50 ranged 8.4–9.4 ms.

Phase 11 adds no work to the live-view path:
- Presets and mode changes use the existing control path, one value at a time.
- The strip layout only filters the cells that are drawn.

## 4. Builds in this phase

There was one full build, and it passed. Targeted test runs were used before it. The Phase 10 final build (recorded in `docs/phase10`) was finished and committed before any Phase 11 code was committed.
