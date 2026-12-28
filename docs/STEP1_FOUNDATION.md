# STEP 1 — Architecture & Foundation: report

Date: 2026-11-30 · Base: `5826b40` (STEP 0 audit). Scope: architecture and foundation only.
No new camera features were added, and no camera behaviour was invented.

## What changed

| Area | Change | Files |
|---|---|---|
| Module structure | New `domain` layer of feature modules between UI and core. `AppViewModel` reduced to a facade with an **unchanged public API** (no screen changed). | `domain/*`, `ui/AppViewModel.kt`, `ScaiApplication.kt` |
| Camera state | `CameraStateStore`: one synchronized snapshot (link, session, capabilities, status, properties), `requireSession` / `requireCapability`. | `domain/CameraStateStore.kt` |
| Live view | `LiveViewController`: demand counting, source switching, retry; **pipeline now runs on `Dispatchers.Default`** (audit B2: decode + analysis ran on the main thread). | `domain/LiveViewController.kt` |
| Photo / video controls | `CameraControlsController`: settings changes with **camera read-back verification** (`NOT_APPLIED` error when the camera keeps another value); local refusal of values the camera does not offer; `photoProperties` / `videoProperties` via `PropId.domain`. | `domain/CameraControlsController.kt`, `core/camera/CameraSession.kt` |
| Remote shooting | `ShootingController`: shutter, self-timer, burst, record, half-press, touch AF, MF drive, zoom; each capability-checked; single-capture guard. | `domain/ShootingController.kt` |
| Media | `MediaController`: card listing per session, verified import, library refresh/delete. | `domain/MediaController.kt` |
| Monitoring | `MonitoringController`: LUT/signal/audio configuration, LUT import errors. | `domain/MonitoringController.kt` |
| Capability detection | `SonyCapabilityDetector` + `SonyVendorInfo` (0x9202 parser). Capabilities come from the camera's reports, with per-capability evidence. Replaces the hard-coded set (audit B11). | `core/sony/SonyCapabilityDetector.kt`, `SonyPtpCamera.kt` |
| Error handling | `ScaiError` / `ErrorCategory` / `ErrorMapper` / `ErrorReporter`. All controllers report through it; the UI shows `ScaiError.display`. | `core/error/ScaiError.kt` |
| Logging & debugging | `ScaiLog` (central, platform-independent, Logcat sink, diagnostics ring). `ProtocolTrace` + `TracingPtpTransport` on every PTP connection (USB and PTP/IP). The diagnostics report now includes USB interfaces, capabilities with evidence, status, the property table and the PTP trace. `android.util.Log` is no longer used outside the app class. | `core/log/*`, `ConnectionManager.kt` |
| State synchronization | `CameraStatus.recordingConfirmed`: true only when the camera reports its recording state (Remote API); PTP recording state is marked as inferred (audit B4, partial; see remaining issues). | `CameraSession.kt`, `SonyPtpCamera.kt`, `RemoteApiCamera.kt` |

## Bugs fixed in this step

