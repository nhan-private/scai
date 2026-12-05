# 03 · Live-view performance research

Detail:
- [LIVE_VIEW_FPS_DIAGNOSIS](../LIVE_VIEW_FPS_DIAGNOSIS.md) and [LIVE_VIEW_MULTI_MODEL_INVESTIGATION](../LIVE_VIEW_MULTI_MODEL_INVESTIGATION.md)
- `docs/liveview/*` (2026-12-05): [comparison](../../liveview/SCAI_LIVE_VIEW_TECHNOLOGY_COMPARISON.md), [engine design](../../liveview/ANDROID_LIVE_VIEW_ENGINE_DESIGN.md), [proposal](../../liveview/SCAI_LIVE_VIEW_ARCHITECTURE_PROPOSAL.md), [targets](../../liveview/LIVE_VIEW_PERFORMANCE_TARGETS.md), [roadmap](../../liveview/IMPLEMENTATION_ROADMAP.md), [risks](../../liveview/TECHNICAL_RISKS_AND_UNVERIFIED_ASSUMPTIONS.md)
- Raw outputs: [M1](../LIVE_VIEW_BENCHMARK_OUTPUT.txt), [M2](../LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt)
- Earlier design: [LIVE_VIEW](../../LIVE_VIEW.md), [PHASE1_DIAGNOSTICS](../PHASE1_DIAGNOSTICS.md)

**All measurements here ran on the host JVM** against a simulated camera, using SCAI's real code. **None ran on a camera or a phone.** The ~4 fps is the user's report.

## 1. Problem statement

| Item | Tag |
|---|---|
| FX30 live view in SCAI ≈ 4 fps; several other models are also low | OBSERVED (user report; no export received) |
| No FX30 diagnostics export / trace exists in the repo; root cause **not confirmed** | VERIFIED |
| Phase 1 (0.5.1) added per-op stats, `LiveViewMetrics` (requests, fps, lock wait, non-JPEG, not-OK codes) and USB link speed (1024 B packet = USB 3, 512 B = USB 2) so an export can decide | VERIFIED |

## 2. Pipeline (VERIFIED, code)

Every Sony PTP model takes the same path: `SonyPtpCamera.liveView()` loop → `PtpSession.exclusive` (one mutex shared with 700 ms 0x9209 polls, the capture drain and buttons) → GetObject 0xFFFFC002 → `UsbPtpTransport` (blocking `bulkTransfer`, 512 KB chunk) or `PtpIpTransport` → `JpegLocator` → `MonitorPipeline` (BitmapFactory decode + 3-bitmap ring + serial analysis; histogram on by default) → Compose draw.
- **Remote API:** `LiveviewStreamParser` (HTTP push).
- **UVC:** `ExternalVideoSource` (Camera2).

## 3. Measurements (OBSERVED on host/simulator; M1/M2)

