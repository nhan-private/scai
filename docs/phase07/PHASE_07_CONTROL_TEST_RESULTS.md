# Phase 07 control test results

Labels:
- **[SIM]** SCAI's real code against the scripted `SimulatedSonyCamera` (real PTP framing over an in-memory link), host JVM.
- **[TEST]** logic test with a fake session.
- **[HW]** physical camera. **There are no [HW] results in Phase 07.**

No simulator or fake-session result is used to claim compatibility with a real camera.

## 1. Totals (final full build)

See [build report](PHASE_07_BUILD_REPORT.md) for the run.

| | Phase 06 end | Phase 07 end |
|---|---|---|
| Tests | 338 | 358 |
| Passed | 337 | 357 |
| Failed | 0 | 0 |
| Skipped | 1 (manual simulator tool) | 1 (same) |

## 2. New tests

| Test | Kind | Checks | Result |
|---|---|---|---|
| `CameraControlEngineSimTest.busyCameraIsRetriedAFewTimesThenTheChangeApplies` | [SIM] | Camera answers `DeviceBusy` twice; the change is sent 3 times and applied; counter shows 2 retries | Pass |
| `…retriesAreBoundedWhenTheCameraStaysBusy` | [SIM] | Always busy: 4 attempts, error after < 2 s, error carries `DeviceBusy` | Pass |
| `…changeMadeOnTheCameraBodyShowsUpWhileLiveViewRuns` | [SIM] | Body-side change (camera event) seen in SCAI during live view (≈ 0.2 s in the simulator) | Pass |
| `…ownChangeIsReadOnceEvenWhenTheCameraAnnouncesIt` | [SIM] | SCAI's own change + camera event → one settings read; a later foreign event is still read | Pass |
| `…failedSettingsReadMarksValuesAsOutOfDateUntilTheNextGoodRead` | [SIM] | Failed read sets `propertiesStale`; next good read clears it | Pass |
| `…linkLostWhileSendingACommandFailsTheCommandAndEndsTheSession` | [SIM] | Link drops during a set: command fails (no success shown), session reports Disconnected | Pass |
| `CameraControlEngineTest.ignoredChangeWithReadableSettingsSaysTheCameraKeptItsValue` | [TEST] | Camera ignores a change → "kept" message, value unchanged | Pass |
| `…unreadableSettingsMakeTheChangeUnconfirmedNotFailedOrApplied` | [TEST] | Reads failing → "could not be read back… not confirmed" | Pass |
| `…relativeStepIsVerifiedLikeAbsoluteChanges` | [TEST] | Step-only property: success only after the value changes | Pass |
| `ControlSupportTest` (9 tests) | [TEST] | FULL / PARTIAL / UNSUPPORTED rules; raw-code values → PARTIAL; no-command features always UNSUPPORTED; nothing marked hardware-verified | Pass |
| `PtpPullSchedulerTest.lockWaitsDoNotStretchTheLearnedPeriod` | [TEST] | Frame intervals stretched by waiting for the lock are not learned as camera period | Pass |
| `ControlDuringLiveViewSimTest.settingsChangeWhileLiveViewRuns` | [SIM] | Measurement below; asserts 10/10 applied and burst fps > 10 with instant reads | Pass |

## 3. Brief §6 special checks

| Check | Test(s) | Result | Hardware |
|---|---|---|---|
| Control while live view runs | `ControlDuringLiveViewSimTest`, `LiveViewSchedulingSimTest` | Pass [SIM] | NOT VERIFIED |
| Change made on the camera body | `changeMadeOnTheCameraBody…`, existing property-refresh tests | Pass [SIM] | NOT VERIFIED |
| Disconnection while sending | `linkLostWhileSendingACommand…`, `ConnectionStabilityTest` | Pass [SIM] | NOT VERIFIED |
| Many consecutive commands | `ControlDuringLiveViewSimTest` (10 awaited), `ControlsConcurrencyTest` (latest-wins coalescing) | Pass [SIM/TEST] | NOT VERIFIED |
| Photo / Video switch | `VideoProtocolTest`, `PhotoSettingsProtocolTest` (existing) | Pass [SIM] | NOT VERIFIED |
| Recovery after reconnect | `ConnectionStabilityTest`, `LiveViewPipelineTest` (existing) | Pass [SIM] | NOT VERIFIED |

## 4. Commands during live view (measurement) [SIM]

10 consecutive ISO changes, each awaited until the camera reports it. Camera makes a new live-view frame every 33 ms. Raw output: [baseline](benchmarks/control-0-baseline.txt), [final](benchmarks/control-1-final.txt).

| Case | fps idle (before → after) | fps during commands | Command p50 / max (ms) | Settings reads per command |
|---|---|---|---|---|
| C1 instant reads | 28.5 → 28.0 | 29.6 → 28.8 | 83 / 92 → 83 / 86 | 1.0 → 1.0 |
| C2 100 ms reads | 21.0 → 27.5 | 11.4 → 17.0 | 184 / 192 → 182 / 185 | 1.1 → 1.1 |
| C3 C2 + camera event | 18.5 → 27.5 | 9.8 → 16.6 | 186 / 236 → 183 / 284 | 1.7 → 1.1 |

The 100 ms read time is an assumption, not a measured FX30 value. Command latency is mostly the deliberate 80 ms settle wait plus the read-back.

## 5. Regression suites (existing, all passing)

`PhotoSettingsProtocolTest`, `VideoProtocolTest`, `SonyPtpCameraSimulationTest`, `ControlsConcurrencyTest`, `LiveViewSchedulingSimTest`, `LiveViewPipelineTest`, `ConnectionStabilityTest`, Remote API tests, UI/Robolectric screen tests. The Phase 06 live-view engine benchmark was rerun; see the [build report](PHASE_07_BUILD_REPORT.md) §3.

## 6. Hardware

| Camera | Firmware | Connection | Result |
|---|---|---|---|
| Sony FX30 | – | – | **NOT VERIFIED** (no hardware attached) |
| Any other body | – | – | **NOT VERIFIED** |

Procedure: [handoff §2](PHASE_07_NEXT_PHASE_HANDOFF.md).
