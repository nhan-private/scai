# Phase 05 test results

Command: `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug` (final run after P5-4, BUILD SUCCESSFUL).

**Hardware verification: NOT VERIFIED.** No test here touches a physical camera, USB host, Wi-Fi network or Bluetooth radio:
- "Simulator" tests run SCAI's real client code against SCAI's own simulated camera over localhost.
- They prove SCAI's code, not camera behaviour.
- Mocks and simulators live only under `app/src/test`.

## Totals

| | Baseline (`83152b0`) | Phase 05 final |
|---|---|---|
| Suites | 45 | 52 |
| Tests | 256 | 303 |
| Passed | 255 | 302 |
| Skipped (by design: `SimulatorServer`, a manual host simulator) | 1 | 1 |
| Failures / errors | 0 / 0 | 0 / 0 |

## Per module (run after each module)

| Step | Tests after | New | Result | Regression check |
|---|---|---|---|---|
| P5-1 domain models | 265 | 9 | all pass | all 256 earlier tests pass |
| P5-2 registry + adapters | 280 | 15 | all pass | all earlier tests pass |
| P5-3 connection | 288 | 8 | all pass | all earlier tests pass, including `RemoteApiSimulationTest`, `ConnectionPolicyTest`, `ConnectionStabilityTest`, `AppIntegrationTest` |
| P5-4 diagnostics | 303 | 15 | all pass | all earlier tests pass; live-view benchmarks unchanged (below) |

## New tests

| Suite | Tests | Kind | Covers |
|---|---|---|---|
| `core.camera.CameraProfileTest` | 9 | Unit | family/method mapping; nothing granted from the model name; writable vs read-only from camera flags; 0xD26A/0xD221 detection; protocol level 0 = not reported; `describe()` ends with "NOT VERIFIED"; `LinkSpeed` from USB packet size |
| `core.compat.CompatibilityRegistryTest` | 11 | Unit | T-CP-1 (every row has a state and a source); no FULL/PARTIAL without a hardware result; unsupported rows are UNSUPPORTED; no "VGA" text; a hardware result raises only its own model/feature and only for a documented connection; `HardwareResult` requires an outcome and evidence; evidence files exist; statement for a profile |
| `core.compat.AdapterDescriptorTest` | 4 | Unit | one adapter per connection kind; live-view method consistent; **every listed PTP code is a named `PtpOp` constant** (no invented commands); every adapter documents limits/errors/selection and its class exists |
| `core.connection.AdapterSelectorTest` | 4 | Unit | USB video → Streaming; 0x9201 → Sony PTP else card; Wi-Fi Remote API vs PTP/IP; descriptor per kind |
| `core.log.StructuredLogTest` | 3 | Unit | event name/fields/message; quoting; DEBUG events reach sinks only |
| `core.diag.TelemetryTest` | 14 | Unit | T-DG-1 (one case per verdict, plus min-data guard); T-DG-2 (export round trip); T-DG-3 (required fields incl. model, firmware, connection, link, phone, API, app version); `na` for missing loop; `RollingStats` percentiles; `LiveViewMetrics.counters()` |
| `core.sony.LiveViewTelemetrySimTest` | 1 | Simulator | real `SonyPtpCamera` loop against a simulated camera answering early requests with 0x2002: retry wait measured (≥ 200 ms per not-OK), verdict RETRY_BOUND, link = WIFI |
| `core.remoteapi.RemoteApiSimulationTest.startFailsWhenTheCameraDoesNotAnswer` | 1 | Integration (localhost, no server) | P5-B1 regression: `start()` throws, no capabilities |

## Benchmarks (re-run, simulator, Robolectric JVM)

`LiveViewBottleneckBenchmark` E7 after Phase 05 is identical to the Phase 04 record:

| Scenario | Phase 04 | Phase 05 |
|---|---|---|
| New frame every 33 ms, Busy | 16.3 fps | 16.3 fps |
| New frame every 33 ms, 0x2002 | 4.0 fps | 4.0 fps |
| 66 ms, Busy | 8.2 fps | 8.2 fps |
| 66 ms, 0x2002 | 4.0 fps | 4.0 fps |

So the new retry-wait and percentile measurements did not change loop timing.
- These are simulator numbers for SCAI's retry code.
- They are not camera frame rates.
- The output is in `app/build/reports/scai-liveview-bottleneck.txt` (build output, not committed).

## Static analysis and dependencies

- **Lint:** 0 errors, 51 warnings, 7 hints. Identical counts to baseline; no warning points at a new file.
- **Kotlin compiler warnings:** only pre-existing ones (`allNetworks` deprecation in `ConnectionManager`; `createAndroidComposeRule` deprecation in two UI tests).
- **Dependencies:** none added or changed (`app/build.gradle.kts` untouched).

## Not run / not possible here

| Test | Why |
|---|---|
| H1–H15 hardware tests | No camera or phone attached to this environment. All NOT VERIFIED |
| Emulator install (L4) | Not repeated in Phase 05; the APK builds and is signed (see build report) |
| T-CP-4 screenshot of the compatibility dialog | No screenshot test exists for that dialog. The rule is enforced in code (`when (f.verification)`) and the data is covered by `CompatibilityRegistryTest`. Listed in known issues |
