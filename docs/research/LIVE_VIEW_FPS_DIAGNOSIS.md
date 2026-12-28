# Live view ~4 FPS on the FX30: diagnosis (no app code changed)

Date: 2026-12-01. Version examined: 0.5.2-beta. **Status: diagnosis only; nothing in `app/src/main` was
modified.** Added test-only code: two delay hooks in `SimulatedSonyCamera` and
`LiveViewBottleneckBenchmark` (raw output: [LIVE_VIEW_BENCHMARK_OUTPUT.txt](LIVE_VIEW_BENCHMARK_OUTPUT.txt)).

## 0. Honest summary

* **The exact cause of the 4 FPS cannot be named from the evidence that exists.** No FX30 diagnostics
  report (Phase 0) has been captured: there is no measured request time, JPEG size, USB speed or
  lock-wait from the real camera. Anything more specific would be a guess.
* **What can be said with evidence:** 4 FPS = one live-view request cycle of **~250 ms**. SCAI's loop is
  strictly "request, wait, receive, request" (PTP allows one outstanding transaction), so
  `fps = 1 / (camera time per frame + transfer + SCAI overhead + time lost to other traffic)`.
  The benchmark below shows SCAI's own overhead is **~0.2 ms per frame** and the phone-side decode is
  **single-digit milliseconds**, so **neither the app's pipeline nor JPEG decoding can by itself produce a
  250 ms cycle**. The ~250 ms is spent waiting for the camera, on the link, or waiting for the session
  lock. Which one is exactly what the FX30 report distinguishes.
* **Defects found that do cost frames** (measured on a simulator, so the *size* of the loss on an FX30
  is unknown): lock contention with property polling (up to −40 % in the model), and an unpaced loop
  (CPU/GC waste, no fps cost).

## 1. Pipeline traced (source locations)

| Stage | Code | What happens | Measured / bound |
|---|---|---|---|
| Camera produces frame | FX30 | Unknown size/rate; handle `0xFFFFC002` | **Not measured** (needs FX30) |
| Request | `SonyPtpCamera.liveView()` `core/sony/SonyPtpCamera.kt:548-588` | `session.exclusive { GetObject 0xFFFFC002 }`, repeat immediately, no pacing | One outstanding request at a time (PTP) |
| Shared lock | `PtpSession.exclusive` `core/ptp/PtpSession.kt:17` | One `Mutex` for live view, `pollLoop` (`:592`, full table `0x9209` every 700 ms, `:708`), capture drain (120-250 ms), buttons | Model: see E4/E5 |
| USB/Wi-Fi receive | `UsbPtpTransport.exchange/readDataPhase` `core/ptp/UsbPtpTransport.kt:56-110`; `PtpIpTransport` | 512 KB bulk reads, framing, `ByteArraySink` (`PtpTransport.kt:26`) | USB link speed is only *inferred* from the endpoint packet size (Android has no speed API) |
| Buffer copy | `ByteArraySink.bytes()`, `JpegLocator.locate` | `ByteArrayOutputStream` growth + `toByteArray()` copy per frame | ~3 allocations of a frame size per frame |
| Decode | `MonitorPipeline.processJpeg` `core/live/MonitorPipeline.kt:138` | `decodeBounds` + `BitmapFactory.decodeByteArray` into a reused `inBitmap` | E1 |
| Process | `MonitorPipeline.analyse/transform` | Only when tools/LUT/scopes are on; at ≤ processing width | E6 (host) |
| Drop policy | `runJpeg`: `buffer(1).conflate()` | Newest frame wins, no latency build-up | Verified (E2: 93 % dropped when the camera is instantly fast) |
| Display | `MonitorScreen.kt:~432` `Canvas` draw-phase read of `frameState` | One bitmap draw per frame, no recomposition | **GPU/frame times not measured** (needs a device) |

The Info bar's "fps" is **displayed** frames/s, i.e. frames the pipeline published
(`LiveViewController.sample`, `domain/LiveViewController.kt:214`); *received* fps is separate and only in
the diagnostics report. Therefore "4 fps" alone does not say whether the phone or the camera is the
limit. The report's *received* value does.

## 2. Measurements (SCAI code; simulated camera; host JVM, **not** an FX30, **not** a phone)

