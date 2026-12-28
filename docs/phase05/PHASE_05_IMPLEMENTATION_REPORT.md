# SCAI Phase 05: implementation report

Foundation implementation and core infrastructure. Baseline: [PHASE_05_BASELINE_REPORT](PHASE_05_BASELINE_REPORT.md). Architecture: [Phase 04](../architecture/SCAI_FINAL_SYSTEM_ARCHITECTURE.md).

**Hardware verification: NOT VERIFIED.** No Phase 05 code has run against a physical camera. Every camera-facing statement below is about SCAI's code, checked by unit tests or by SCAI's own simulators. None of it shows that a Sony body behaves this way.

## 1. Summary

| Module | Commit | What it adds | Tests |
|---|---|---|---|
| P5-1 Camera domain models | `7bc5eb2` | `CameraProfile` (identity, connection, protocol family, protocol level, link speed, controls, live view, media, lens), built only from what the session reports; structured `LinkSpeed` through every transport | +9 |
| P5-2 Compatibility registry and adapters | `93c944e` | Four verification states on every compatibility row; `CompatibilityRegistry` (explains and restricts, never grants); one `AdapterDescriptor` per protocol family; in-app overclaim removed | +15 |
| P5-3 Connection foundation | `79b2050` | Pure `AdapterSelector`; structured connection events; **fix: Remote API sessions are no longer "Connected" before the camera answers** | +8 |
| P5-4 Diagnostics | `6445bfb` | Retry-wait time and request/lock-wait percentiles in the live-view loop; `TelemetrySnapshot` export v2 (`key=value`, round-trip parser); `LimitingStageClassifier`; camera profile in the diagnostics report; error category on failure events | +15 |
| P5-5 Reports | this commit | Seven documents in `docs/phase05/` | – |

Result: 303 tests (256 → 303), 1 skipped by design, 0 failures. Lint unchanged (0 errors, 51 warnings, 7 hints). Debug and signed release build. Details: [build report](PHASE_05_BUILD_REPORT.md), [test results](PHASE_05_TEST_RESULTS.md).

No major architectural problem was found that required stopping. The Phase 04 module boundaries fit the code as it is.

## 2. Implemented components

### A. Core architecture
- **No new framework.** Manual DI (`AppGraph`) stays. New components are pure objects or small classes created where they are used:
  - `CompatibilityRegistry.Default`
  - `AdapterDescriptors`
  - `AdapterSelector`
  - `LimitingStageClassifier`
- **Module boundaries:**
  - `core/ptp` gains `LinkSpeed` and does not import `core/camera`.
  - `core/camera` holds the domain models.
  - `core/compat` holds registry knowledge.
  - `core/diag` holds telemetry.
  - `domain/CameraStateStore` exposes `profile`.
- **Logging:**
  - `ScaiLog.event(level, tag, event, message, fields)` adds structured events while keeping a readable message.
  - `LogEntry` now carries `event` and `fields`.
  - `toString()` appends `[event key=value …]` with quoting.
- **Error handling:** connection failure events include the `ErrorMapper` category.
- **Lifecycle:**
  - A Remote API session whose `start()` fails is now closed.
  - The PTP paths already did this.
- **Configuration:** feature flags were **not** added. Nothing in Phase 05 needs one, and an unused flag would look like functionality. Settings remain the configuration mechanism.

### B. Camera domain models (`core/camera/CameraProfile.kt`)
- **`Verification`:** FULL / PARTIAL / UNSUPPORTED / NOT_VERIFIED, as in compatibility architecture §3.
- **`ProtocolFamily`:** derived from `ConnectionKind`. There is one adapter per family and none per model.
- **`LiveViewCapabilities`:**
  - `reported` is true only when the session reports `LIVE_VIEW`. It is an inference until frames arrive.
  - The method is PTP pull, Remote API push, UVC or none.
  - Two flags say whether the camera's property table lists 0xD26A (quality) and 0xD221 (status).
  - `rateKnown` is always false: frame rate and size are never part of the profile.
- **`ControlCapabilities`:**
  - Writable and read-only `PropId` sets come from the camera's own writable/enabled flags.
  - Each action flag comes from a reported capability.
