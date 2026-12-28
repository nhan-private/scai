# SCAI testing strategy

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Current record: [package 07](../research/MASTER_RESEARCH_PACKAGE/07_TEST_RESULTS_AND_VERIFICATION.md). Current suite: **256 tests: 255 pass, 1 skipped by design, 0 fail** (0.5.2 + benchmarks); lint 0 errors.

## 1. Principles

1. **A simulator result proves SCAI's code, never camera behaviour.** Our simulators are written from the same understanding as the client. Camera-facing features stay "Not yet verified" until a hardware test passes ([compat §3](SCAI_CAMERA_COMPATIBILITY_ARCHITECTURE.md#3-support-states-four-used-everywhere)).
2. **Every acceptance criterion is a number or a boolean** measured by a test or an export. No "feels smoother".
3. No test is deleted or weakened to make a change pass. No mock is presented as a real camera.
4. Every WP runs `./gradlew --no-daemon assembleDebug assembleRelease testDebugUnitTest lintDebug`.

## 2. Test levels

| Level | Tooling | Scope | Status |
|---|---|---|---|
| L1 Unit | JUnit, coroutines-test | Parsers, classifiers, scheduler maths, value tables, analysis algorithms, registry schema | Exists; extend |
| L2 Simulator integration | Real `PtpIpTransport`/`PtpSession`/adapters against `SimulatedSonyCamera` / Remote API simulator | Protocol flows, timing, concurrency | Exists |
| L2+ **Scripted-fault simulator (WP0)** | Extends `SimulatedSonyCamera` hooks (`liveFrameDelayMs`, `propertyDelayMs`, `liveNewFrameEveryMs`, `liveNotReadyCode`, `liveNotReadyCount` exist [CODE test]) with scripts: per-request reply codes, duplicate frames, no-JPEG replies, event storms, mid-transfer disconnects, variable frame sizes | Reproduce every hypothesis R1–R6 that can be simulated | New |
| L3 Robolectric | Storage (no real MediaProvider!), UI screenshots (Roborazzi), lifecycle | UI, settings, DB | Exists |
| L4 Emulator | Android 10 x86_64 + host simulator over Wi-Fi PTP/IP | Install, launch, MediaStore, background | Done once (STEP 10); repeat per release |
| L5 Physical phone, no camera | User's phone | Performance of the pipeline with recorded frames (replay source), GPU effects, UVC capability | **Never done**; needed |
| L6 Physical phone + camera | User's FX30 (+ other bodies) | H1–H12, live-view exports, Monitor+ benchmark | **Never done**; required for any "verified" claim |

**Replay source [REC]:** a debug-only `FrameSource` that plays back frames captured in a diagnostics export (or test JPEGs) at a set rate. It measures phone-side decode/present/analysis capacity (L5) without a camera, separating R6 from camera causes.

## 3. Metrics captured by every live-view test

