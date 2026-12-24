# SCAI live-view technical design (M07–M09)

Part of the [Phase 04 architecture](SCAI_FINAL_SYSTEM_ARCHITECTURE.md). Labels: [§0 there](SCAI_FINAL_SYSTEM_ARCHITECTURE.md#0-evidence-labels-used-in-all-ten-documents).

Evidence sources:
- [LIVE_VIEW_FPS_DIAGNOSIS](../research/LIVE_VIEW_FPS_DIAGNOSIS.md), [LIVE_VIEW_MULTI_MODEL_INVESTIGATION](../research/LIVE_VIEW_MULTI_MODEL_INVESTIGATION.md)
- `docs/liveview/*`, [package 03](../research/MASTER_RESEARCH_PACKAGE/03_LIVE_VIEW_PERFORMANCE_RESEARCH.md)
- Raw outputs [M1](../research/LIVE_VIEW_BENCHMARK_OUTPUT.txt) and [M2](../research/LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt)
- Direct reading of the source for this phase

## 1. Problem statement (facts only)

| Fact | Label |
|---|---|
| SCAI shows ~4 fps on the FX30 and on several other Sony models | [USER] |
| Monitor+ is noticeably smoother under comparable PC Remote conditions | [USER] (not measured side by side yet) |
| No diagnostics export from any affected camera exists in the repository, so the root cause on hardware is **not established** | [CODE] repo contents |
| With a simulated camera, SCAI's loop displays exactly 1/(camera time per frame): 10/33/66/100/250 ms → 93.7/29.5/15.0/10.0/4.0 fps (E3) | [TEST-SIM] |
| If an early request gets **any non-Busy error**, SCAI waits a fixed 250 ms → **exactly 4.0 fps whatever the camera speed**; with Busy it waits 60 ms → 16.3 fps for a 30 fps camera (E7) | [TEST-SIM], code at `SonyPtpCamera.kt:571` |
| A 0x9209 property read of 40–500 ms every 700 ms costs 5–40 % of fps; the 120 ms capture-drain cadence costs more (E4/E5) | [TEST-SIM] |
| Pipeline ceiling (decode + default histogram) on the host: 137 fps at 1024×680; all tools 57 fps (M2) | [TEST-SIM] host CPU; a phone is slower [EST] |
| USB 2.0 bandwidth is not limiting for 100–400 KB frames; Wi-Fi at 2–5 MB/s could be | [EST] arithmetic |
| a6300 over USB pulls 10–15 fps (camera floor ~85–90 ms); Imaging Edge ~10 fps; a6000 Remote API ~25 fps | [3P] C6, C7 |

**Working conclusion [REC]:**
- The one mechanism found that produces exactly ~4 fps independent of model is SCAI's fixed 250 ms retry (R1). It is a SCAI defect regardless of whether it is the cause on hardware, so it is fixed first.
- Every other cause (camera period, request sequence, readiness, phone) is camera- or device-specific and must be **measured**.
- Hence the design couples every change with a telemetry classifier (§10).

## 2. Current implementation (inspected)

| Stage | Code | Behaviour | Problem |
|---|---|---|---|
| Acquisition | `SonyPtpCamera.liveView()` `:548-589` | `while` loop: new `ByteArraySink`; `session.exclusive { GetObject(0xFFFFC002) }` | No pacing (F8: ≈13,500 req/s against an instant simulator) |
| Error path | `:567-573` | Not-OK → `delay(Busy ? 60 : 250)`; >50 exceptions → throw | Fixed blind waits (E7) |
| No-JPEG path | `:576` | `continue` with no delay or failure count | Busy loop (F3) |
| Lock | `PtpSession.exclusive` | One `Mutex` + `withContext(IO)` for every transaction | Live view waits behind 0x9209 polls (700 ms), capture drain (120–250 ms, full table), buttons (G3/G3b) |
| Property refresh | `pollLoop` `:592` | Refresh on event **or** every `POLL_FOREGROUND_MS`, each a full 0x9209 table | Unknown event rate on real bodies: an event storm could add contention [UNVERIFIED] |
| Events | `eventLoop` `:640` | Interrupt-endpoint/event-socket read outside the lock; signals refresh/drain | Good: keep |
| Copy | `ByteArraySink.bytes()` | Allocates per frame and copies | GC, < 1 ms [EST] |
| Hand-off | `MonitorPipeline.runJpeg` `:117` | `buffer(1).conflate()`, newest wins | Good: keep |
| Decode | `processJpeg` `:138` | Decode bounds + `BitmapFactory` with an `inBitmap` ring of 3, `Dispatchers.Default` | Good. No `inSampleSize` |
| Analysis | same function | Downscale → transform → analyse → publish, **serial before publish** | Tools delay presentation |
| Present | `MonitorScreen` Canvas reads `frames: StateFlow` | Compose draws on its next frame | Fine for JPEG paths |
| Recovery | `LiveViewController.restart` | `MAX_ATTEMPTS` with 800 ms × attempt backoff; health phases | Good: extend with reply-aware states |
| Telemetry | `LiveViewMetrics`, `PipelineCounters`, `OpStats` | Requests, fps, lock wait, non-JPEG, not-OK codes, link speed | No limiting-stage verdict; no retry-wait share |
| Remote API | `RemoteApiCamera.liveView()` `:465` | Push stream; always asks for size `"L"` | Not adaptive (U5) |
| UVC | `ExternalVideoSource` | Camera2 → `ImageReader` YUV → ARGB for analysis; preview `SurfaceTexture` | Untested on hardware |

## 3. Existing vs proposed

| Aspect | Existing | Proposed | Expected effect |
|---|---|---|---|
| Retry after not-ready/busy | Fixed 250/60 ms | Adaptive: 2→50 ms exponential, reset on frame, learned per profile | Removes the 4.0 fps cap of E7. Simulator ≥ 90 % of camera rate [target, TEST-SIM to be shown] |
| Duplicate/no-JPEG reply | Immediate retry | Classified. Short adaptive wait; stall after N | Removes the busy loop |
| Request pacing | None | Camera-period estimate (EWMA) + minimum interval floor (≤ 200 req/s) | CPU/battery; no fps loss [EST] |
| Pipe access | Single mutex, FIFO-ish | `PtpArbiter`: LIVE > USER > HOUSEKEEPING, one transaction at a time | Live view no longer queues behind housekeeping. A running transaction cannot be pre-empted (PTP rule) |
| Property refresh | Event + 700 ms full-table poll | Event-driven, coalesced (≥ 300 ms apart during live view); backup poll 2 s during live view [REC, D3] | Smaller E4/E5 loss |
| Capture drain | Full table every 120–250 ms | ObjectAdded event + 0xD215 from the coalesced refresh; HOUSEKEEPING lane | Smaller loss during bursts |
| Buffers | New array + copy per frame | 3-slot `FrameBufferPool`; zero-copy hand-off | ~0 allocations per frame after warm-up |
| Analysis | Serial before present | Present first; analysis on its own conflated worker | Tools no longer reduce displayed fps when decode has headroom |
| GPU | None | AGSL for per-pixel display effects on API 33+ | Lower CPU with tools [EST] |
| Telemetry | Counters | Counters + limiting-stage classifier + machine-readable export | Root cause becomes measurable |
| Sources | Logic split across adapters | `FrameSource` interface: PTP pull, Remote API push, UVC | One engine; per-source behaviour |
| Per-camera tuning | None | `LiveViewProfile` learned from the first frames + verified overrides | Different bodies handled without code forks |

## 4. Proposed live-view data pipeline

```mermaid
flowchart LR
  subgraph SRC["M07 Frame sources (one active)"]
    PP["PtpPullSource<br/>adaptive scheduler<br/>GetObject 0xFFFFC002"]
    RA["RemoteApiPushSource<br/>HTTP stream parser"]
    UV["UvcSource<br/>Camera2 EXTERNAL"]
  end
  ARB["PtpArbiter<br/>LIVE / USER / HOUSEKEEPING lanes"]
  POOL[("FrameBufferPool<br/>3 slots")]
  MBX["Latest-frame mailbox<br/>(capacity 1, drop-oldest)"]
  DEC["M08 Decoder<br/>BitmapFactory + inBitmap ring<br/>inSampleSize if oversized"]
  PRES["Presenter<br/>StateFlow<MonitorFrame><br/>Compose draw on next vsync"]
  ANA["M09/M12 Analysis worker<br/>conflated; downscale; scopes"]
  GPU["M09 Display effects<br/>AGSL (API 33+) / CPU fallback"]
  TEL["M17 Telemetry + classifier"]
  PP --> ARB
  ARB -->|bytes into slot| POOL --> MBX
  RA --> POOL
  MBX --> DEC --> PRES --> GPU
  DEC -->|"latest decoded frame (conflated)"| ANA --> PRES
  UV -->|"YUV → preview surface + analysis ARGB"| ANA
  UV -.preview.-> PRES
  PP & RA & UV & ARB & DEC & ANA & PRES -.metrics.-> TEL
```

Rules [REC]:
1. **Newest frame wins at every hand-off.** No queue longer than 1 between stages, so latency cannot accumulate.
2. **Present before analyse.** Overlays and scopes from frame N may be drawn over frame N+1; the analysis frame number is shown in diagnostics. Zebra/peaking/false colour are per-pixel display effects; on the GPU path they are applied to the presented frame itself, so they never lag.
3. **Nothing on the main thread** except Compose drawing (already counted by `PipelineCounters.mainThread` [CODE]).

## 5. Thread and coroutine architecture

```mermaid
flowchart TB
  subgraph T1["ptp-io (1 dedicated thread)"]
    A1["PtpArbiter worker<br/>executes one PTP transaction at a time<br/>blocking bulkTransfer / socket I/O"]
  end
  subgraph T2["ptp-events (1 thread, existing eventLoop)"]
    E1["interrupt endpoint / PTP-IP event socket<br/>→ propertyChanged / objectAdded signals"]
  end
  subgraph T3["lv-decode (Default.limitedParallelism(1))"]
    D1["take mailbox → decode → publish"]
  end
  subgraph T4["lv-analysis (Default.limitedParallelism(1))"]
    N1["conflated → downscale → tools → publish overlays/scopes"]
  end
  subgraph T5["main (UI)"]
    U1["Compose: draw latest frame + overlays"]
  end
  subgraph T6["IO pool"]
    X1["transfer writes, MediaStore, SQLite"]
  end
  E1 -->|signals| A1
  A1 -->|slot READY| D1 -->|StateFlow| U1
  D1 -->|conflated| N1 -->|StateFlow| U1
  A1 -->|capture bytes stream| X1
```

| Thread / dispatcher | Owner | Blocking allowed | Why |
|---|---|---|---|
| `ptp-io` single thread | `PtpArbiter` (M04) | Yes (USB/socket) | PTP permits one transaction at a time; a dedicated thread avoids `Dispatchers.IO` hops per transaction and makes lane ordering deterministic [REC] |
| `ptp-events` | event loop (existing) | Yes | Events arrive on a separate endpoint/socket [CODE] |
| `lv-decode` | M08 | No | One decoder; bitmap ring ownership is simple |
| `lv-analysis` | M09/M12 | No | Conflated; runs at the rate it can sustain |
| main | Compose | No | Draw only |
| IO pool | M14 | Yes | File and DB writes |

**Arbiter lane policy [REC]:**
- When the worker is idle it takes LIVE first, then USER, then HOUSEKEEPING.
- USER work (a shutter press, a property set) waits at most one LIVE transaction, because it is taken next.
- Anti-starvation: a HOUSEKEEPING item older than its deadline (e.g. 1.5 s for a property refresh) runs before the next LIVE request.
- Capture downloads (large GetObject of 0xFFFFC001) run in USER while a capture is in progress. Live view pauses for their duration. That is a PTP constraint, not a design choice [CODE: same pipe].

## 6. Buffer and memory strategy

| Resource | Design | Budget [EST] |
|---|---|---|
| Receive buffers | `FrameBufferPool` of 3 `ByteArray`s. Each grows to the largest frame seen (power-of-two rounding) and never shrinks during a session. States FREE → FILLING (io) → READY (mailbox) → DECODING → FREE | 3 × 0.5 MB typical (a6300 frames are 105–132 KB [3P]; FX30 frame size unknown) |
| Mailbox | One slot. A newer READY returns the older one to FREE and counts a drop | – |
| `PtpDataSink` | Writes straight into the slot (no `ByteArrayOutputStream`, no `toByteArray`) | 0 per-frame allocations |
| Decoded bitmaps | Existing ring of 3 (on screen / being written / spare), `inMutable` + `inBitmap`, ARGB_8888 | 1024×680: 3 × 2.8 MB; 1920×1080: 3 × 8.3 MB |
| Analysis | Downscaled bitmap ring of 2 at `processingWidth` + `IntArray` scratch (existing) | < 2 MB at 960 px |
| GPU | One `RuntimeShader` per effect, LUT as a texture (bitmap) | 33³ LUT ≈ 0.14 MB |
| Release | Pools freed on `release()` (existing for bitmaps) and on source change | – |

**GC rule:** after a 2 s warm-up, the allocation counter (`PipelineCounters.allocations` + new buffer-pool counter) must stay flat. This is a measurable test criterion ([testing T-LV-6](SCAI_TESTING_STRATEGY.md#4-live-view-acceptance-criteria-measurable)).

## 7. Frame scheduling strategy (PtpPullSource)

### 7.1 Reply classification (`PtpReplyClassifier`, shared with M03)

| Class | Condition | Meaning |
|---|---|---|
| `FRAME_NEW` | OK + JPEG found + fingerprint ≠ previous | New image |
| `FRAME_DUP` | OK + JPEG + fingerprint = previous (length + CRC32 of the first and last 256 bytes) | Camera returned the same frame again [UNVERIFIED: whether bodies do this] |
| `NO_JPEG` | OK, no SOI/EOI found | Not ready, or an unsupported layout |
| `BUSY` | `DeviceBusy` (0x2019) | Transient |
| `NOT_READY` | Other non-OK codes seen while live view was working in this session | Transient (E7 shows the cost of treating it as fatal-slow) |
| `HARD` | Transport exception, timeout, `SessionNotOpen`, `AccessDenied` repeated | Recovery path |

Unknown codes default to `NOT_READY` for the first 20 consecutive occurrences, then `HARD`. Every class is counted per code in telemetry, so real bodies tell us what they send.

### 7.2 Adaptive pull scheduler

State: `Tcam` (EWMA of intervals between `FRAME_NEW`, α = 0.2), `wait` (current retry wait), `lastNew`.

| After | Next request |
|---|---|
| `FRAME_NEW` | Immediately. Set `wait = 2 ms`, update `Tcam` |
| `FRAME_DUP` | After `clamp(Tcam − (now − lastNew), 2, 50) ms` |
| `NO_JPEG` / `BUSY` / `NOT_READY` | After `wait`, then `wait = min(wait × 2, 50 ms)` |
| `HARD` | Backoff 100 → 200 → … → 1600 ms. After 5 consecutive `HARD` → engine state STALLED → recovery (§12) |
| Always | Floor: at most 200 requests/s (5 ms minimum spacing) |

Parameters (2, 50, 200/s, α) are [EST] starting values held in `LiveViewProfile` and overridable per verified model. Effect on the E7 scenario (30 fps camera, non-Busy error on early requests): the waits stay ≤ ~8 ms, so the simulator should reach ≥ 27 fps instead of 4.0 [EST]; WP1's acceptance test measures it.

**Why not just reduce the delays?** Because real bodies differ: a camera that answers "not ready" instantly would be hammered by a 0 ms retry (F8 shows ≈13,500 req/s). The exponential wait with reset is bounded in both directions [REC].

### 7.3 Request-sequence probes (gated, default unchanged)

| Probe | What it changes | Why | Gate |
|---|---|---|---|
| P-A GetObjectInfo before GetObject | Adds GetObjectInfo(0xFFFFC002) per frame, as Imaging Edge does [3P C6] | R2 hypothesis | Default **off**. Enabled per profile only after an A/B hardware export shows a benefit (D6) |
| P-B Readiness gate | Wait for 0xD221 to report "ready" before the first request | R3 | Needs the real 0xD221 values from an export (Q3). Until then: log only |
| P-C Live-view quality 0xD26A | Choose a smaller/larger quality if the camera offers several | Adaptive quality (§11) | Needs the options list and a measured effect (D4) |

Probes run only when the user enables "Compatibility probe" in Diagnostics, and record before/after telemetry. This preserves today's behaviour on bodies that work (K4).

## 8. Decoding and rendering strategy

- **Decoder:** keep `BitmapFactory` with `inBitmap` reuse. `ImageDecoder` cannot reuse bitmaps and returns immutable HARDWARE bitmaps by default [OFFICIAL A12/A14].
  - Decode bounds once per size change (not per frame) by reading the SOF marker in the buffer ([REC]; saves one decode-bounds call).
  - `inSampleSize = 2` when the decoded size is ≥ 2× the on-screen size in both axes and no magnification is active. Magnification and focus check always use full resolution.
- **Presentation:** keep Compose Canvas (the UI is unchanged). Compose already draws once per display frame; the presenter publishes into a `StateFlow`, so extra frames are dropped before drawing. A `SurfaceView` is **not** introduced for JPEG paths. It is considered only for UVC if hardware frame-time data shows Compose/TextureView as the limiting stage [OFFICIAL A16; REC].
- **GPU effects (M09):** an AGSL `RuntimeShader` (`RenderEffect`/`ShaderBrush`) applies LUT, log→709, false colour, zebra and peaking (Sobel threshold) on API 33+. API 29–32 keep the CPU path. The CPU path stays the reference implementation for parity tests. The API level is [UNVERIFIED U6] until confirmed on the AndroidX/Android reference.
- **Scopes:** CPU, on the analysis worker at `processingWidth`. Histogram cost 0.80 ms and parade 4.30 ms at 960×640 [TEST-SIM host].

## 9. Performance targets and what is not promised

| Path | Target (relative, measurable) | Not promised |
|---|---|---|
| USB PTP pull, any body | Displayed fps ≥ 90 % of the camera's **own** new-frame rate measured in the same session (`FRAME_NEW` rate), with ≤ 5 % of wall time in retry waits and ≤ 5 % in lock waits | Any absolute fps |
| USB PTP, a6300-class | ~9–13 fps (90 % of 10–15 fps [3P C6]) | 25–30 fps |
| USB PTP, FX30 / Creators' era | Unknown until an export exists (U1) | Any number |
| Remote API Wi-Fi | ≥ 90 % of the push rate (a6000 ~25 fps [3P C7]) | – |
| USB Streaming / HDMI→UVC | The selected format's rate on phones with Camera2 EXTERNAL [OFFICIAL S3d, A9] | Support on every phone |
| Latency (glass-to-glass) | No added queueing: SCAI's share = decode + one display frame. Measured with the black-box method (§13) | Any absolute ms before measurement |
| Simulator acceptance (Phase 05 gate) | See [testing §4](SCAI_TESTING_STRATEGY.md#4-live-view-acceptance-criteria-measurable) | – |

## 10. Performance measurement system (M17)

Per-session counters (extending `LiveViewMetrics`, `OpStats`, `PipelineCounters` [CODE]):

| Metric | Source |
|---|---|
| requests/s, `FRAME_NEW`/s, `FRAME_DUP`/s, per-class and per-code counts | scheduler |
| request time p50/p95; bytes per frame p50/p95; link throughput | arbiter/transport |
| lane wait p50/p95 for LIVE (time from ready-to-request to start) | arbiter |
| retry-wait share of wall time | scheduler |
| mailbox drops, decode ms p50/p95, decode drops | M08 |
| presented fps, analysis fps, analysis ms per tool | M09/M12 |
| allocations (bitmaps, buffers), GC count (debug builds) | pools |
| link: USB 2/3 (packet size), Wi-Fi RSSI/link speed (where Android exposes them) | M04/M05 |

**Limiting-stage classifier** (evaluated every 2 s; thresholds [EST] to be calibrated with the first hardware exports):

| Verdict | Rule |
|---|---|
| RETRY-BOUND | retry-wait share > 20 % |
| LOCK-BOUND | LIVE lane wait share > 10 % |
| LINK-BOUND | transfer time > 60 % of request time **and** request time grows with frame size |
| CAMERA-BOUND | none of the above; `FRAME_NEW` interval ≈ request cadence; few non-OK replies |
| DECODE-BOUND | mailbox drops > 10 % of `FRAME_NEW` and decode p95 > `Tcam` |
| DISPLAY-BOUND | presented < decoded by > 10 % |

The verdict, its inputs, profile parameters and the session's identity (model, firmware, connection, phone, Android version) go into the diagnostics export as `key=value` lines. One export per body answers R1–R6.

## 11. Adaptive quality and resolution strategy

| Lever | When | Gate |
|---|---|---|
| Remote API size `L` → default/`M` | LINK-BOUND on Wi-Fi for > 5 s | Body accepts the call [UNVERIFIED U5]; fall back if refused |
| PTP 0xD26A quality | Only if the profile lists several values **and** an A/B export shows request time scales with size | D4 |
| `inSampleSize` decode | Frame ≥ 2× view size, no magnification | Always safe |
| Analysis resolution (`processingWidth`) | Analysis fps < 50 % of presented fps for 3 s → step down (960 → 720 → 480), never below the user-set minimum; step back up after 10 s headroom | Always safe; the user setting is the upper bound |
| Tool load | Never switched off automatically; show the "analysis rate" indicator instead | User control preserved |

## 12. Recovery behaviour when connection quality decreases

```mermaid
stateDiagram-v2
  [*] --> STARTING
  STARTING --> LIVE: first FRAME_NEW
  STARTING --> STALLED: no frame in 3 s
  LIVE --> DEGRADED: presented fps < 50% of session baseline for 3 s
  DEGRADED --> LIVE: recovered for 3 s
  LIVE --> STALLED: no FRAME_NEW for max(1.5 s, 4×Tcam)
  DEGRADED --> STALLED: same
  STALLED --> RECOVERING: automatic
  RECOVERING --> LIVE: frame received
  RECOVERING --> FAILED: N attempts (existing MAX_ATTEMPTS)
  FAILED --> STARTING: user Retry / session change
  LIVE --> PAUSED: capture download / app background
  PAUSED --> STARTING: resume
```

- **DEGRADED:** keep running. Show the existing health indicator. On Wi-Fi, apply §11 levers. Never hide that the rate dropped.
- **STALLED:** the last frame is dimmed and labelled "not live" (today's health phases [CODE]). This is required so a stale frame is never shown as live.
- **RECOVERING:**
  1. Restart the source.
  2. On PTP, re-check the session (GetDeviceInfo).
  3. On repeated `HARD` errors, escalate to M16: transport reset, then session reconnect.
  4. Capture/REC state is reconciled by M16 (`MovieStateTracker`) after reconnect.
- **PAUSED:** in the background (STEP 9 behaviour kept) and during capture downloads.

## 13. Monitor+ as an observable benchmark

Monitor+'s internals are **not known** and are not assumed. C6's claim of a private "monitoring push stream" is [UNVERIFIED]. The comparison is black-box only ([targets §3](../liveview/LIVE_VIEW_PERFORMANCE_TARGETS.md)):
1. Same phone, camera, firmware, cable/network, scene and settings.
2. A millisecond clock in frame, recorded together with the phone screen by a 240 fps camera, for 30 s per app.
3. Measure unique fps, interval jitter, glass-to-glass latency and freezes over 500 ms.
4. Export SCAI diagnostics for the same run.

**Interpretation rule [REC]:**
- If Monitor+ shows a higher rate while SCAI's classifier says CAMERA-BOUND, the difference is in the protocol path (e.g. a different request sequence or stream) and is investigated **only with documented commands** (P-A/B/C probes, Sony documentation).
- If SCAI says RETRY/LOCK-BOUND, the fix is SCAI-side.

## 14. Per-source notes

- **Remote API push:**
  - Reuse buffer slots in `LiveviewStreamParser` (E5).
  - Newest-wins is already true via conflation.
  - Size adaptation per §11.
- **UVC:**
  - Preview goes to the existing `SurfaceTexture`. Analysis uses `ImageReader` YUV → ARGB at `processingWidth` (existing).
  - Add a capability check that names the limitation (no Camera2 EXTERNAL → "this phone does not expose USB video devices"), plus the guided "HDMI capture + Wi-Fi control" mode (WP11).
  - **Control is never claimed over USB Streaming** [OFFICIAL V11/V19].
- **PTP/IP:** same scheduler and arbiter. A Wi-Fi link makes LINK-BOUND more likely [EST].

## 15. Risks specific to this design

| Risk | Mitigation |
|---|---|
| Faster polling of a body that dislikes it (camera stalls, overheats) | Floor of 200 req/s, exponential waits, per-profile caps, telemetry, and an instant rollback flag ([migration §4](SCAI_MIGRATION_AND_ROLLBACK_PLAN.md#4-rollback-mechanisms)) |
| The arbiter changes command timing (regressions in capture/REC) | USER lane is next after one LIVE transaction; existing capture/burst/bracket tests; simulator timing tests |
| Present-before-analyse makes scopes lag one frame | Documented; the per-pixel effects move to the GPU path on the presented frame |
| Classifier thresholds are wrong | They are [EST] and recalibrated from the first exports; the raw counters are always exported |
| The 4 fps has a different cause on hardware (e.g. camera period 250 ms) | Then the classifier reports CAMERA-BOUND, and only §11 levers or UVC/HDMI (AD9) can help. This is stated to the user rather than hidden |
