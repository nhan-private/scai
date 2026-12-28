# SCAI correction plan: FX30 and Android USB-C first (for approval)

Date: 2026-12-01. Based on the [validation report](VALIDATION_REPORT.md). **Nothing here is
implemented. No phase starts without your approval.** Each phase is small, ships on its own, and
has acceptance criteria that can be checked.

## 1. Critical architectural findings

| # | Finding | Severity | Why it matters |
|---|---|---|---|
| F1 | **SCAI cannot measure its own live view** (per-frame timings/sizes/counters are not recorded or exported) | **Critical for diagnosis** | The reported FX30 slowness cannot be explained or fixed with evidence until this exists |
| F2 | **One lock for everything** (live view, 0.7 s property polls, capture drain polling the full property table every 120–250 ms, buttons) | **High** | Live view is starved whenever anything else talks to the camera |
| F3 | **Live-view busy loop** when the camera returns data without a JPEG | **High (defect)** | Hammers the camera and the phone's CPU; can look like "slow live view" |
| F4 | **Fixed handshake version** (0xC8) regardless of camera generation | **High (unverified risk)** | FX30 is called a "PTP 3" camera by the community; Sony warns "PTP 2" commands may become unusable from 2027 **Since 0.8.0 SCAI asks for 3.00 first and falls back to 2.00; see [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md). NOT VERIFIED on hardware.** |
| F5 | **No Android-capable Sony SDK** | **Structural** | Authenticated Wi-Fi (SSH) and Sony's per-model command tables are only in gated desktop toolkits |
| F6 | Camera-state preconditions Sony documents are **not all detected/explained** (phone connected, playback, no card + save destination, USB Streaming active, port/link speed) | **Medium** | Users get generic failures for documented, fixable reasons |
| F8 | **Live-view loop has no pacing** (found by Phase 1 instrumentation: ≈13,500 requests/s against an instantly answering camera) | **High (potential battery/CPU defect)** | Depends on whether the FX30 blocks per frame; the Phase 1 report shows it |
| F7 | Model table and docs make **unsourced claims** (per-model connections, "~VGA–XGA" live view, Access Authen. default) | **Medium** | Misleading users is a correctness problem |

## 2. Required SDK/API integrations

| Integration | Status | Action |
|---|---|---|
| Sony Camera Remote SDK | **Not usable on Android** (desktop OS only; "Android" absent from the page) | Do **not** integrate. Ask Sony for an Android build (you, via the application page) |
| Sony Camera Remote Command (PTP reference) | **Corporate customers only** | Ask Sony whether personal/non-commercial access is possible. If granted, it replaces libgphoto2 as the opcode source |
| Android USB host (A1), Wi-Fi peer-to-peer (A2), BLE (A3/A4), MediaStore (A5), foreground services (A7/A8) | Already used | Keep; add `UsbRequest`-based reads only if measurements (Phase 1) show the host side is a bottleneck |
| Android Companion Device Manager (A4) | Not used | Optional, for Bluetooth pairing without location permission (Phase 9) |

## 3. Components: preserve / refactor / replace

**Preserve (working, verified on Android or by tests):** transfer pipeline (`TransferManager`,
`MediaWriter`, verification, recovery); UI and design system; monitoring tools and analysis;
lifecycle handling (live view stops in the background); `UsbPtpTransport` framing and resync
(standard PTP/USB); `PtpIpTransport` framing (standard CIPA DC-005); capability detection from the
camera's own reports; legacy Remote API client (old bodies); error mapping and reporting.

**Refactor:** `SonyPtpCamera` (split into handshake / properties / live view / capture
responsibilities; remove lock contention); `PtpSession` (allow prioritised access for live view);
`ConnectionPolicy` (Sony-documented preconditions and wording); diagnostics
(`ProtocolTrace`, `diagnosticsReport`); `SonyBleRemote` (verification-driven).

**Replace:** the static per-model claims in `CameraDatabase` (with Sony-listed + observed data);
the fixed handshake constant (with camera-reported, trace-validated sequences); unsourced
statements in docs.

