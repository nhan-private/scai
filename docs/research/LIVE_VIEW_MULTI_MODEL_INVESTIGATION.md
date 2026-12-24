# Live view FPS across Sony models: shared-architecture investigation (no app code changed)

Date: 2026-12-01. Version examined: 0.5.2-beta. **Diagnosis only.** Added: test-only benchmarks and two
simulator hooks. Raw outputs: [LIVE_VIEW_BENCHMARK_OUTPUT.txt](LIVE_VIEW_BENCHMARK_OUTPUT.txt),
[LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt](LIVE_VIEW_PATHS_BENCHMARK_OUTPUT.txt). Builds on
[LIVE_VIEW_FPS_DIAGNOSIS.md](LIVE_VIEW_FPS_DIAGNOSIS.md).

## 0. What was and was not tested (read first)

* **No Sony camera was tested in this investigation, not one model, not one connection.** I have no
  per-model FPS numbers from you, and none from hardware. A "cross-camera FPS comparison" built from
  measurements does not exist yet. §3 gives what *can* be compared (the code paths, with explicit
  camera/link inputs), and §8 says what to collect to fill in real per-model numbers.
* **Monitor+ could not be used as a reference.** It needs the same body, cable and phone; none are
  available here, and the App Store page could not be fetched (host not reachable from this
  environment). A web-search summary says it is a third-party iOS app (not Sony), lists Wi-Fi support
  for FX30, a7 IV, ZV-E10 and others, and quotes user reviews complaining of ~15 fps and Wi-Fi delay.
  That is **second-hand, unverified**, and says nothing about equivalent conditions. No Android listing
  was found. No Monitor+ number is used anywhere below.
* Benchmarks run SCAI's real code on a build host's JVM against simulators. Camera speed and link
  bandwidth are **inputs I chose**, never measurements of a body. Decode timings are host-CPU.

## 1. Shared components (what every Sony model passes through)

SCAI has **three** live-view stacks. Which one a model uses depends on how it is connected, not on the model.

| Layer | Component | PTP USB (PC Remote) | PTP/IP Wi-Fi | Remote API Wi-Fi (HTTP) | UVC / HDMI capture |
|---|---|---|---|---|---|
| Session class | `SonyPtpCamera` / `RemoteApiCamera` / `ExternalVideoSource` | SonyPtpCamera | SonyPtpCamera | RemoteApiCamera | ExternalVideoSource |
| Transport | `UsbPtpTransport` / `PtpIpTransport` / `HttpURLConnection` | USB bulk | TCP 15740 | HTTP stream | UVC |
| Frame acquisition | `SonyPtpCamera.liveView()` pull loop (`SonyPtpCamera.kt:548`) / `RemoteApiCamera.liveView()` push stream (`RemoteApiCamera.kt:465`) | pull | pull | **push** | push |
| Access control | `PtpSession.exclusive` one Mutex | yes | yes | no (separate HTTP connections) | no |
| Housekeeping on same pipe | `pollLoop` (0x9209 table every 700 ms, `:592`, `:708`), capture drain 120-250 ms, buttons | yes | yes | separate long-poll `getEvent` | none |
| Decode / process | `MonitorPipeline.processJpeg` | **shared** | **shared** | **shared** | shared (only with LUT/tools) |
| Display | `LiveViewController` → `MonitorScreen` Canvas | **shared** | **shared** | **shared** | TextureView |

**Universal (all PTP models, USB and Wi-Fi):** the pull loop, the single lock, the fixed retry delays, the
700 ms poll, the capture-drain cadence. **Universal (all paths):** `MonitorPipeline`, `LiveViewController`,
the Canvas draw. **Not shared:** the Remote API push stream (different transport, no lock).

Per-model logic in the live-view path: **none.** `SonyCapabilityDetector` explicitly grants nothing by
model name; the only model-dependent switch in the PTP stack is property parsing
(`preferTwoLists = protocolVersion >= 300`). Live-view **size** is not requested over PTP (no setting is
written; 0xD26A is only read). Over Remote API the size is always requested as `"L"` with a fallback to the
default. Poll intervals (700 ms foreground / 2.5 s background), retry delays and drain cadence are
constants for every camera. `CameraDatabase` (82 entries, all documented/expected, none hardware-tested
per its own header) is used for UI text, not for live-view behaviour.

## 2. Check: does SCAI apply the same assumptions to every camera? **Yes, all of them.**

