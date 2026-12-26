# 06 · Existing codebase audit

Detail:
- [AUDIT_STEP0](../../AUDIT_STEP0.md), [AUDIT_0.3.0](../../AUDIT_0.3.0.md), [STEP1_FOUNDATION](../../STEP1_FOUNDATION.md), [ARCHITECTURE](../../ARCHITECTURE.md)
- Per-step bug tables in [CONNECTIVITY](../../CONNECTIVITY.md) … [INTEGRATION](../../INTEGRATION.md)
- [GAP_ANALYSIS](../SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md), [VALIDATION §4](../VALIDATION_REPORT.md), [CORRECTION_PLAN §1, §3](../CORRECTION_PLAN.md), [liveview engine §1](../../liveview/ANDROID_LIVE_VIEW_ENGINE_DESIGN.md)

All statements here come from reading the code: **VERIFIED** at commit `9a7512f` (0.5.2-beta plus docs) unless tagged otherwise.

## 1. Stack and build

| Item | Value |
|---|---|
| Language/UI | Kotlin 2.2.21, Jetpack Compose (BOM 2026.06.00) |
| Build | AGP 8.13.2, Gradle 8.14.3. Release uses R8 |
| SDK | minSdk 29, targetSdk 36 |
| IDs | `app.scai` (debug `app.scai.debug`). 0.5.2-beta = versionCode 7 |
| Tests | JUnit + Robolectric 4.16 + Roborazzi screenshots |
| Signing | Release keystore kept **outside the repo**, supplied via `SCAI_STORE_FILE`, `SCAI_KEY_ALIAS`, `SCAI_STORE_PASSWORD`, `SCAI_KEY_PASSWORD`. Cert SHA-256 `e335aa96…76a7` (0.5.x). 0.3.0 and 0.4.0 used other keys that are unavailable, so in-place update from them is impossible |
| Native code | None (only AndroidX `libandroidx.graphics.path.so`) |

## 2. Architecture

- **Layers:** `ui → domain → core`. Manual DI through `AppGraph`, created in `ScaiApplication`.
- **`CameraSession` abstraction** with three implementations:
  - `SonyPtpCamera`: PC Remote over USB PTP / PTP/IP
  - `PtpCardSession`: MTP card
  - `RemoteApiCamera`: legacy Wi-Fi JSON-RPC
- **Outside the abstraction:** `ExternalVideoSource` (UVC via Camera2), `SonyBleRemote`, `UsbAudioMeter`, and zoom (audit: abstraction leaks).
- **Transports:** `UsbPtpTransport` (blocking `bulkTransfer`, 512 KB `IN_CHUNK`, handles the unknown 0xFFFFFFFF length) and `PtpIpTransport` (TCP 15740). `PtpSession.exclusive` is one `Mutex` serialising **every** transaction.
- **Live view:** `LiveViewController` (health states, recovery), then `MonitorPipeline` (decode, 3-bitmap ring, serial analysis), then Compose Canvas.
- **Media:** `TransferManager` + `MediaWriter` (MediaStore `IS_PENDING` / SAF / private) + SQLite, with verification (SHA-256, size, head/tail).
- **Capabilities:** `SonyCapabilityDetector` (from the property table). Model table: `CameraDatabase`, which is hand-written and unverified (G10).
- **Movie state:** `MovieStateTracker` learns 0xD21D values per body and confirms within 3 s.
- **Diagnostics (Phase 1):** `ProtocolTrace`/`OpStats`, `LiveViewMetrics`, `linkInfo`, export.

## 3. Bug history (Critical/High in full; Medium/Low summarised)

| ID | Sev. | Bug | Status |
|---|---|---|---|
| B1 | C | Captures silently lost with the "phone only" filter | Fixed STEP 1 |
| B2 | H | JPEG decode on the main thread | Fixed STEP 1 |
| B3 | H | MediaStore pending item reports SIZE = 0 → every Gallery save rejected (Android 10) | Fixed STEP 10 (found on the emulator; Critical then) |
| B4 | H | Optimistic recording state | Fixed STEP 5 (`MovieStateTracker`) |
| B5 | H | 0.4.0 APK built from an uncommitted tree | Process issue. Later APKs built from commits |
| B6–B12 | M | USB detach race; Wi-Fi labels; MTP re-enumeration (B8); Mp4 code 0xB982; Remote API state sync; hard-coded capabilities; empty `onUpgrade` | All fixed **except B8: partly**. With auto-import on, `watchLoop` still lists **all handles every 3 s** under the PTP lock (ObjectInfo only for new handles). With it off, a heartbeat only (`PtpCardSession.kt:89-116`) |
| STEP 1 | H | Transfer-state race; API 29–30 `NetworkCallback` bug | Fixed |
| STEP 6 | C | Exposure-meter `String.format` crash | Fixed |
| STEP 7 | C | Capture lost when the destination failed | Fixed |
| STEP 7 | H | Burst release ordering; `captureInProgress` stuck | Fixed |
| STEP 8 | M | No exposure/WB/focus or shutter on the monitor; 10+ blur passes per frame | Fixed |
| STEP 9 | H | Live view kept decoding in the background | Fixed |
| 0.5.2 | M | `Motion.plain()` ignored Reduce Motion (23 call sites) | Fixed |