## 4. Implementation phases

### Phase 0: FX30 evidence capture (no code)
* **Scope:** collect the data every later phase depends on.
* **Steps (you, with the current 0.5.0-beta):**
  1. Camera: MENU → Setup → Setup Option → **Version**; note body and lens firmware (V21).
  2. Camera: disconnect any smartphone/Creators' App (V4); USB Connection Mode = **Remote Shooting**.
  3. Connect phone ↔ camera **USB-C to USB-C, no adapter/hub** (V20). Note phone model, Android version and cable.
  4. Open SCAI and connect. Within 1 minute: Connect → Info → Diagnostics → **Export**.
  5. Watch live view for 30 s; note the fps in the info bar.
  6. Repeat the export with USB Connection Mode = USB Streaming, and (optionally) Wi-Fi with Access Authen. Off.
* **Deliverable:** 2–3 diagnostics exports + notes.
* **Acceptance:** the export contains the handshake (DeviceInfo, SDIO version, property count) and the first live-view transaction.
* **Risk:** if the connection fails before DeviceInfo, the log still shows the failing step.

### Phase 1: Diagnostics and live-view instrumentation (read-only) — **DONE in 0.5.1-beta**
* **Scope:** make SCAI measure itself. **No behaviour change.**
* **Files:** `core/log/ProtocolTrace.kt` (rolling per-operation statistics: count, min/mean/p95 duration, bytes, error codes, even for summarised operations), `core/connection/ConnectionManager.kt` (`diagnosticsReport()` gains *Live view*, *USB link* and *Probe* sections), `core/sony/SonyPtpCamera.kt` (record frame bytes, JPEG dimensions, non-JPEG replies, busy replies), `core/live/MonitorPipeline.kt` + `domain/LiveViewController.kt` (export `PipelineCounters`), `core/ptp/UsbPtpTransport.kt` (expose endpoint max packet size → "USB 2.0 high speed (512 B)" / "SuperSpeed (1024 B)"), `ui/screens/ConnectScreen.kt` (show the same values in the Info section; no layout redesign).
* **Approach:** statistics are added in the trace decorator and pipeline; the report prints them. Optional: write the trace to a file in app storage.
* **Dependencies:** none.
* **Tests/acceptance:** unit tests for the statistics; the simulator integration test asserts that the report contains fps, frame size, p95 GetObject time, pipeline counters, USB packet size; existing 247 tests still pass; no UI layout change beyond added text rows.
* **Risk:** very low.