| Audit # | Fix |
|---|---|
| **B1 (critical)** | Captures the camera did not keep (save destination "phone only", detected from the camera's own property) are **never discarded** by JPEG/RAW filters, Auto Transfer off, or optimized-preview mode. They are saved as originals, with a note on the record. |
| B2 | Live-view decode and analysis moved off the main thread. |
| B6 | An unplugged USB camera no longer starts a 6-attempt reconnect loop that overwrites the "unplugged" state. |
| B7 | Wi-Fi failures and reconnects are labelled PTP/IP or Remote API correctly. |
| B9 | `PtpFormat.Mp4` corrected to 0xB982 (it duplicated MPEG 0x300B). |
| B10 | Remote API event state is synchronized between the event loop and callers. |
| B11 | Capabilities are derived from camera reports instead of being hard-coded. |
| B12 | `TransferDatabase.onUpgrade` is now a stepwise migration that fails loudly on a missing step. |
| New | **Transfer state race:** concurrent `TransferManager.emit()` calls could publish a stale snapshot (e.g. a FAILED transfer shown as RECEIVING). Found by the test suite and fixed by serializing snapshot+publish. |
| New | **Android 10/11:** Wi-Fi monitoring used an API-31-only `NetworkCallback` constructor; on API 29–30 it failed silently, so Wi-Fi status/SSID/gateway (used for camera discovery) never updated. Now API-gated, with a `WifiManager` fallback for Wi-Fi details. |
| Build | `pluginManagement` now uses the same Maven Central mirror as dependency resolution (plugin resolution failed with HTTP 429). |

## Behaviour changes to be aware of

* **Burst, touch AF and MF drive are offered only if the camera reports the needed control.**
  On the simulator, which reports no drive-mode property and no AF-area/focus controls, these
  are now unavailable; the previous build showed them regardless. On the FX30 the result depends
  on what the body reports; the diagnostics report shows the evidence for each decision.
* A camera setting change that the camera silently ignores is now reported as an error instead
  of appearing to succeed.

## Test results

`./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug` → **BUILD SUCCESSFUL**

| Suite | Tests | Result |
|---|---|---|
| AnalysisTest | 11 | pass |
| ErrorMapperTest *(new)* | 6 | pass |
| LoggingTest *(new)* | 6 | pass |
| PtpParsingTest | 9 | pass |
| RemoteApiSimulationTest | 5 | pass |
| SonyCapabilityDetectorTest *(new)* | 6 | pass |
| SonyPtpCameraSimulationTest (+2: capabilities from reports, only-copy flag) | 9 | pass |
| TransferManagerTest (+4: only-copy kept despite filters / auto-transfer off / preview mode; filtered file with card copy still skipped) | 11 | pass |
| VerificationTest | 4 | pass |
| DomainModulesTest *(new, Robolectric)* | 10 | pass |
| UiScreenshotTest (boots the real app graph; all tabs, 3 form factors) | 3 | pass |
| **Total** | **80** (was 46) | **80 pass, 0 fail**; full suite run 5× after the race fix with no failures |

* Debug APK and R8-minified release APK (unsigned; no signing material in this environment)
  build successfully.
* Lint: 5 errors, none introduced by this step (was 6; the API-31 `NetworkCallback` error is fixed).

**Not tested (hardware-dependent):** everything that talks to a real camera, USB device,
Bluetooth radio or MediaStore on a physical phone. The new protocol trace exists so that the
first FX30 session produces actionable data.

## Remaining issues

| # | Issue | Planned |
|---|---|---|
| R1 | **No hardware verification of anything camera-related**, the FX30 included. | STEP 2 onward |
| R2 | PTP recording state is still inferred from the command, not read from the camera: the Sony recording-state property code is not confirmed for the FX30, and SCAI does not guess codes. It is now marked `recordingConfirmed = false`. | STEP 5 (from an FX30 trace) |
| R3 | MediaStore pending-item size check may fail on some devices (audit B3). | Device test, STEP 7 |
| R4 | MTP card re-enumeration every 3 s holding the PTP lock; files over 4 GB lack a 64-bit size check (audit B8). | STEP 7 |
| R5 | The SDIO ext-info request uses version 0xC8; Creators-generation bodies may expect 0x12C. Unverified. | STEP 2 (trace) **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| R6 | Lint: `ACCESS_FINE_LOCATION` without `ACCESS_COARSE_LOCATION` (Android 12 scanning), BLE `writeCharacteristic` return-code check, `StateFlow.value` read in composition (MonitorScreen), BOM character in `Lut.kt`. | STEP 2 / STEP 8 |
| R7 | Screens still reach some services directly through `vm.graph` (connection, library, transfers, settings). This is acceptable for now; it will be cleaned up with the UI redesign. | STEP 8 |
| R8 | BLE remote, UVC source and audio meter are not `CameraSession` backends (separate APIs). | STEP 2 / STEP 6 |
| R9 | No instrumented (on-device) tests; no CI configuration. | STEP 9 / 10 |
| R10 | The provided 0.4.0 APK was built from an uncommitted tree; future APKs must come from clean commits. | STEP 10 |