`FRAME_NEW`/s, presented fps, requests/s, per-class reply counts, retry-wait share, LIVE lane wait share, mailbox drops, decode p50/p95, analysis fps, allocations after warm-up, corrupt frames, main-thread decodes, limiting-stage verdict. These are the same fields as the export ([LV §10](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#10-performance-measurement-system-m17)).

## 4. Live-view acceptance criteria (measurable)

Simulator criteria are **gates for the code**. Thresholds are design targets [REC]. The simulator runs on the host JVM.

| ID | Scenario (scripted simulator) | Pass criterion | WP |
|---|---|---|---|
| T-LV-1 | New frame every 33 ms; early requests answered with a **non-Busy error** (0x2002) | Presented fps ≥ 27 (≥ 90 % of 30); today 4.0 [TEST-SIM E7] | WP1 |
| T-LV-2 | Same with `DeviceBusy`; and with 66 ms frames | ≥ 90 % of the camera rate in each case (today 16.3 / 8.2 [TEST-SIM]) | WP1 |
| T-LV-3 | Instant camera returning duplicates / no-JPEG replies | Requests/s ≤ 200; CPU-time per second of the loop thread ≤ 10 % of the E2 spin baseline; no fps loss vs the camera's new-frame rate | WP1 |
| T-LV-4 | 30 fps camera + 0x9209 taking 100 ms, polled per the current policy | Presented fps ≥ 90 % of the no-poll rate (today 25.5/29.3 = 87 %; with 250 ms reads 74 % [TEST-SIM E4]) | WP3/WP4 |
| T-LV-5 | Burst capture during live view (drain active) | No capture lost or reordered (existing tests) **and** live view resumes within 1 camera frame period after the last download | WP4 |
| T-LV-6 | 10 min live view, 1024×680 frames, tools off/default/all | Allocation counters flat after 2 s warm-up; corrupt frames = 0; main-thread decodes = 0 | WP5 |
| T-LV-7 | Frame sizes alternating 640↔1920 px | No corrupt frame; pool grows ≤ 3 buffers; bitmaps re-used when the size repeats | WP5 |
| T-LV-8 | All tools on, decode capacity > camera rate | Presented fps ≥ 95 % of the tools-off rate (analysis may run slower; its fps is reported) | WP5 |
| T-LV-9 | Disconnect during live view; reconnect | STALLED → RECOVERING → LIVE without app restart; a stale frame is never labelled live | WP6 |
| T-LV-10 | Remote API push at 25 fps, Wi-Fi-like 2 MB/s throttle | Classifier reports LINK-BOUND; the size-fallback lever is applied if the simulated body accepts it | WP6/WP14 |

**Hardware live-view criteria (L6, per body/connection):**
- Presented fps ≥ 90 % of the body's `FRAME_NEW` rate.
- Retry-wait share ≤ 5 %.
- LIVE lane wait ≤ 5 %.
- Stable for 5 minutes (H3).

No absolute fps is a pass criterion until a body's rate is known ([LV §9](SCAI_LIVE_VIEW_TECHNICAL_DESIGN.md#9-performance-targets-and-what-is-not-promised)).

## 5. Other module criteria

| ID | Criterion | WP |
|---|---|---|
| T-DG-1 | Classifier unit tests: synthetic counter sets map to the expected verdict (one per verdict) | WP2 |
| T-DG-2 | The export v2 `key=value` block parses back into the snapshot (round trip) | WP2 |
| T-DG-3 | The export contains model, firmware, connection, link speed, phone model, Android version, app version, profile parameters | WP2 |
| T-AR-1 | Arbiter never runs two transactions concurrently (property test with random submissions) | WP3 |
| T-AR-2 | A USER item waits ≤ 1 LIVE transaction when LIVE is saturated | WP3 |
| T-AR-3 | A HOUSEKEEPING item runs by its deadline under LIVE saturation (no starvation) | WP3 |
| T-CP-1 | Registry schema: every entry/feature has a state and a source; FULL requires an existing evidence file | WP7 |
| T-CP-2 | Fixture replay: recorded DeviceInfo/vendor/property bytes → expected capability set (per verified body) | WP7 |
| T-CP-3 | Overrides can only remove capabilities/operations | WP7 |
| T-CP-4 | The UI never renders "Not yet verified" as ✔ (screenshot/semantics test) | WP7 |
| T-ER-1 | Each precondition (phone paired, playback, no card + save destination, USB Streaming, USB 2 link, auth rejected) yields its specific message | WP8 |
| T-ER-2 | Reconnect policy unit tests (attempts, backoff, user-disconnect) unchanged or intentionally updated | WP8 |
| T-GP-1 | GPU vs CPU effects: per-pixel difference ≤ 2 levels (8-bit) on reference images (LUT, false colour, zebra); peaking mask IoU ≥ 0.95 | WP10 |
| T-GP-2 | API 29–32 uses the CPU path; no crash when `RuntimeShader` is unavailable | WP10 |
| T-MS-1 | "Phone only" + insufficient free space → capture blocked or redirected with a message; nothing lost | WP12 |
| T-MS-2 | SAF `.part` files older than the session are removed at start | WP12 |
| T-MS-3 | Object size 0xFFFFFFFF (≥ 4 GB) → progress/verification use the streamed byte count; verification passes on a ≥ 4 GB simulated stream | WP12 |
| T-MS-4 | Verification failure → no "saved" event, file removed, DB state failed (existing tests kept) | WP12 |

## 6. Hardware test plan (L6)

From [CORRECTION_PLAN §6](../research/CORRECTION_PLAN.md), extended with live-view metrics. All results are recorded as exports in `docs/evidence/`.

| ID | Setup | Pass criteria |
|---|---|---|
| H1 USB connect | FX30, USB Connection Mode = Remote Shooting, direct USB-C cable, no phone paired | Connected; property table non-empty; capabilities listed with evidence; firmware recorded |
| H2 Link speed | as H1 | SuperSpeed (1024 B) reported; with 512 B retest another cable/port |
| H3 Live view | as H1, 5 min, tools off then default | Export v2: `FRAME_NEW`/s, presented fps, reply classes, verdict; criteria in §4; no busy loop |
| H4 Capture | as H1; Dest.+Camera; JPEG, RAW+JPEG, HEIF | Files saved to `Pictures/SCAI`; size and hash equal to the card copy (checked on a computer) |
| H5 Settings | as H1 | ISO, shutter, aperture, EC, WB, focus mode set and read back |
| H6 Record | as H1 | REC start/stop confirmed by the camera; 0xD21D values recorded |
| H7 Preconditions | phone paired / playback / no card / USB Streaming | Each shows Sony's documented reason |
| H8 Reconnect | unplug/replug; camera off/on | Reconnects; pending transfers resume or fail visibly |
| H9 Wi-Fi | Access Authen. Off + pairing; then On | Off: connects + H3 over Wi-Fi; On: clear "unsupported" message |
| H10 USB Streaming | USB Streaming mode | Video via UVC if the phone supports Camera2 EXTERNAL; "no control" explained |
| H11 Bluetooth | Bluetooth Rmt Ctrl On | Shutter/REC work or are reported unsupported |
| H12 Lenses | ≥ 1 Sony + ≥ 1 third-party lens (if available) | Controls offered only when reported; lens data in the export |
| H13 Other bodies | Each other affected model, H1/H3/H4 subset | Per-body profile and verdict |
| H14 Monitor+ benchmark | Same phone/camera/cable/scene; 240 fps recording of the screen with a ms clock | Table: unique fps, jitter, glass-to-glass latency, freezes > 500 ms, for both apps |
| H15 Phone capability | Diagnostics screen | Camera2 EXTERNAL present?, USB link speed, Android version, model |

## 7. Regression contract

- All existing suites stay green in every WP: `PtpParsingTest`, `SonyPtpCameraSimulationTest`, `RemoteApiSimulationTest`, `TransferManagerTest`, `VerificationTest`, `AnalysisTest`, `UiScreenshotTest`, `MotionTest`, the domain tests (`BurstOrderingTest`, `ControlsConcurrencyTest`, `LiveViewHealthTest`, `LiveViewPipelineTest`, `PhotoControlsTest`, `VideoControllerTest`), `AppIntegrationTest` and the UI tests.
- The benchmarks `LiveViewBottleneckBenchmark` and `LiveViewPathsBenchmark` are re-run per live-view WP and their outputs committed for comparison.