| Assumption applied to every camera | Where | Problem |
|---|---|---|
| Re-request immediately after each frame, no pacing | `SonyPtpCamera.kt:553-587` | Busy loop if a camera answers fast with a stale frame (F8) |
| After a **DeviceBusy** reply wait a fixed **60 ms**; after **any other** failure or timeout a fixed **250 ms** | `:571` | See E7: turns "no new frame yet" replies into 16 fps (60 ms) or **exactly 4 fps (250 ms)** |
| Property table (0x9209) read every 700 ms under the same lock | `:592-613` | Costs 5-40 % (E4/E5) |
| Capture drain cadence 120-250 ms | `:454`, `:528` | Worse contention while shooting |
| Remote API always asks for size `"L"` | `RemoteApiCamera.kt:466` | Bandwidth-heavy on slow Wi-Fi; never adapted |
| Default `scopes = 1` (histogram) so **every frame takes the analysis path** (downscale + `getPixels`) | `Settings.kt:56`, `MonitorPipeline.needsAnalysis` | Costs decode+analysis serially per frame (A) |
| Decode and analysis in one serial step, display published after both | `MonitorPipeline.processJpeg` | Tools slow the displayed rate, not only the overlays |

## 3. Measurements by path (inputs explicit; none is a camera result)

### 3.1 Universal PTP pull loop: how SCAI responds to camera behaviour (PTP/IP simulator, real `SonyPtpCamera`)

| Camera behaviour (input) | Displayed fps | Notes |
|---|---|---|
| Answers every request after 10 / 33 / 66 / 100 / 250 ms | 93.7 / 29.5 / 15.0 / 10.0 / **4.0** | SCAI adds ~0.7 ms, drops nothing |
| One new frame every 33 ms; early request → **DeviceBusy** | **16.3** (a 30 fps camera) | 60 ms fixed wait quantises the loop |
| One new frame every 66 ms; early request → DeviceBusy | **8.2** (a 15 fps camera) | |
| One new frame every 33 or 66 ms; early request → **any other error** (here 0x2002) | **4.0** | 250 ms fixed wait. **A defect independent of camera speed** |
| 0x9209 read takes 40 / 100 / 250 / 500 ms, poll 700 ms | 28.0 / 25.5 / 21.8 / 17.2 (of 29.3) | Lock contention |
| Same at poll 120 ms (capture drain) | 22.7 / 16.8 | |

E7 is a **hypothetical** camera behaviour: I do not know whether any Sony body answers early requests with
an error. What it proves is a property of SCAI: **whatever the camera does, SCAI's own fixed retry delays
can impose a 4-16 fps ceiling on every PTP model at once.** The Phase 1 report shows whether it happens:
"not-OK n (code …)" and "non-JPEG n" in the live-view line.

### 3.2 Shared downstream pipeline (`MonitorPipeline`; real `BitmapFactory`; host CPU, **a phone is slower**)

| Frame | Tools off | **Default (histogram)** | All tools |
|---|---|---|---|
| 640×424 | 868 fps | **393 fps** (1.1 + 1.2 ms) | 116 fps |
| 1024×680 | 402 fps | **137 fps** (2.5 + 4.3 ms) | 57 fps |
| 1920×1080 | 128 fps | **82 fps** (7.9 + 4.2 ms) | 50 fps |

Even at 4-5× slower on a phone (an estimate, not a measurement), default settings would sustain 20-30+ fps
at 1024×680. **The shared pipeline cannot by itself explain 4 fps** unless the phone is far slower than that;
it can limit all-tools monitoring on mid-range phones. Allocation is bounded (3-12 bitmaps), so GC is not
the issue here.

### 3.3 USB PTP transport + link model (real `UsbPtpTransport`/`PtpSession`)

Software cost per frame **0.14 ms** at both 512 B (USB 2.0 high speed) and 1024 B (SuperSpeed) packets.
With an assumed link bandwidth the ceiling is `frame size / bandwidth` (+ 0.1 ms per transfer assumed):

| Link (assumed, not measured) | 1024×680 (119 KB) | 1920×1080 (345 KB) | 3840×2160 (1.36 MB) |
|---|---|---|---|
| USB 2.0 high speed, 35 MB/s | 243 fps | 93 fps | 24 fps |
| Wi-Fi PTP/IP-class, 5 MB/s | 40 fps | 14 fps | 4 fps |
| Wi-Fi PTP/IP-class, 2 MB/s | 17 fps | 6 fps | 1 fps |

