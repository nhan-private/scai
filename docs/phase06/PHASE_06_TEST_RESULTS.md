# Phase 06 test results

## 1. Totals

| Run | Suites | Tests | Skipped | Failures | Errors |
|---|---|---|---|---|---|
| Phase 05 final (`63fc099`) | 52 | 303 | 1 | 0 | 0 |
| After P6-1 | 55 | 318 | 1 | 0 | 0 |
| After P6-2 | 55 | 320 | 1 | 0 | 0 |
| Phase 06 first report (full build incl. P6-3/P6-4, `a4e4667`) | 58 | 333 | 1 | 0 | 0 |
| **Phase 06 after P6-5** (full build, `--rerun-tasks`) | **58** | **338** | **1** | **0** | **0** |

**Command** (test counts include the skipped test):
```
./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug
```

**The skipped test** is `SimulatorServer.serve`. It is a manual tool that runs the simulator as a server; it is skipped by design, as in Phase 05.

**Test types:**
- JVM unit tests.
- Robolectric tests with native graphics: real `BitmapFactory` JPEG decoding and real Compose rendering for UI screenshots.
- Integration tests that run SCAI's real PTP stack against `SimulatedSonyCamera` over a loopback socket.

**No test talks to a real camera.** Simulator tests prove SCAI's behaviour against scripted camera behaviour, not the behaviour of any Sony body.

## 2. New and changed tests in Phase 06

| Test | Type | What it proves | Result |
|---|---|---|---|
| `PtpPullSchedulerTest` (9) | Unit | Reply classes, fingerprint, period learning, waits, idle probing, hard back-off | Pass |
| `LiveViewSchedulingSimTest.nonBusyErrorNoLongerCapsAtFourFps` | Simulator | **T-LV-1:** 30 fps camera answering early requests with 0x2002 → ≥ 27 fps (was 4.0) | Pass |
| `…busyAnd66msCamerasReachNinetyPercentOfTheirRate` | Simulator | **T-LV-2** | Pass |
| `…duplicatesAndEmptyRepliesArePaced` | Simulator | **T-LV-3:** ≤ 210 req/s without fps loss | Pass |
| `…staticPictureKeepsBeingShown` | Simulator | Keep-alive ≥ 2/s for a static scene | Pass |
| `…propertyEventStormNoLongerStarvesLiveView` | Simulator | **T-LV-4:** 100 ms reads + event every 100 ms → ≥ 18 fps; reads still 1–4/s | Pass |
| `…userActionRefreshIsNotDelayed` | Simulator | Half-press refreshes properties within 250 ms during live view | Pass |
| `FrameBufferPoolTest` (5) | Unit | Reuse, idempotent release (no double ownership), growth, never blocks, write-after-release fails | Pass |
| `LiveViewHandoffTest.everyFrameIsReleasedExactlyOnceDecodedOrDropped` | Robolectric | 300 frames as fast as possible: each released exactly once; decoded + dropped = received | Pass |
| `…sourceFailureIsRethrownAndBuffersReleased` | Robolectric | Stream failure reaches the caller; no frame leaked | Pass |
| `…scopesRunOffTheFrameThreadAndArriveWithLaterFrames` | Robolectric | Overlays made with the frame; scopes from the worker; runs + skips account for every frame | Pass |
| `…scopesSwitchedOffAreNotShownStale` | Robolectric | No stale scopes after switching them off | Pass |
| `…frameSizeChangesMidStream` | Robolectric | **T-LV-7:** 640×424 → 1024×680 without corrupt frames | Pass |
| `LiveViewMemorySimTest` | Simulator + Robolectric | **T-LV-6:** no receive buffer or bitmap allocated after warm-up (118 frames: 2 arrays, 117 reuses, 3 bitmaps) | Pass |
| `MonitoringPerformanceTest.analysisDoesNotAllocatePerFrame` | Robolectric | **T-LV-6 (analysis):** all tools ≤ 16 KB per frame (measured 0.1 KB; was ≈ 2,393 KB) | Pass |
| `LiveViewPipelineTest.recoveredStreamsStartAFreshRetryBudget` | Robolectric | **T-LV-9:** 7 interruptions, each after a healthy run, never reach FAILED | Pass |
| `TelemetryTest.waitingForTheCameraIsCameraBoundNotRetryBound` | Unit | Classifier: waits within one frame period are CAMERA_BOUND | Pass |
| `LiveViewTelemetrySimTest` (updated) | Simulator | End-to-end export: retry wait, frame period, verdict CAMERA_BOUND | Pass |
| `LiveViewEngineBenchmark` | Benchmark | L1–L11 report (see benchmarks); asserts only that it runs | Pass |
| `UsbPtpTransportTest.responseMergedIntoDataTransferIsNotLost` (P6-5) | Unit (scripted USB pipes) | **P6-B8:** a device that sends no zero-length packet: the RESPONSE merged into the data transfer is read, for six payload sizes incl. packet-aligned ones; no timeout wait; the next transaction still works. Fails on the pre-P6-5 code ("USB read timed out or failed") | Pass |
| `UsbPtpTransportTest.endlessEmptyTransfersFailInsteadOfSpinning` (P6-5) | Unit | **P6-B9:** endless zero-length reads in a data phase end with "stalled". Hangs on the pre-P6-5 code | Pass |
| `MonitoringPerformanceTest.overlayPassOnTwoBands` (P6-5) | Robolectric | Two-band overlay and false-colour output identical to one band, pixel for pixel; prints both timings | Pass |
| `RemoteApiSimulationTest.liveViewReusesBuffersAndReportsCounters` (P6-5) | Simulator | Remote API stream: 5 frames, ≤ 3 receive arrays, counters filled, summary label, `pushed` flag | Pass |
| `TelemetryTest.pushedStreamWaitingForPacketsIsCameraPaced` (P6-5) | Unit | Pushed stream waiting for packets → CAMERA_BOUND, reason text, `loop.pushed_stream` field | Pass |