- **`MediaCapabilities`:** "postview only" is true only when originals are not available.
- **`LensInfo`:** has a source enum. It is always `null` today, because lens decoding is gated by decision D10.
- **`CameraProfiles.build(...)`:** a pure function. The model name never grants anything; this is tested with an FX30 identity that reports nothing.
- **`CameraSession`:**
  - gains `linkSpeed`, `protocolLevel` (SDIO level reported by the camera) and `liveViewCounters()`;
  - `PtpCardSession` gains `linkInfo`/`linkSpeed`;
  - `CameraStateStore.profile` publishes the profile.

### C. Connection foundation
- **`AdapterSelector`:**
  - The decisions are the same as before, now extracted into a pure function.
  - USB video interface → USB Streaming. Otherwise read DeviceInfo, then SonySdioConnect 0x9201 → Sony PTP, else card access.
  - Wi-Fi: a Remote API endpoint → Remote API, else PTP/IP.
- **Structured events:** `connection.connecting`, `connection.adapter`, `connection.connected`, `connection.failed`, `connection.lost`, `connection.reconnect_attempt`, `connection.reconnected`, `connection.reconnect_gave_up`.
- **Verified before connected:**
  - `connection.connected` is logged in `attach()`. That runs only after the adapter's `start()` completed its protocol exchange: the SDIO handshake and property table, storage IDs, or (new) `getAvailableApiList`.
  - BLE was checked: it reports ready only after the Sony remote GATT service is discovered.
- **Permissions, discovery, recovery and cleanup:**
  - The existing code was inspected and kept: USB permission flow, SSDP and host probing, the reconnect policy with backoff, the detach handler, `closeSessionLocked`.
  - There is no behaviour change apart from the fix in §4.

### D. Sony adapter foundation (`core/compat/AdapterDescriptor.kt`)
- **Five descriptors:**
  - `sony-ptp` (`SonyPtpCamera`)
  - `ptp-card` (`PtpCardSession`)
  - `remote-api` (`RemoteApiCamera`)
  - `uvc` (`ExternalVideoSource`)
  - `ble-remote` (`SonyBleRemote`)
- **Contents of each descriptor:**
  - connection kinds;
  - model scope by registry generation;
  - selection rule;
  - the commands the code **actually sends**;
  - live-view method;
  - unsupported functions;
  - error handling.
- **Command lists:**
  - Taken from the code: `grep` of `PtpOp` uses and `PtpSession` helpers per adapter, Remote API method names, and BLE codes.
  - `AdapterDescriptorTest` checks that every listed PTP code is a named constant in `PtpOp`, so no invented command can be listed.
  - The BLE codes are labelled community-documented [UNVERIFIED].
- **Separation:** shared logic stays in `PtpSession` and the transports; camera-specific logic stays in the adapters. No per-model subclass was added.

### E. Diagnostics
- **Behaviour-neutral measurement:**
  - `LiveViewMetrics.retryWait()` measures the time actually spent in the existing 60 ms / 250 ms back-off delays.
  - `RollingStats` gives request and lock-wait p50/p95 over the last 256 requests.
  - The loop's timing is unchanged.
- **`LiveViewCounters`:**
  - A snapshot of the request loop: requests, frames, non-JPEG and not-OK replies, exceptions.
  - Wait shares and transaction share.
  - Mean object size and frame size.
- **`TelemetrySnapshot`:**
  - Export v2 block (`--- scai telemetry v2 ---` … `--- end telemetry ---`).
  - Contains app version, phone model and API, camera model, firmware, connection, link, protocol level, loop counters, pipeline fps, drop ratio, decode/analysis ms, arrival-to-display latency, frame age, allocation counters, verdict, and `hardware_verified=no`.
  - `parse()` reads it back.
  - Appended to the existing diagnostics report together with the camera profile.
- **`LimitingStageClassifier`:**
  - Verdicts: INSUFFICIENT_DATA, DECODE_BOUND, DISPLAY_BOUND, RETRY_BOUND, LOCK_BOUND, CAMERA_BOUND, TRANSFER_BOUND, UNCLASSIFIED.
  - It is an **inference with estimated thresholds**, documented in the code. TRANSFER_BOUND explicitly means "camera or link, not separable from the phone".
- **FPS and latency:**
  - The existing presented/received fps, drop ratio and arrival-to-display latency are exported unchanged.
  - No fps value is simulated or projected.

## 3. Decisions taken in Phase 05