→ **USB bandwidth is not a plausible limit** at any realistic live-view size. **Wi-Fi can be**, for a
camera that sends larger frames over a slow link. Real Wi-Fi throughput for Sony bodies is unknown here.

### 3.4 Remote API push stream (real `LiveviewStreamParser`, real TCP socket)

Parser + socket sustain 8,698 fps of 1024×680 frames when pushed; with a camera pacing at 33 / 100 ms it
delivers exactly 30 / 10 fps. **The Remote API stack adds no limit of its own**; its fps is the camera's
push rate and the Wi-Fi bandwidth. It has no lock and no retry delays, so the 4-16 fps mechanism above does
not exist there. Minor: a new `ByteArray(size)` per frame (`RemoteApiClient.kt:100`, called without a buffer).

## 4. Universal bottlenecks versus camera-specific limits

| Candidate | Universal in SCAI? | Evidence | Verdict |
|---|---|---|---|
| Fixed 60 ms / 250 ms retry delays | **Yes, all PTP models** | E7 | **Confirmed defect; the only mechanism found that produces exactly 4.0 fps independent of camera speed; whether a real camera triggers it is unknown** |
| One lock + 700 ms poll + drain | Yes, all PTP models | E4/E5 | Confirmed; −5 to −40 % |
| Unpaced loop | Yes, all PTP models | E2 | Confirmed; CPU/battery, not fps |
| Serial decode + analysis, histogram on by default | Yes, every path | §3.2 | Confirmed design; unlikely to reach 4 fps; matters on slow phones and with tools |
| USB bandwidth | n/a | §3.3 | Excluded for realistic frame sizes |
| Wi-Fi bandwidth | PTP/IP, Remote API | §3.3 | Plausible for the Wi-Fi paths only; unmeasured |
| Camera frame production time | **Camera-specific** | E3 | Unknown per model |
| Camera answer to "not ready" requests | **Camera-specific** | E7 | Unknown per model |
| Live-view size/quality offered (0xD26A, Remote API L/M) | Camera-specific | not probed | Unknown per model |
| The phone (USB host stack, CPU, thermal) | Same phone for all models | not measured | **If all your models were tested on one phone, this is a common factor that cannot be excluded** |

## 5. Camera-specific limitation matrix (documented/expected, **none verified on hardware**)

| Group (from `CameraDatabase`; entry counts are database declarations, not tested) | Live-view path in SCAI | What differs per group | What SCAI assumes | Unknown (needs a report) |
|---|---|---|---|---|
| Camera Remote API era (2013-2016), 39 entries (mostly Wi-Fi only) | Remote API push (HTTP) | Size choices (S/M/L per Sony API; not verified here), Wi-Fi radio | Always `"L"`, no adaptation | Real fps/size/bandwidth |
| PC Remote era (2016-2020), 19 entries (USB PTP; some also Wi-Fi) | PTP pull | Live-view production rate, early-request reply code | Same loop, same delays | Frame size, rate, reply codes |
| Creators' era (2020+), 19 entries incl. FX30 (USB PTP; Wi-Fi PTP/IP with Access Authen.) | PTP pull | Protocol version ≥ 300 (two property lists), possibly larger frames | Same loop, same delays | Same |
| Any model with USB Streaming (UVC) | `ExternalVideoSource` | Documented 1080p59.94 on USB 3, 720p29.97 on USB 2; **no remote control while streaming** | Untested with any body | Real UVC fps |
| Any model with HDMI + capture device | UVC | Capture-device dependent; control over Wi-Fi/USB | Untested | Same |

## 6. Root-cause assessment

1. **Unresolved with evidence:** the actual cause of low fps on your cameras. Which cameras, which
   connections and which phone are not recorded anywhere I can read.
2. **What a shared-architecture cause would have to be**, since several different bodies are affected:
   the only SCAI-side mechanisms found that apply to every PTP camera and can reach 4 fps are the
   fixed retry delays (E7). Lock contention and the pipeline lose less than that, and the Remote API
   stack has none of these mechanisms. **If the slow models are on Remote API Wi-Fi, this mechanism
   cannot be the cause there; Wi-Fi bandwidth, the camera, or the phone would be.**
3. **A camera-side or phone-side common cause is not excluded**, and nothing measured here can exclude it.

## 7. Recommended architecture (design only; not implemented)