**Simulator change behind several updated tests:** `liveUniqueFrames` was added to the existing simulator setups. Real frames differ (sensor noise). Byte-identical frames would now correctly be treated as duplicates.

## 3. Regression checks

| Area | Evidence |
|---|---|
| Camera control (settings, capture, recording, transfer) | All existing protocol/simulation suites pass unchanged: `SonyPtpCameraSimulationTest`, `PhotoSettingsProtocolTest`, `VideoProtocolTest`, `RemoteShootingProtocolTest`, `TransferManagerTest`, `ControlsConcurrencyTest`, `AppIntegrationTest` and others |
| Remote API | `RemoteApiSimulationTest` (7, one new) pass |
| Live view controller lifecycle | `LiveViewPipelineTest` (10): delivery, newest-wins, stall, recovery, failure + retry, session loss, unsupported camera, release with two holders |
| Monitoring tool accuracy | `MonitoringAccuracyTest` (17) and `AnalysisTest` (11) pass; vectorscope output unchanged after the allocation fix |
| UI | Screenshot and UI tests pass (`UiScreenshotTest`, `MonitorWithCameraTest`, `ScopesRenderTest`, `PhotoControlsUiTest`, `VideoControlsUiTest`, `MotionTest`, `LifecycleAndStateSyncTest`). No layout or visual change was made |
| Static analysis | Lint: 0 errors, 50 warnings, 7 hints (Phase 05: 0 / 51 / 7) |

**Memory and lifecycle:**
- Pooled buffers are released exactly once, including on failure and cancellation.
- Bitmap and receive-buffer counts stay flat in steady state.
- The scope worker ends with its stream.
- Releasing the last holder stops the stream and clears the image (existing test).
- A phone heap profile (LeakCanary / Studio profiler) was **not** run: **NOT VERIFIED**.

## 4. Hardware tests

| Test | Status |
|---|---|
| H1 USB connect, H2 link speed, H3 live view (FX30) | **NOT VERIFIED**: no hardware. Procedure: [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md) |
| H13 other bodies | **NOT VERIFIED** |
| H14 Monitor+ comparison | **NOT VERIFIED** |
| On-phone performance, thermal, memory | **NOT VERIFIED** |