### Phase 2: Live-view defects that are certain without hardware data
* **Scope:** fix F3 (busy loop), F8 (pace requests to the camera's frame rate / the display), and the worst of F2 that needs no camera data.
* **Status update (Phase 1 done):** F8 was found by the instrumentation; see [PHASE1_DIAGNOSTICS.md](PHASE1_DIAGNOSTICS.md).
* **Files:** `core/sony/SonyPtpCamera.kt`.
* **Approach:** (a) a frame without a JPEG counts as a failure and backs off like other failures; after N, report "the camera is not sending live view" (Sony's live-view status 0xD221 is read and *displayed* in diagnostics, not trusted for logic until Phase 0 shows its values); (b) the capture drain checks the in-memory object count without re-downloading the full table every 120–250 ms where the camera's ObjectAdded events suffice, and otherwise at a slower interval (keep the current behaviour as a fallback).
* **Dependencies:** Phase 1 (to measure the effect).
* **Tests/acceptance:** simulator test: a camera returning non-JPEG data does not cause more than a bounded number of requests per second; the capture tests (bracket, burst, WB bracket, backoff) still pass; integration test still passes; measured live-view request rate with the simulator during capture does not drop to near zero.
* **Risk:** low–medium (capture path); guarded by the STEP 7 tests.

### Phase 3: Sony-documented preconditions and messages
* **Scope:** F6.
* **Files:** `core/connection/ConnectionPolicy.kt`, `core/sony/SonyPtpCamera.kt` (map failures to causes), `core/compat` texts, `ui/Vi.kt` (translations).
* **Approach:** use Sony's wording for: smartphone connected blocks PC control (V4); playback blocks remote shooting (V15); no card with Dest.+Camera/Camera Only blocks release (V15); USB Streaming disables network and Bluetooth (V11); Bluetooth Rmt Ctrl disables power saving and only one remote (V16); pairing needed for Wi-Fi with Access Authen. Off via an access point (V8); Access Authen. is SSH with username/password/fingerprint (V6); USB 2.0 link detected (Phase 1 data) → "use the USB-C port with a USB 3.2 cable, no adapter" (V14, V20).
* **Dependencies:** Phase 1 (link speed).
* **Tests/acceptance:** `ConnectionPolicyTest` cases for each cause; every message cites the camera menu path; no message claims an unverified behaviour.
* **Risk:** low.

### Phase 4: Handshake generation awareness (FX30)
* **Scope:** F4.
* **Files:** `core/sony/SonyPtpCamera.kt` (handshake), new `core/sony/SonyHandshake.kt` (pure, testable), tests with **recorded FX30 traces**.
* **Approach:** derive the sequence from what the camera reports (DeviceInfo vendor extension, SDIO version); keep the current sequence as the known-good fallback for cameras that accept it; never guess undocumented opcodes.
* **Dependencies:** **Phase 0 trace from an FX30** (and ideally Sony's Command Reference).
* **Tests/acceptance:** replay tests from the FX30 trace pass; the simulator suite still passes; **hardware: FX30 connects in Remote Shooting mode, reports a non-empty property table and capabilities.**
* **Risk:** medium; blocked without evidence.

### Phase 5: Live-view transport refactor
* **Scope:** F2.
* **Files:** `core/ptp/PtpSession.kt` (prioritised access: live view vs housekeeping), `core/sony/SonyPtpCamera.kt` (event-driven property refresh, poll only as fallback), possibly `UsbPtpTransport.kt` (`UsbRequest` reads if Phase 1 shows host-side cost).
* **Approach:** guided by Phase 1 numbers: remove avoidable waits, keep one outstanding PTP transaction (PTP is serial), refresh properties on camera events.
* **Dependencies:** Phases 1, 2 and 0 data.
* **Tests/acceptance:** simulator benchmark: frames/s with concurrent property changes and capture ≥ a target set from Phase 1 data; **hardware: FX30 fps measured before/after (Phase 1 report) shows improvement; no regressions in capture/transfer.**
* **Risk:** medium.

### Phase 6: Live-view quality setting (if available)
* **Scope:** G4.
* **Files:** `SonyProps.kt`, `PhotoControls.kt` (if exposed as a setting).
* **Approach:** only if Phase 0/1 shows 0xD26A is writable with understandable values; otherwise leave it as a raw code.
* **Acceptance:** hardware-measured change in frame size.
* **Risk:** low; may be dropped.

### Phase 7: Evidence-based model table and docs
* **Scope:** F7.
* **Files:** `core/compat/CameraDatabase.kt`, `docs/COMPATIBILITY.md`, `docs/CONNECTIVITY.md`, `docs/KNOWN_LIMITATIONS.md`, `docs/MONITORING.md`.
* **Approach:** each row says where it comes from (Sony list, FX30 Help Guide, observed by SCAI) and "unknown" otherwise; remove "~VGA–XGA" and the Access Authen. default claim.
* **Tests/acceptance:** unit test that every model row has a source tag; docs review.
* **Risk:** low.

### Phase 8: Guided "HDMI→UVC picture + Wi-Fi control" mode
* **Scope:** Sony's own documented combination (V19).
* **Files:** `ui/screens/MonitorScreen.kt` source picker texts (no redesign), `domain/LiveViewController.kt`, `core/uvc/ExternalVideoSource.kt`.
* **Dependencies:** a UVC-capable phone and an HDMI capture device; Wi-Fi control (Access Authen. Off) or a second control route.
* **Acceptance:** hardware: video from the capture device and settings/shutter over Wi-Fi at the same time on the FX30.
* **Risk:** medium (device-dependent).

### Phase 9: Bluetooth verification
* **Scope:** G9.
* **Files:** `core/ble/SonyBleRemote.kt`.
* **Approach:** log advertisement bytes and replies on the FX30; correct the filter/codes only from that evidence; consider Companion Device Manager.
* **Acceptance:** hardware: half-press, shutter, record start/stop on the FX30 with the documented one-remote limit (V16) respected.
* **Risk:** low–medium; stays "experimental" until passed.

### Phase 10: Lens information (display only)
* **Scope:** G12.
* **Approach:** call `GetLensInformation` (0x9223) only after Phase 0/1 shows the FX30 supports it and its reply is understood with Sony and third-party lenses; display only.
* **Acceptance:** hardware with at least one Sony and one third-party lens.
* **Risk:** low; may be dropped.

### Phase 11: Authenticated Wi-Fi (gate, not a commitment)
* **Scope:** F5 / V6.
* **Prerequisite:** Sony documentation for third parties, or legal review. Not started otherwise.

## 5. Priority order

| Order | Phase | Blocked by |
|---|---|---|
| 1 | Phase 0 (evidence) | You + FX30 |
| 2 | Phase 1 (instrumentation) | Approval only |
| 3 | Phase 2 (certain live-view defects) | Phase 1 |
| 4 | Phase 3 (documented preconditions) | Phase 1 |
| 5 | Phase 4 (handshake) | Phase 0 trace |
| 6 | Phase 5 (live-view refactor) | Phases 0–2 data |
| 7 | Phase 7 (model table/docs) | none (can run in parallel) |
| 8 | Phases 6, 8, 9, 10 | Hardware |
| — | Phase 11 | Sony / legal |

## 6. Hardware tests required for verification

| Test | Camera setup | Pass criterion |
|---|---|---|
| H1 USB connect | FX30, Remote Shooting, USB-C↔USB-C, no adapter, no phone paired | Connected; property table non-empty; capabilities listed |
| H2 Link speed | as H1 | Report shows SuperSpeed (1024 B packets); if 512 B, retest another cable/port |
| H3 Live view | as H1 | fps and frame size recorded; no busy-loop; stable 5 min |
| H4 Capture | as H1, Dest.+Camera | RAW+JPEG saved to Pictures/SCAI; sizes match the card copy |
| H5 Settings | as H1 | ISO, shutter, aperture, WB, focus mode change and read back |
| H6 Record | as H1 | REC start/stop confirmed by camera |
| H7 Preconditions | phone paired / playback / no card / USB Streaming | Each shows Sony's documented reason |
| H8 Reconnect | unplug/replug; camera off/on | Reconnects; transfers resume |
| H9 Wi-Fi | Access Authen. Off, pairing done | Connects; documents that On is unsupported |
| H10 USB Streaming | USB Streaming | Video shown; app explains control is unavailable |
| H11 Bluetooth | Bluetooth Rmt Ctrl On | Shutter/record work or are reported as unsupported |
| H12 Lenses | Sony + third-party lens | Controls offered only when the camera reports them |

## 7. Dependencies and Android compatibility requirements

* minSdk 29 / targetSdk 36 unchanged. USB host (`android.hardware.usb.host`, optional feature),
  per-device permission, foreground service type `connectedDevice` (prerequisite met by
  `CHANGE_WIFI_STATE` or the USB permission request), MediaStore `IS_PENDING` with size read from
  the file (Android 10 behaviour observed in STEP 10).
* **No new library dependencies** are needed for Phases 1–10. An SSH library would only be
  considered under Phase 11.
* Phone requirements to communicate to users: USB-C host support with **USB 3.x** for best speed
  (V14/V20), a direct USB-C cable, UVC support only for Phase 8.