Goal: one engine, with camera behaviour **measured and learned per connection**, not hard-coded per model.

```
Sources (per transport)          Shared engine                         Presentation
PtpPullSource  (USB, PTP/IP) ─┐
RemoteApiPushSource           ├─► FrameIntake ─► Decoder ─► DisplayPublisher ─► Canvas
UvcSource                     ─┘       │                         ▲
                                       ▼ (async, conflated)      │
                                  AnalysisWorker (scopes/tools) ─┘ overlays published separately
LiveViewProfile (per connection) ◄── LiveViewTelemetry (always on: per-stage timings, codes, bytes, link)
```

1. **Adaptive pull scheduler (PTP).** Replace fixed 60/250 ms with: classify reply (frame / not-ready /
   busy / hard error); not-ready and busy retry after a few ms (adaptive, learned from the observed frame
   period), hard errors back off exponentially from a short base; pace to the smaller of camera rate and
   display need. Removes the 4-16 fps quantisation and the busy loop.
2. **Prioritised session access.** Live view lane has priority; housekeeping (property refresh, drain)
   runs in the gaps, driven by camera events; the full 0x9209 table is read only when a settings panel is
   open or an event says something changed. Removes the 5-40 % contention.
3. **Decouple analysis from display.** Publish the decoded frame immediately; run tools on a conflated
   worker at its own rate. Display fps then no longer depends on the tools or phone speed.
4. **`LiveViewProfile` from probing + measurement, not model names.** At connect: link kind (and USB speed
   inference), DeviceInfo/SDIO versions, supported live-view quality values (0xD26A, read-only until a
   report shows safe writes), first-N-frames size/rate/reply codes. The profile picks poll cadence,
   processing width, analysis throttle, and (Remote API) L vs M when measured bandwidth is the limit.
   A **verified-overrides table keyed by what the camera reports**, filled only from real exports.
5. **Self-diagnosing UI.** Always-on cheap telemetry classifies the limiting stage per connection
   (camera-bound / link-bound / lock-bound / retry-bound / phone-bound) and shows it in Diagnostics, so
   every model reports its own bottleneck. This is also how the comparison matrix gets filled.
6. **Remote API:** reuse frame buffers; keep push stream; adapt size to bandwidth.
7. **High-fps route:** guided HDMI→UVC (+ Wi-Fi control) or USB Streaming, documented formats only,
   after a real FX30 UVC test.

## 8. Priorities and expected effect

| # | Work | Expected effect | Evidence level |
|---|---|---|---|
| 0 | **Collect per-model reports** (below) | Replaces assumptions with numbers; no code | n/a |
| 1 | Adaptive pull scheduler (1.) | Removes a 4/16 fps ceiling **if** a camera triggers it; frees the camera's real rate (30 fps camera: 16→~30 in the model) | **Model-verified**; real trigger unknown |
| 2 | Prioritised access / event-driven refresh (2.) | +5 to +40 % during polls/capture | **Model-verified**; size on real bodies unknown |
| 3 | Decouple analysis (3.) | Display independent of tools; on a mid phone, 20-50 fps with all tools instead of the serial ceiling | **Estimate** (phone not measured) |
| 4 | Profile + telemetry (4., 5.) | Per-model correctness without hard-coding; fills the matrix | Design |
| 5 | Remote API buffers/size (6.) | Small; depends on Wi-Fi | Estimate |
| 6 | UVC/HDMI route (7.) | Documented formats, up to 1080p59.94 (USB 3 streaming) | Documented; untested in SCAI |

No fps target can be promised for PTP live view on any model: the ceiling is the camera's own frame period
and, over Wi-Fi, the link. The target is "SCAI never costs more than a few percent over the camera's rate".

### What to collect for the comparison (per model and connection)

For each body: **Connect → Info → Export diagnostics** after 30 s of live view, on the same phone, noting
**body, firmware, connection (USB cable type/Wi-Fi), phone**. Fields to compare: link line, live-view
*received* vs *displayed* fps, mean request time, lock wait, **not-OK codes**, non-JPEG count, JPEG size.
For Monitor+ (iOS only per its listing): same body and network, note its on-screen setting/fps on the same scene;
a different phone means the result is only indicative.

## 9. Test status

Full unit suite re-run after the test-only additions: **256 tests, 255 passed, 1 skipped by design, 0 failed** (the two benchmark tests have no assertions on fps; they only write reports). No app code changed.
