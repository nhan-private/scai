# Phase 07 build report

## 1. Final build

Command (clean rerun of every task, signed release):

```
./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug --rerun-tasks
```

| Item | Result |
|---|---|
| Result | **BUILD SUCCESSFUL** in 10 m 49 s (105 tasks executed) |
| Toolchain | Kotlin 2.2.21, AGP 8.13.2, Gradle 8.14.3, JDK 21, minSdk 29, targetSdk 36 |
| Version | 0.5.2-beta (code 7), **not bumped** (decision waiting, handoff §5) |
| Debug APK | 64,314,417 bytes |
| Release APK | 3,443,856 bytes (Phase 06: 3,427,472; +16 KB) |
| Release SHA-256 | `c5b41da865a3470bdfbcad72e560461dd89ea00b5e47428317f7ca317c60955c` |
| Signing certificate SHA-256 | `e335aa96d65855f511fe352476772ff82799ff3c2d7fa5e684ea0479f03b76a7` (same as Phase 05/06, so it updates an installed build in place) |
| Unit tests | 358: 357 passed, 0 failed, 1 skipped (manual simulator tool, as before) |
| Lint | 0 errors, 50 warnings, 7 hints (same as Phase 06) |
| New dependencies | None |

Signing passwords were read from a local file into environment variables and never printed or committed.

An earlier full build (before the last `ControlSupport` refinement and its test) also passed: 357 tests, 0 failed, 1 skipped, lint 0 / 50 / 7.

## 2. Changed source files (Phase 07)

| File | Change |
|---|---|
| `core/sony/SonyPtpCamera.kt` | Busy retry, out-of-date marking, in-flight tracking, covered-event skip, lock-wait reporting, diagnostics line |
| `core/live/PtpPullScheduler.kt` | `onReply(lockWaitNs)`; lock-dominated intervals not learned |
| `core/camera/CameraSession.kt` | `CameraStatus.propertiesStale`, `propertiesReadAtMillis` |
| `core/camera/ControlSupport.kt` | New: feature classification and diagnostics table |
| `core/remoteapi/RemoteApiCamera.kt` | Out-of-date marking in the event loop |
| `domain/CameraControlsController.kt` | Step verification; "not confirmed" message |
| `core/connection/ConnectionManager.kt` | Support table in the diagnostics report |
| `ui/screens/ControlScreen.kt`, `ui/Vi.kt` | Out-of-date note (shown only in that state), Vietnamese text |
| Tests | `SimulatedSonyCamera` hooks; new `CameraControlEngineSimTest`, `CameraControlEngineTest`, `ControlDuringLiveViewSimTest`, `ControlSupportTest`; one new `PtpPullSchedulerTest` case |

No screen layout, navigation, theme or animation changed.

## 3. Live view regression check (Phase 06 engine benchmark) [SIM]

Same benchmark as Phase 06, run three times after the Phase 07 changes. Raw files are in `benchmarks/`: `engine-after-phase07.txt` and `-run3.txt` were taken inside the full build, with lint running in parallel; `-run2.txt` was a run on its own.

| Scenario | Phase 06 end (displayed fps) | Phase 07 (displayed fps) |
|---|---|---|
| L1 instant camera | 180.2 | 182.0 |
| L2 33 ms GetObject | 29.8 | 29.6 |
| L3 busy answers | 28.4 | 29.0 |
| L4 GeneralError answers | 28.6 | 29.0 |
| L5 66 ms camera | 14.8 | 14.8 |
| L6–L8 | 28.6–28.8 | 28.4–28.8 |
| L9 / L10 | 23.4 / 29.6 | 23.2 / 29.6 |
| L11 instant camera + all tools (CPU-bound stress) | 125.0 (drop 30 %) | 95.4 / 109.8 / 95.8 (drop 47 / 39 / 47 %) |

- **L1–L10:** within run-to-run variation.
- **L11:** varied from 29 % to 53 % drop across the Phase 06 runs (`docs/phase06/benchmarks/engine-*.txt`). The Phase 07 runs fall inside that range. Phase 07 did not change the decode, overlay or display path. This scenario serves 180 fps and is limited by this computer's 4 CPU cores.

**Control benchmark inside the full build** (`benchmarks/control-2-full-build.txt`, lint running in parallel) [SIM]:

| Case | fps during commands | Command p50 / max | Settings reads per command |
|---|---|---|---|
| C1 | 25.9 | 88 / 98 ms | 1.0 |
| C2 | 15.8 | 189 / 205 ms | 1.1 |
| C3 | 15.3 | 188 / 198 ms | 1.0 |

These figures are slightly lower than the run on its own in `control-1-final.txt` because the CPU was shared with lint. Every case applied 10/10 commands.

## 4. Not verified

- No APK was installed on a phone in this phase.
- No camera was connected.
- All runtime figures are simulator figures on a host JVM.