| ID | Experiment | Result |
|---|---|---|
| E2 | Overhead of SCAI's own loop | ~0.2–0.7 ms per request. An unpaced loop makes ~5,215 req/s (Phase 1 measured ≈13,500 req/s: F8) |
| E3 | Camera answers in 10/33/66/100/150/**250** ms | 93.7/29.5/15.0/10.0/6.7/**4.0** fps → **fps = 1 / camera time per frame** |
| E4/E5 | 0x9209 read of 40/100/250/500 ms with a 700 ms poll | 28.0/25.5/21.8/17.2 fps (of 29.3). With a 120 ms drain poll: 22.7/16.8. **−5 to −40 %** |
| **E7** | New frame every 33 ms; early request → DeviceBusy | **16.3 fps** (60 ms fixed retry) |
| **E7** | Same, early request → **any other error** (e.g. 0x2002) | **exactly 4.0 fps whatever the camera speed** (250 ms fixed retry, `SonyPtpCamera.kt:571`) |
| F3/G3c | Reply without a JPEG | Immediate retry, no delay, no failure count (busy loop) |
| M2 pipeline | Decode + default histogram: 640×424 / **1024×680** / 1920×1080 | 393 / **137** / 82 fps. Tools off 868/402/128; all tools 116/57/50 |
| M2 tools | Per tool at 960×640 ([MONITORING](../../MONITORING.md)) | luma 0.25, histogram 0.80, RGB histogram 1.27, waveform 0.71, parade 4.30, vectorscope 1.77, false colour 0.34, zebra 0.40, peaking 2.20; all tools 7.44 ms |
| M2 USB | `UsbPtpTransport` overhead | 0.14 ms/frame |
| Link model (INFERRED, assumed rates) | 1024×680 (119 KB) frames | USB2 35 MB/s → 243 fps; Wi-Fi 5 MB/s → 40 fps; 2 MB/s → 17 fps. **USB is not limiting; Wi-Fi could be** |
| M2 Remote API | Parser | No limit found |
| F9 | Earlier simulator numbers | Artefact (Nagle ~40 ms, ≈22 fps cap). Corrected |

## 4. Root-cause assessment (ranked; none confirmed on hardware)

| # | Hypothesis | Evidence | Tag |
|---|---|---|---|
| R1 | Camera answers "not ready"/error to early requests and the **fixed 250 ms retry** (60 ms on Busy) caps the rate | E7 reproduces exactly 4.0 fps | UNVERIFIED (mechanism VERIFIED in code) |
| R2 | Sony bodies expect **GetObjectInfo before GetObject** (Imaging Edge does it per frame) | C6 | UNVERIFIED |
| R3 | Live view starts before the camera is ready: 0xD221 is not checked, whereas Imaging Edge polls 0x9209 ten times first | C6 + code | UNVERIFIED |
| R4 | Lock contention with polls and the drain | E4/E5 | Mechanism VERIFIED; size on hardware unknown |
| R5 | Camera's own frame period is long (~85–100 ms) | C6, C10 | OBSERVED (third party); explains ~10 fps, **not** 4 |
| R6 | Phone decode/analysis | M2 | INFERRED unlikely alone; the phone is a common factor if all models were tested on one phone |

- **Universal to all PTP models:** fixed retries, one lock, an unpaced loop, serial analysis.
- **Camera-specific:** frame production time, the reply to early requests, size/quality options, SDIO level.

## 5. Third-party reference points (OBSERVED unless tagged)

| ID | Source | Finding |
|---|---|---|
| C6 | https://github.com/Indukto/sony-liveview-usb | a6300 USB: 1024×680 JPEG, 105–132 KB, 10–15 fps, Imaging Edge ~10 fps, floor ~85–90 ms, USB transfers 2–8 ms. Imaging Edge sends GetObjectInfo + GetObject per frame after readiness polls. **0x9205 stalls the a6300's bulk OUT** |
| C6 | same | Claims Monitor+ uses an undocumented "SDIO monitoring push stream" (H.264/MJPEG, 30 fps, maybe AES), inferred from binary strings: **UNVERIFIED** |
| C7 | https://github.com/otonielpv/SonyLiveMonitor | a6000 Remote API Wi-Fi ~25 fps, ~5 ms frame age |
| C9 | Monitor+ store listings (pages unreachable) | Third party (HON IN UN), "not affiliated with Sony", Android+iOS; a6700 + S24 Ultra review: preview "occasionally freezes": **UNVERIFIED** (snippet) |
| C10 | https://sourceforge.net/p/gphoto/support-requests/153 | A7S via libgphoto2 ≈ 10 Hz: UNVERIFIED (snippet) |

**Monitor+'s internals are not known.** Compare it only with the black-box method in [targets §3](../../liveview/LIVE_VIEW_PERFORMANCE_TARGETS.md): a millisecond clock in frame, a 240 fps recording of the screen, unique fps, jitter, glass-to-glass latency and freezes over 500 ms, with identical conditions.

## 6. Technologies (detail: comparison doc)

| Route | Control at the same time | Rate evidence | Android |
|---|---|---|---|
| Remote API push | Yes | ~25 fps a6000 (C7) | Works (HTTP) |
| Remote SDK | Yes | none published | **No Android build** (OFFICIAL S1) |
| Remote Command | Yes | none published | Corporate-only spec |
| PTP pull USB (SCAI) | Yes | 10–15 fps a6300 (C6); FX30 unknown | Works |
| PTP-IP Wi-Fi | Yes | none | SSH missing in SCAI |
| SDIO push stream | ? | claimed 30 fps | **Undocumented; licence forbids reverse engineering** |
| USB Streaming UVC | **No** (OFFICIAL S3d/S5) | 1080p 59.94 / 720p 29.97 on USB2 (OFFICIAL) | Camera2 EXTERNAL, optional per phone (OFFICIAL A9) |
| HDMI→UVC + Wi-Fi control | Yes, separately (OFFICIAL S5) | capture-device rate | Same as above |

## 7. Recommendation already made (awaiting approval; NOT Phase 04)

- **Architecture B** (modular multi-source engine), built incrementally:
  1. Start with **A**'s PTP-loop fixes.
  2. Add **C** (HDMI→UVC + Wi-Fi control) as an optional path.
- Engine elements:
  - E1 adaptive scheduler + reply classification
  - E2 GetObjectInfo/readiness as a switchable probe
  - E3 session arbiter
  - E4 async UsbRequest (low priority)
  - E5 pooled buffers
  - E6 decode `inBitmap` / `inSampleSize`
  - E7 decoupled analysis
  - E8 AGSL GPU tools
  - E9 vsync pacing
  - E10 surface choice
  - E11 limiting-stage classifier
  - E12 LiveViewProfile
  - E13 lifecycle
  - E14 user-space UVC (research only)
- Roadmap:
  - L0 evidence
  - L1 PTP loop fixes
  - L2 pipeline
  - L3 engine/profile
  - L4 per-camera adaptation
  - L5 UVC/HDMI
  - L6 GPU tools
  - R1 push-stream research only with official docs

  Value order: **L1 > L2 > L3 > L5 > L4 > L6**.
- Not recommended: the undocumented push stream; porting the SDK.

## 8. Targets (no absolute promises)

| Path | Target | Not promised |
|---|---|---|
| USB PTP, a6300-class | ≥ 90 % of the camera's own pull rate (~9–13 fps) | 25–30 fps |
| USB PTP, FX30 / Creators' era | ≥ 90 % of the measured pull rate. **Absolute rate unknown** | any absolute fps |
| Remote API bodies | ≥ 90 % of the push rate (a6000 ~25: C7) | – |
| USB Streaming | the selected format's rate, if the phone supports Camera2 EXTERNAL | support on every phone |
| HDMI→UVC | capture-device rate | a number before testing |

Quality rules for all paths: the newest frame wins, no stale frames, and an honest fps/stall display.

## 9. Unverified design assumptions (U1–U7, all UNVERIFIED)

| ID | Assumption |
|---|---|
| U1 | Creators'-era PTP live view runs at a6300-like 10–15 fps |
| U2 | The SDIO monitoring push stream exists and gives 30 fps (from binary strings, C6) |
| U3 | Phones expose UVC via Camera2 EXTERNAL (OFFICIAL A9: optional per device) |
| U4 | A USB hub lets one phone run HDMI capture plus USB PTP control |
| U5 | Remote API size "L" is accepted and helps (some bodies ignore it: C8) |
| U6 | `RuntimeShader` is available from API 33 |
| U7 | Async `UsbRequest` queueing gives a measurable gain |