Camera speed is an explicit **input** to the simulator (`liveFrameDelayMs`); these runs show how SCAI's
architecture responds to a camera of that speed. Nothing here is a camera measurement.

**E1: decode per frame (real `BitmapFactory`, host CPU):** 640×424 1.0 ms · 1024×680 2.5 ms ·
1920×1080 7.8 ms · 3840×2160 30 ms. A phone CPU is typically a small multiple slower, not 100×; decode
would need to be ~250 ms to explain 4 FPS, which would require a JPEG of tens of megapixels. **Phone
decode is not a plausible cause** (estimate; confirm with the report's decode ms).

**E2: overhead floor:** against an instantly answering camera the loop made **5,215 requests/s**, SCAI
displayed 385 fps, **93 % of frames dropped**, 47 GCs in 6 s. Per-request SCAI overhead **0.2 ms**.
This is defect F8 (no pacing): not an fps limit, a CPU/battery/GC waste.

**E3: response to camera frame time (poll every 700 ms):**

| Camera time/frame | Received = displayed fps | Mean request | Lock wait |
|---|---|---|---|
| 10 ms | 93.7 | 10.6 ms | 0.0 |
| 33 ms | 29.5 | 33.7 ms | 0.1 |
| 66 ms | 15.0 | 66.8 ms | 0.1 |
| 100 ms | 10.0 | 100.8 ms | 0.2 |
| 150 ms | 6.7 | 150.8 ms | 0.2 |
| **250 ms** | **4.0** | 250.7 ms | 0.2 |

→ **SCAI adds ~0.7 ms and drops nothing; the loop's fps is the camera's frame time.** A camera taking
250 ms per `GetObject` reproduces exactly "4 fps", with 0 % drops and ~0 lock wait.

**E4/E5: property-poll contention at a 33 ms camera:**

| One `0x9209` table read takes | poll every 700 ms (default) | poll every 120 ms (capture drain) |
|---|---|---|
| 0 ms | 29.3 fps | |
| 40 ms | 28.0 fps (lock wait 1.8 ms) | 22.7 fps |
| 100 ms | 25.5 fps (4.7 ms) | 16.8 fps |
| 250 ms | 21.8 fps (10.5 ms) | |
| 500 ms | 17.2 fps (22.8 ms) | |

→ Contention is real and architectural (F2). It costs **5-40 %** depending on how long the FX30's table
read takes (unknown; the per-operation statistics in the report give it). It cannot turn 30 fps into 4 fps
unless a table read takes seconds; it can, however, turn a 10-12 fps camera into ~6-8 fps.

**E6:** tools on vs off made no difference at a 33 ms camera on the host (both 29.5 fps, 0 % drops).
Phone numbers unmeasured.

## 3. Where could 4 FPS come from? Classification

| Candidate | Verdict | Basis |
|---|---|---|
| Phone JPEG decode | **Unlikely** (est.) | E1: 1-8 ms host for ≤ 2 MP |
| Image processing (scopes, zebra…) | **Unlikely at default** (est.) | Off by default; conflated, so it drops frames rather than slowing the camera loop |
| Rendering/UI | **Unlikely, unmeasured** | Single bitmap draw in the draw phase; GPU time not measured |
| SCAI loop/transport software | **Excluded as sole cause** | 0.2 ms/request overhead (E2) |
| USB bandwidth | **Unlikely** (arithmetic) | 4 fps is 0.5 MB/s for the E-sized frame; USB 2.0 High Speed bulk moves tens of MB/s. Only a multi-MB frame at high rate would strain USB 2.0 (E1 column: 4K-class frame at 30 fps = 41 MB/s) |
| Android USB implementation | **Unconfirmed** | Synchronous `bulkTransfer` with 512 KB buffers is standard; a per-call stall cannot be ruled out without per-request timings from the device |
| Lock contention with polls/drain | **Real but partial** | E4/E5 |
| Sony camera/protocol | **Most likely, unconfirmed** | The loop's fps equals the camera's per-frame answer time (E3). A user report of ~10 Hz preview on an A7S via libgphoto2 exists ([support thread](https://sourceforge.net/p/gphoto/support-requests/153), anecdotal, other model). **No Sony page read gives PTP live-view size or rate** |
| Camera not in live-view / wrong mode | **Possible** | 0xD221 (live-view status) is read but never checked; non-JPEG replies would show in the report as "non-JPEG n" |

**Unresolved causes (evidence insufficient): FX30 camera-side frame time, FX30 live-view frame size,
actual USB speed (can SCAI infer 1024 B = SuperSpeed only when the camera is plugged into a USB 3 port
with a USB 3 cable), the real duration of an FX30 `0x9209` table read.** All four are in the Phase 0
diagnostics report; SCAI 0.5.1+ prints them.

## 4. Sony documentation versus implementation

* PTP "Remote Shooting" live view (what SCAI uses) is **not** USB Streaming and **not** UVC. USB
  Streaming is a separate USB Connection Mode that exposes the camera as a UVC video device and **disables
  Remote Shooting, network and Bluetooth** (V11); on USB 2.0 it is fixed at 720p29.97/25p (V10). HDMI
  output + a UVC capture device is Sony's own pattern for monitoring, with remote control over Wi-Fi/USB
  (V19: "For UVC output, remote control is not supported", "For HDMI output, remote control is
  supported"). The three are different pipes with different capabilities; they are not interchangeable.
* Sony publishes **no** PTP live-view frame size/rate in any page that could be read (unverified table
  in RESEARCH_LIMITATIONS). SCAI's "~VGA-XGA" wording is unsourced.
* Sony's USB Streaming **does** document video formats up to 1080p59.94 on USB 3 (4K 14.99p), MJPEG or
  YUV420 (V9). That is the only *documented* high-frame-rate route over the camera's USB-C.

## 5. Recommended fixes ranked by impact, and expected FPS

"Verified" = measured with the simulator model only; no FX30 result exists. Estimates are labelled.

| # | Fix | Effect on FPS | Status |
|---|---|---|---|
| 1 | **Capture the Phase 0 FX30 report** (no code): gives request time, size, link speed, lock wait, non-JPEG count | none; it decides everything below | Needs the user, 5 min |
| 2 | **Live view gets priority; polls not during live view** (event-driven property refresh, drain on events/slower cadence; Correction Plan Phase 5/F2) | Recovers the contention loss: **+0 % to +70 %** of the current rate depending on table-read time (model E4/E5: e.g. 17→29 fps at a 500 ms read). If the camera itself takes 250 ms, **no gain** | Model verified; FX30 effect **estimate** |
| 3 | **Pace the loop / fix the non-JPEG busy loop** (F3/F8) | No fps gain; removes 5,000 req/s spin, GC and heat risk when a camera answers quickly with stale data | Model verified |
| 4 | **Try the camera's live-view quality setting 0xD26A** if the report shows the camera offers more than one value | Unknown: a smaller frame only helps if frame time scales with size. Never tested | **Unverified**, depends on the report |
| 5 | Remove the extra frame copies in `ByteArraySink` | < 1 ms/frame, less GC | Low; est. |
| 6 | **Alternative architecture for high fps:** HDMI→UVC capture device (SCAI already has the UVC path; control over Wi-Fi/USB) or USB Streaming (no control) | Limited by the capture device / Sony's documented modes: **up to 1080p59.94 documented** on USB 3 for USB Streaming; UVC from HDMI is as fast as the capture device. SCAI's UVC path has **never been tested with an FX30** | Documented capability; SCAI path untested |

### Realistic targets (nothing promised beyond what a mode can deliver)

* **PTP live view over USB or Wi-Fi: no number can be promised.** The ceiling is `1 / FX30 per-frame
  time`. Until the FX30 report exists the target is "SCAI never loses more than ~5 % to its own
  overhead/contention", not an absolute fps. If the FX30 answers in ~100 ms the ceiling is ~10 fps; if
  ~33 ms, ~30 fps; if ~250 ms, 4 fps whatever SCAI does.
* **USB Streaming (UVC), no control:** up to the documented formats (1080p59.94 on USB 3; 720p29.97 on USB 2);
  untested in SCAI with the FX30.
* **HDMI + capture device + Wi-Fi control:** capture-device dependent; untested.

## 6. What to do next (needs your approval)

1. On the FX30: Remote Shooting mode, USB 3 cable, run live view 30 s, **Connect → Info → Export diagnostics**.
2. Send the report: it will say which row of §3 is the cause.
3. Then implement #2 and #3 (certain defects), and #4/#6 only if the report supports them.

No claim here is hardware-verified. Test totals and lint are unchanged by this work (test-only additions).
