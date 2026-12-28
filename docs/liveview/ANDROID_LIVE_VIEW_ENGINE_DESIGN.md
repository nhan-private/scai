# Android live-view engine design (mapped to SCAI's code)

Labels/sources: [README.md](README.md). Design only. Every change names the file it would touch.

## 1. Current pipeline (inspected 0.5.2-beta)

```
SonyPtpCamera.liveView()  (pull loop, session.exclusive per frame, fixed 60/250 ms retries)   core/sony/SonyPtpCamera.kt:548
  └ UsbPtpTransport.exchange → bulkTransfer(512 KB) → ByteArraySink (ByteArrayOutputStream + toByteArray copy)  core/ptp/*
RemoteApiCamera.liveView() (push stream, new ByteArray per frame)                               core/remoteapi/*
ExternalVideoSource (Camera2 EXTERNAL → ImageReader YUV → ARGB IntArray)                         core/uvc/ExternalVideoSource.kt
        ↓ Flow<LiveFrame>  buffer(1).conflate()
MonitorPipeline.processJpeg: decodeBounds + BitmapFactory(inBitmap) → [analysis: downscale, getPixels, tools] → publish   core/live/MonitorPipeline.kt
        ↓ StateFlow<MonitorFrame>
LiveViewController (health 2×/s) → MonitorScreen Canvas draw-phase read → drawBitmap                ui/screens/MonitorScreen.kt
```

Measured on host [MEAS M1/M2]: transport 0.14–0.2 ms/frame; decode 2.5 ms (1024×680); default analysis
4.3 ms; all tools 12 ms; pipeline ceiling 137 fps default / 57 fps all tools (host CPU; a phone is slower [EST]).
These are not the 4 fps cause on their own; the request loop is (see risks R1–R4).

## 2. Target engine

```
            ┌────────────── LiveViewProfile (per connection: measured period, size, reply codes, link) ─────────┐
Sources     │                                                                                                    │
 PtpPullSource ──(Scheduler: adaptive pacing, reply classification)──┐                                          │
 RemoteApiPushSource ────────────────────────────────────────────────┤                                          │
 UvcSource (Camera2 EXTERNAL; later optional user-space UVC) ────────┤                                          │
                                                                      ▼                                          │
                         FrameIntake (pooled buffers, newest-wins slot, timestamps)                              │
                                    ▼                                                                            │
                         Decoder (BitmapFactory + inBitmap ring; inSampleSize to view size)                      │
                                    ▼                                       ┐                                    │
                         DisplayPublisher (latest frame; Choreographer/vsync aligned)  → Canvas (unchanged UI)  │
                                    ▼ conflated                             │                                    │
                         AnalysisWorker (own rate; GPU shaders where possible; CPU scopes at low res) → overlays │
                         Telemetry (per stage; limiting-stage classification) ───────────────────────────────────┘
SessionArbiter (PTP): live-view lane first; housekeeping lane in gaps; event-driven property refresh
```

## 3. Components, techniques and applicability