| Decision | Reason |
|---|---|
| Keep the registry as Kotlin data, wrapped by `CompatibilityRegistry`; the JSON asset is deferred | Same content, smaller change. The JSON migration has no benefit until hardware results exist. Documented deviation |
| `HardwareResult` is the only way a row can become FULL/PARTIAL; `HardwareResults.ALL` is empty | No hardware test has been run. The type enforces an outcome and an evidence file |
| No `VerifiedOverride` yet | Overrides need hardware exports. An empty override mechanism would be placeholder logic |
| No feature flags | No consumer in Phase 05 |
| WP1 scheduler and WP3 arbiter not started | They change live-view behaviour. Phase 05 is the foundation; starting them would silently expand the scope |
| The compatibility dialog shows "Not yet verified" (neutral colour) instead of "Fully supported" (green), with the documented level in the caption | Fixes the overclaim with the smallest UI change. Same components, layout and theme |

## 4. Bugs found and fixed

| ID | Severity | Bug | Root cause | Fix |
|---|---|---|---|---|
| P5-B1 | **High** | A Wi-Fi Remote API camera that never answered was attached and shown as **Connected**, with no capabilities | `RemoteApiCamera.start()` wrapped every call in `runCatching`, including `getAvailableApiList`, so `start()` could not fail | `start()` requires `getAvailableApiList` to succeed and return a list. Regression test `startFailsWhenTheCameraDoesNotAnswer` |
| P5-B2 | Medium | A Remote API session whose start failed was never closed (it might have left the camera in rec mode) | `ConnectionManager` did not close on failure for this adapter (the PTP adapters did) | Close on start failure, as on the PTP paths |
| P5-B3 | Medium | Compatibility screen overclaims: "~VGA–XGA" and "Fully supported" for untested features (P4-5, P4-6) | No verification state in the data model | Verification state on every row; text rewritten; tests forbid "VGA" and any FULL/PARTIAL without a hardware result |
| P5-B4 | Low | Compatibility intro still said "SCAI 0.4.0 has not yet been verified" | Stale text | Version-independent text (English and Vietnamese) |

No Critical bug was introduced or affected by Phase 05.

## 5. Changed files

**Main source.** 24 files, +924 / −29 lines.

New:
- `core/camera/CameraProfile.kt`
- `core/compat/AdapterDescriptor.kt`
- `core/compat/CompatibilityRegistry.kt`
- `core/connection/AdapterSelector.kt`
- `core/diag/RollingStats.kt`
- `core/diag/Telemetry.kt`
- `core/live/LiveViewCounters.kt`
- `core/ptp/LinkSpeed.kt`

Modified:
- `ScaiApplication.kt`: telemetry and profile in the report
- `core/camera/CameraSession.kt`
- `core/compat/CameraDatabase.kt`
- `core/connection/ConnectionManager.kt`
- `core/live/LiveViewMetrics.kt`
- `core/log/ProtocolTrace.kt`
- `core/log/ScaiLog.kt`
- `core/ptp/PtpIpTransport.kt`
- `core/ptp/PtpTransport.kt`
- `core/ptp/UsbPtpTransport.kt`
- `core/remoteapi/RemoteApiCamera.kt`
- `core/sony/PtpCardSession.kt`
- `core/sony/SonyPtpCamera.kt`
- `domain/CameraStateStore.kt`
- `ui/Vi.kt`: 3 new translations, 1 updated
- `ui/screens/ConnectScreen.kt`: status pill and caption in the model detail dialog only

**Tests.** 8 files, +453 lines.

New:
- `CameraProfileTest`
- `CompatibilityRegistryTest`
- `AdapterDescriptorTest`
- `AdapterSelectorTest`
- `StructuredLogTest`
- `TelemetryTest`
- `LiveViewTelemetrySimTest`

Extended: `RemoteApiSimulationTest`.

**Docs:** this folder.

## 6. UI preservation

- **The only UI change** is in the camera model detail dialog (Connect → Camera compatibility → a model):
  - The status pill text and colour now follow the verification state.
  - The caption now shows "Documented: <level>".
  - The intro sentence lost its version number.
- **Unchanged:** screens, navigation, theme, Liquid Glass surfaces and animations. The existing screenshot and UI tests pass.

## 7. Limitations and remaining work

See [known issues](PHASE_05_KNOWN_ISSUES.md) and [handoff](PHASE_05_NEXT_PHASE_HANDOFF.md). In short:
- Everything camera-facing is **NOT VERIFIED** on hardware.
- The classifier thresholds are estimates.
- Remote API and UVC report no request-loop counters.
- Lens data is never filled.
- The registry is not yet a JSON asset.
- WP1 and later work packages are not started.