**Open Critical/High bugs in code: none known.** The defects found by research below are rated and still **unfixed** (no code changes were approved).

## 4. Defects and gaps found by research (unfixed; awaiting approval)

| ID | Severity (as rated) | Finding | Location |
|---|---|---|---|
| E7/R1 | High (likely 4 fps cause) | Fixed retry: 60 ms on Busy, **250 ms on any other non-OK reply** | `SonyPtpCamera.kt:571` |
| F3/G3c | High (defect) | Non-JPEG reply → immediate retry, no delay, no failure count (busy loop) | `SonyPtpCamera.liveView()` |
| F8 | High (CPU/battery) | Unpaced loop (≈13,500 req/s against an instant simulator) | same |
| F2/G3/G3b | High | One lock for live view, 700 ms 0x9209 polls, the 120–250 ms capture drain (the full table each time) and buttons | `PtpSession.exclusive`, `pendingObjects()` |
| G13 | Structural | No Sony SDK/Command integration: no Android SDK (S1), Command is corporate-only (S2) | – |
| G14 | Medium | UVC exists only as a separate source. The documented pro pattern (HDMI→UVC + Wi-Fi/USB control, S5) is not guided | `ExternalVideoSource` |
| F4/G1/G8/K1 | High (unverified risk) | SDIO host version fixed at 0xC8 (200). PTP 2 may stop working from 2027 | `SonyPtpCamera.kt:118` **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| K2 | High for affected bodies | Settings use 0x9205, which stalls the a6300 (C6) | `SonyPtpCamera` |
| G4 | Medium | 0xD221 / 0xD26A shown only as raw codes; readiness never checked | `SonyProps.kt` |
| G5 | Low | Synchronous 512 KB `bulkTransfer` | `UsbPtpTransport` |
| G2/F5 | Structural | No Access Authen. (SSH) on PTP/IP | `PtpIpTransport` |
| F6/G7 | Medium | Sony preconditions not all detected (phone paired, playback, no card, USB Streaming active, link speed) | Connection flow |
| F7/G10/G11 | Medium | Unsourced model table and "✔" cells; "~VGA–XGA" text | `CameraDatabase`, docs |
| G9 | Unverified | BLE filter and command codes community-sourced | `SonyBleRemote.kt` |
| G12 | – | No lens identity (0x9223 unused) | – |
| G15 | Low | After reinstall, earlier Gallery files cannot be listed (no `READ_EXTERNAL_STORAGE`) | Library |
| G16 | – | Process bound to the camera Wi-Fi (no internet): by design | `ConnectionManager` |
| G17 | Fixed by Phase 1 | Trace summarised repeats; no live-view metrics | Phase 1 |
| — | Low | `ByteArraySink` extra frame copies | `ByteArraySink` |
| — | UNVERIFIED | Objects ≥ 4 GB: transport handles unknown length, but `compressedSize` (u32) feeds progress and expected size. ≥ 4 GB verification not re-checked since STEP 0 | `SonyPtpCamera.kt:470-474`, `PtpCardSession.kt:124` |
| — | Contradiction | Comment "Sony PTP live view typically ≥10 fps" vs the user-observed ~4 fps | `LiveViewController.kt:69` |

## 5. Duplication and structural issues (STEP 0, still present unless noted)

- BLE, UVC and zoom bypass `CameraSession`.
- `pendingObjects` repeats a full property fetch.
- A single large `AppViewModel`.
- A runtime i18n map instead of Android resources (Vietnamese translations partial).
- Shared pixel buffers between tools (addressed by the 3-bitmap ring for display).

## 6. Components to preserve (CORRECTION_PLAN §3, liveview engine §5)

Preserve:
- Transports and PTP parsing
- `MovieStateTracker`, `SonyCapabilityDetector`
- The transfer/verification/storage stack
- Analysis algorithms
- The UI design
- Phase 1 diagnostics
- The 256 tests

Planned refactors were proposed below `CameraSession` only. None has been approved.