| # | Component / technique | Basis | Applies to SCAI? | Where | Expected effect |
|---|---|---|---|---|---|
| E1 | **Adaptive pull scheduler**: classify each reply (frame / not ready / busy / hard error); not-ready and busy retry after a short adaptive delay learned from the observed frame period; hard errors back off exponentially; pace requests to min(camera period, display need) | [MEAS M1 E7]: fixed retries turn a 30 fps camera into 16.3 fps (Busy) or 4.0 fps (other code); unpaced loop = 5,215 req/s (E2) | **Yes, highest value** | `SonyPtpCamera.liveView` | Removes SCAI-imposed 4/16 fps ceilings if real cameras trigger them [HYP until reports]; removes busy loop [MEAS] |
| E2 | **Imaging Edge-compatible request sequence** as a probed option: GetObjectInfo before GetObject; 0x9209/0xD221 readiness before starting | Sony's own client [COMM C6] | Yes, as an **experiment per camera** | same | Unknown; possibly fixes failing/slow replies [HYP] |
| E3 | **SessionArbiter** with priority: live view never waits behind a property-table read; housekeeping between frames; refresh on camera events (0xC203) | [MEAS M1 E4/E5]: −5…−40 % | Yes | `PtpSession`, `SonyPtpCamera.pollLoop/drain` | Recovers the contention loss [MEAS model] |
| E4 | **Async USB with queued requests** (`UsbRequest.queue` + `requestWait`), 2–3 requests in flight within one data phase | [OFF A10/A11]; [COMM C6] transfers already 2–8 ms | Possible, **low priority** | `UsbPtpTransport` (behind `UsbPipes`) | Small: transfer time is a few ms of a ~90 ms cycle [EST] |
| E5 | **Pooled frame buffers**: reuse a byte buffer per in-flight frame instead of `ByteArrayOutputStream` + `toByteArray`; Remote API parser given a reusable buffer | Code inspection; [MEAS M1 E2] GC under load | Yes | `ByteArraySink`, `LiveviewStreamParser`, `RemoteApiCamera` | Less GC; < 1 ms/frame [EST] |
| E6 | **Decode**: keep `BitmapFactory` + `inBitmap` ring (reuse needs a mutable bitmap with enough bytes [OFF A13]); add `inSampleSize` when the view is much smaller than the frame. **Not** `ImageDecoder` (no bitmap reuse found [OFF A12]). `HARDWARE` bitmaps are immutable, so no reuse and no CPU analysis [OFF A13/A14] | [OFF A12–A14]; [MEAS M2] decode 1–8 ms host | Yes (small) | `MonitorPipeline` | Already efficient; sampling helps 4K-class frames [EST] |
| E7 | **Decouple analysis from display**: publish decoded frame first; tools on a conflated worker | Code inspection; [MEAS M2] all tools ≈ 12 ms/frame serial | **Yes** | `MonitorPipeline` | Display rate independent of tools/phone speed [EST] |
| E8 | **GPU processing** for per-pixel tools (LUT, log→709, false colour, zebra, peaking) as AGSL `RuntimeShader` | [OFF A15] (API level not confirmed in text read; commonly API 33); SCAI minSdk 29 → CPU fallback required | Partly | new shader + existing CPU path | Frees CPU; scopes still need CPU data [EST] |
| E9 | **Frame pacing**: present the latest decoded frame once per vsync (Choreographer) instead of on every arrival | [OFF A17] | Yes (Compose draw already reads state in draw phase) | `LiveViewController`/`MonitorScreen` | Even pacing, no extra fps [EST] |
| E10 | **Surface choice**: keep Compose Canvas for JPEG paths (UI unchanged). SurfaceView recommended over TextureView by Android [OFF A16]; consider only for the UVC path if frame-time data shows jank | [OFF A16] | Later, evidence-gated | `UvcTexture` | Lower compositing cost for UVC [EST] |
| E11 | **Telemetry & limiting-stage classifier**: camera-bound / link-bound / lock-bound / retry-bound / decode-bound / display-bound, shown in Diagnostics and export | Phase 1 metrics exist | Yes | `LiveViewMetrics`, `LiveViewController` | Per-model diagnosis without guessing |
| E12 | **LiveViewProfile**: built from probe + first N frames; selects scheduler parameters, poll cadence, processing width, Remote API size; verified per-model overrides keyed by reported model/firmware | Matrix doc | Yes | new `core/live/LiveViewProfile.kt` | Model-specific behaviour without hard-coding |
| E13 | **Lifecycle & recovery**: one state machine per source (starting/live/stalled/recovering/failed) — exists in `LiveViewController`; add per-source causes and readiness gating | Existing | Extend | `LiveViewController` | Fewer false "stalled" states |
| E14 | User-space UVC (no Camera2) for phones without EXTERNAL support | [OFF A9] Camera2 optional/lightweight | **Research only** (NDK, large) | – | Broader UVC device support [HYP] |

## 4. Memory and GC budget (design rule)

Steady state: **zero per-frame allocations** above 1 KB on the hot path: bitmap ring (3, already),
analysis buffers (constant, already), frame byte buffers (pooled, E5). Verified by the existing
allocation counters and a new per-frame allocation test (simulator).

## 5. What stays untouched

Compose UI, `MonitorScreen` layout, gestures, overlays, settings screens, capture/transfer paths,
`CameraSession` public API (sources plug in beneath it).
