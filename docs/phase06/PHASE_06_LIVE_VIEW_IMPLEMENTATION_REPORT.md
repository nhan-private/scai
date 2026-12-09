# Phase 06 live view implementation report

**Scope:** the high-performance live view engine (Phase 04 work packages WP1, WP4-lite and WP5, plus one WP9 fix).

**Status:** implemented and measured with SCAI's real code against a scripted camera simulator on the build host.

**Hardware:** nothing in this report was measured on a camera or a phone. Every hardware result is **NOT VERIFIED**. No camera or phone was reachable from this environment: `list_computer_folders` was empty.

Labels used throughout:
- **[SIM]**: measured by running SCAI's code against the simulator on the host JVM.
- **[CODE]**: read from source.
- **[EST]**: estimate.
- **[NV]**: not verified on hardware.

Companion reports:
- [performance benchmarks](PHASE_06_PERFORMANCE_BENCHMARKS.md)
- [camera compatibility](PHASE_06_CAMERA_COMPATIBILITY_RESULTS.md)
- [tests](PHASE_06_TEST_RESULTS.md)
- [known issues](PHASE_06_KNOWN_ISSUES.md)
- [build](PHASE_06_BUILD_REPORT.md)
- [handoff](PHASE_06_NEXT_PHASE_HANDOFF.md)
- [root-cause analysis](PHASE_06_ROOT_CAUSE_ANALYSIS.md)
- [FX30 hardware test procedure](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md)

## 1. The 4 fps problem: what was found

### 1.1 Investigation before any change (P6-0)

**What was read [CODE]:**
- The PTP live-view loop in `SonyPtpCamera.liveView()`. It is shared by USB and Wi-Fi PTP/IP, so it covers every Sony PTP body.
- `MonitorPipeline`, `LiveViewController` and the Compose monitor.
- The Phase 04 design.
- The Phase 05 telemetry.

**What was built:** a new benchmark, `LiveViewEngineBenchmark`.
- It drives the real `SonyPtpCamera` + `MonitorPipeline` over a real PTP/IP socket against `SimulatedSonyCamera`.
- It runs 11 scripted camera behaviours (L1–L11).
- For each it measures:
  - camera-served, requested, received and displayed rates;
  - drop share;
  - frame latency p50/p95;
  - SCAI's CPU and allocation rate;
  - GC count and time;
  - property polls;
  - bitmap count.

**Findings at baseline [SIM]** (see the benchmarks report for the full table):

| # | Finding | Evidence [SIM] | Effect |
|---|---|---|---|
| F1 | After any not-OK reply other than DeviceBusy, the loop waited a fixed **250 ms** | Camera making 30 fps (or 15 fps) and answering early requests with 0x2002 → **exactly 4.0 fps** (L4, L5) | Matches the 4 fps seen on several bodies. It also explains why the rate did not depend on the model |
| F2 | After DeviceBusy, a fixed 60 ms wait | 30 fps camera → 16.2 fps (L3) | Halves the rate of bodies that answer Busy |
| F3 | An OK reply without a JPEG, or a repeated frame, was retried with **no wait** | 7,876 req/s and 176 % CPU (duplicate, L6); 21,409 req/s (no JPEG, L7); 1.9 GB/s allocation | Busy loop: battery, heat, USB/Wi-Fi saturation; repeated frames were decoded again |
| F4 | Every property-changed event triggered a full 0x9209 table read | 100 ms table reads + one event per 100 ms → **7.4 fps**, lock wait 98.8 ms per frame (L9) | Live view starves while the camera reports changes (e.g. exposure moving) |
| F5 | A new receive array (`ByteArrayOutputStream` + `toByteArray`) for every reply | 7.2 MB/s allocation at 30 fps (L2) | GC churn on phones |
| F6 | Scopes ran on the frame thread before publishing; the vectorscope allocated a `Pair` per sampled pixel | Tools-on latency p50 12.7 ms vs 3.3 ms without tools; 52 MB/s allocation (L10) | Added latency and GC pressure with monitoring tools on |
| F7 | `LiveViewController` never reset its failure counter after a successful recovery | [CODE] | 5 interruptions spread over a long session ended live view for good |

**Conclusion of the investigation:**
- F1 alone reproduces the reported symptom exactly: 4 fps, independent of the camera model.
- It is a SCAI scheduling defect, not a camera or protocol limit.
- **The simulator shows that F1 *can* cause 4 fps. It cannot prove that the user's bodies answer early requests with a non-Busy code. [NV]**
- The new telemetry fields (§4) report this directly from the hardware:
  - the reply classes;
  - `loop.not_ok`;
  - `loop.retry_wait_share`;
  - `loop.frame_period_ms`.

### 1.2 Was the architecture suitable?

Yes. Every bottleneck found was inside one component's policy, not in the structure:
- the PTP live-view loop;
- the property poll loop;
- the pipeline hand-offs.

The Phase 04 architecture (pull scheduler → mailbox → decoder → presenter, with analysis separate) was implemented incrementally in the existing modules. No major architectural change was needed, so none is proposed.

## 2. What was implemented

| Step | Commit | Design ref | Change |
|---|---|---|---|
| P6-0 | `40252c4` | testing strategy §4 | Simulator hooks (duplicate / no-JPEG replies, unique frames, event storm, request counter) and `LiveViewEngineBenchmark`; baseline saved |
| P6-1 | `0a4bce8` | §7.1, §7.2, §10 (WP1) | Adaptive pull scheduler + reply classifier (F1–F3) |
| P6-2 | this phase's final commit | §5 lanes, D3 default (WP4-lite) | Property-refresh coalescing during live view (F4) |
| P6-3 | same | §4 rules 1–2, §6, §8 (WP5) | Receive-buffer pool, release-on-drop mailbox, scopes off the frame thread, SOF-header sizing, allocation-free vectorscope, fewer recompositions (F5, F6) |
| P6-4 | same | §9 T-LV-9 (WP9 fix) | Recovery budget reset (F7), telemetry fields, reports |
| P6-5 | `a4e4667` + 1 (continuation) | §4, §6, §8; WP6 (Remote API part) | USB transport hardening (P6-B8, P6-B9), two-band overlay pass, `prepareToDraw`, Remote API pooled receive + loop counters, push-stream classification; [root-cause analysis](PHASE_06_ROOT_CAUSE_ANALYSIS.md) and [FX30 hardware procedure](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md) |

### A/B. Camera communication and non-blocking reception: `PtpPullScheduler` (new) + `SonyPtpCamera.liveView()`

**Reply classes.** Every GetObject(0xFFFFC002) reply is put into one class:
- `FRAME_NEW`
- `FRAME_DUP`: same `FrameFingerprint`, i.e. length + CRC32 of the first and last 256 JPEG bytes.
- `NO_JPEG`
- `BUSY`
- `NOT_READY`: any other not-OK code.
- `HARD`: exception, or session not open.

**Learning the frame period.** The scheduler learns the camera's frame period `tcam` from the interval between `FRAME_NEW` replies, using an EWMA with α 0.2 and limits of 0.5–1000 ms.

**Waits after an empty reply:**
- The first wait aims at 95 % of `tcam` after the last new frame.
- After that, waits double from 2 ms, capped at `tcam/2` (4–50 ms).
- With no new frame for 2 s, the camera is treated as idle and probed every 250 ms.
- `HARD` replies back off 100 → 1600 ms. The stream ends after 5 in a row, or at once if the transport is closed. `LiveViewController` then recovers.

**Request spacing.** Requests are spaced at least 5 ms apart, so at most 200 requests/s.

**No fixed per-code waits.** A body that answers Busy and one that answers 0x2002 are treated the same way. Nothing is keyed to a model.

**Repeated frames:**
- They are not passed on for decoding.
- A static picture is still re-shown every 250 ms, so health does not report a stall.

**Threading.** The loop still runs on `Dispatchers.IO`, inside the existing session lock (`session.exclusive`).
- The dedicated `ptp-io` thread and the transaction arbiter of the design (WP3) were **not** built.
- Measurements did not show lock contention except from property reads, which P6-2 handles. See §5.

### Property traffic during live view: `SonyPtpCamera.pollLoop()`

While a live-view stream is running:
- **Event-driven refreshes are coalesced.** They run at most once per `max(300 ms, 3 × last table-read time)`, so a full 0x9209 read holds the session at most about 25 % of the time.
- **The backup poll slows from 0.7 s to 2 s.** This is decision D3's default ("events + 2 s backup poll").
- **User actions are never delayed.** Half-press, REC start and REC stop set an urgent flag that bypasses coalescing.
- **`setProperty` is unchanged:** it still reads back immediately.

Outside live view nothing changed.

### C. Buffer management: `FrameBufferPool` (new)

**Receiving:**
- The PTP data phase is written straight into a pooled array (`Lease` implements `PtpDataSink`).
- There is no `ByteArrayOutputStream` and no `toByteArray` copy.
- Arrays start at 256 KB and grow on demand.

**Ownership rules:**
- The receive loop owns a lease until it calls `emit`.
- After that, the pipeline owns it until the frame is decoded or dropped.
- `release()` is idempotent per lease, so a repeated release can never give one array to two owners.
- `write` after `release` throws.

**Graceful fallback.**
- A consumer that never releases (another code path, a test) is safe: the pool allocates a new array.
- The pool never blocks and never runs dry.
- It keeps at most 4 arrays.

**Lifetime.** One pool per live-view stream; it is garbage-collected when the stream ends.

**Remote API.** Frames arrive unpooled: `LiveFrame.release` is a no-op there.

### E/F. Scheduling and latest-frame rendering: `MonitorPipeline.runJpeg`

**Mailbox.**
- `buffer(1).conflate()` was replaced by an explicit one-slot conflated `Channel`.
- Its `onUndeliveredElement` releases every frame it replaces or drops.
- Every frame is released exactly once, whether decoded, replaced or left over at cancellation. Tests: `LiveViewHandoffTest`.

**No hidden queue.** `source.buffer(0)` removes the 64-element queue that `flowOn(IO)` would otherwise put between the camera loop and the mailbox.

**Errors.** A source failure is still rethrown to `LiveViewController` after all frames are released. This is what drives recovery.

### D. JPEG decoding

**Frame size.** The size now comes from the JPEG SOF header (`JpegInfo.dimensions`, a few bytes). The bounds-only `BitmapFactory` decode is kept as a fallback for unusual JPEGs.

**Decoding.** Still `BitmapFactory` into the existing 3-bitmap `inBitmap` ring at **full resolution** (`ARGB_8888`).

**`inSampleSize` deliberately not used.**
- The pipeline does not know the view size.
- Down-sampling would lower image quality to raise a number, which the phase brief forbids.

### G/H. Processing and display: present before analyse

**Frame thread** (decode coroutine). It does only what must match the picture:
- decode;
- LUT / log conversion;
- per-pixel display effects: zebra, peaking, false colour. These stay on the frame thread so they are never offset from the picture.

Then it publishes.

**Scope worker** (`Dispatchers.Default`, one loop at a time).
- It runs:
  - luma and RGB histograms;
  - waveform and RGB parade;
  - vectorscope;
  - exposure meter.
- Input is a copy of the processing-size pixels.
- If the worker is busy, that frame's scopes are skipped and counted.
- Each published frame carries the newest finished scopes, so scopes may lag the picture by about one frame. This is accepted in design §4 rule 2.
- Scopes switched off are never shown stale.

**Deviation from design §4 rule 2.** The design allowed overlays (zebra/peaking) to lag one frame on the CPU path until the GPU path exists. SCAI instead keeps them in step with the picture: lagging peaking would visibly trail moving edges. Only scopes moved off the frame thread.

**Vectorscope allocation.** The vectorscope no longer creates a `Pair` of boxed `Integer`s per sampled pixel. That was about 2.4 MB of garbage per analysed frame at 960 px. The output is identical (`MonitoringAccuracyTest` passes).

**Compose.**
- `ScopesDock` and `EvReadout` read scopes through `derivedStateOf`.
- They now recompose when a new scope result (or a new 0.1 EV value) arrives, not on every frame.
- The picture itself was already drawn in the draw phase without recomposition [CODE]. No layout, style or behaviour of the UI changed.

**GPU (AGSL) path: not built.**
- The design restricts it to API 33+.
- It can't be verified here: shader output can't be checked on the host JVM, and there is no phone.
- After this phase, effects no longer block the camera link or decoding of the next frame:
  - the mailbox keeps the camera loop independent;
  - scopes run on their own worker.
- On the host the frame-thread analysis stage is now the largest per-frame cost with tools on (≈ 9 ms at 960 px including down-scale and pixel copies; the per-pixel tools are ≈ 2 ms of it) [SIM]. On a phone it is likely several times larger [EST]. It is the first candidate for the GPU path. See handoff.

### I. Interruption and recovery

**Within a stream:** `HARD` replies are retried with back-off; transport loss ends the stream at once.

**Across streams:** `LiveViewController` restarts the stream up to 5 times with 0.8 s × attempt delay (unchanged).
- **Fix (F7):** a restarted stream that delivered ≥ 10 frames resets the counter. Interruptions spread over a long session no longer use up the budget. Test T-LV-9.

**Session loss:** clears the image (unchanged, tested).

### Monitoring-feature readiness (brief §7)

| Feature | Where it runs now | Blocks incoming frames? |
|---|---|---|
| Focus peaking, zebra, false colour | Frame thread, processing resolution | No: the camera loop is decoupled by the mailbox; adds frame latency only |
| Histogram, RGB histogram, waveform/parade, vectorscope, exposure | Scope worker | No; skipped when busy |
| LUT preview / log → Rec.709 | Frame thread (must match the picture) | No (latency only) |
| Frame guides, image overlay, anamorphic desqueeze, digital zoom, rotation/flip | Compose draw (geometry only) | No: unchanged, not per-pixel |

### P6-5: software-level continuation (no hardware)

After the first Phase 06 report the user asked to continue all work possible without a camera. P6-5 audited the remaining paths (USB transport, overlay pass, display hand-off, Remote API) and fixed what the code and tests showed.

**USB transport (`UsbPtpTransport`)** [CODE, tests]
- **Merged response (P6-B8).** USB ends a bulk transfer with a short packet. When a data phase is an exact multiple of the packet size and the device sends no zero-length packet, the RESPONSE container continues in the same transfer. The old reader kept only the announced data length and threw the rest away. The response was lost, the next read waited for the full timeout (3 s in live view), and the session then resynchronised.
  - Now the bytes after the data phase (at most 1024) are kept and returned by the next container read.
  - The count is shown in the link info: `responses merged into data transfers: N`.
  - The new test covers six payload sizes including packet-aligned ones; it fails on the old code with "USB read timed out or failed".
  - Whether Sony bodies omit the zero-length packet is **NOT VERIFIED**. If one does, about 1 in 512 frame sizes is packet-aligned on USB 2.0 [EST], so the old code would have frozen for 3 s at irregular intervals.
- **Empty-read spin (P6-B9).** Zero-length reads during a known-length data phase were retried forever. Now 16 consecutive empty reads fail the transaction and the normal recovery runs. The new test hangs on the old code.

**Overlay pass on two threads** (`FrameAnalyzer`, `MonitorTools`) [SIM]
- Luma, zebra, peaking and false colour now have row-range variants. On phones with ≥ 4 cores, the frame thread computes the top half and one helper thread (`lv-overlay`, daemon) the bottom half, then they join. Below 96 rows, or on smaller phones, it runs as one band as before.
- Peaking reads neighbouring luma rows, so luma for the whole frame is finished before any overlay band starts (two phases).
- **Output is identical** to the one-band pass (`MonitoringPerformanceTest.overlayPassOnTwoBands`, pixel-exact).
- Host time for the overlay pass, 960 px: about 2.1 → 1.4 ms [SIM]. End to end (L10 latency) the saving is within this host's noise over three runs, because the down-scale and pixel copies around it are unchanged (benchmarks §5b). On a phone the effect depends on its cores [NV].
- Overlays still run before the frame is shown, so they stay in step with the picture (design deviation explained above).

**Display hand-off** (`MonitorPipeline.publish`)
- `Bitmap.prepareToDraw()` is called on the frame thread for the picture and overlays before publishing. On Android this starts the GPU texture upload off the UI thread. The effect cannot be measured on the host [NV]; it changes no pixels.

**Remote API live view** (`RemoteApiCamera`, `RemoteApiClient`, `FrameBufferPool`) [SIM]
- Receive buffers now come from `FrameBufferPool` (`Lease.ensureCapacity` grows a pooled array when a frame is larger). The lease is released by the final consumer, as on the PTP path. Info packets and non-JPEG packets release it at once.
- `LiveViewMetrics("Remote API live view", pushed = true)` records the wait for each packet, reply classes and frames. Remote API sessions now fill `loop.*` in the export (closes the Remote API part of K-3 and P6-K6).
- Test: 5 frames through the real stream parser use at most 3 arrays.

**Classifier for pushed streams** (`LimitingStageClassifier`)
- On a pushed stream, "transaction" time is the wait for the camera's next packet. Without a change, a camera pushing 10 fps would have been labelled TRANSFER_BOUND. Now such a stream is CAMERA_BOUND with the reason "camera or network pace". New export field `loop.pushed_stream`.

**Audited, no change needed** [CODE]
- PTP/IP (`PtpIpTransport`): reads into the caller's sink in large chunks, `tcpNoDelay` on both sockets; no equivalent of the USB merge problem because TCP is a byte stream with explicit lengths.
- Compose display: the picture is drawn in the draw phase from one `StateFlow`; no recomposition per frame (P6-3).
- Decode: full-resolution `BitmapFactory` into the `inBitmap` ring. Host stage timings for a 1024×680 frame: decode ≈ 1.0 ms, downscale to 960 px ≈ 1.2 ms, `getPixels` ≈ 1.5 ms, `setPixels` ≈ 0.4 ms [SIM, single probe run, host JVM]. None of these limits a 30 fps stream on the host; phone values are [NV].

**Not built, with reasons**
- **GPU (AGSL) effects.** Still the main remaining lever for tools-on latency on a phone. Not built because shader output cannot be checked on the host JVM and no phone is available; an untested shader would risk a runtime failure on the user's device. The CPU path remains, now on two threads.
- **Dedicated `ptp-io` thread / arbiter (WP3).** No measured lock contention apart from property reads (handled in P6-2).

## 3. Multi-camera design

**No model, firmware or body-specific timing was added.**
- The scheduler learns each camera's frame period and reply pattern at run time. It treats Busy and other not-ready codes alike.
- So a 15 fps body, a 30 fps body or one that answers early requests differently all get paced to their own rate.

**Unchanged:**
- Capability detection and adapter selection from Phase 05.
- Remote API (HTTP stream) and UVC sources: they go through the same mailbox and pipeline.

**Not claimed:** any per-body frame rate. See the [compatibility results](PHASE_06_CAMERA_COMPATIBILITY_RESULTS.md).

## 4. Telemetry added (export v2 fields)

| Field | Meaning |
|---|---|
| `loop.reply.frame_new`, `.frame_dup`, `.no_jpeg`, `.busy`, `.not_ready`, `.hard` | Reply counts per class |
| `loop.frame_period_ms` | Learned camera frame period |
| `loop.pacing_wait_share` | Share of loop time spent in the 5 ms spacing |
| `loop.property_reads`, `loop.property_read_share`, `loop.property_refreshes_coalesced` | Property-table reads during live view and their cost |
| `loop.receive_buffers_allocated`, `loop.receive_buffers_reused` | Pool behaviour (flat allocation = reuse works) |

**Pipeline counters** (diagnostics and benchmarks): `mailboxDrops`, `scopeRuns`, `scopeSkips`, `lastScopeMillis`.

**Classifier.** A loop whose retry waits stay within one learned frame period now counts as **CAMERA_BOUND**, not RETRY_BOUND.

## 5. Work not done, with reasons

| Item | Reason |
|---|---|
| Dedicated `ptp-io` thread + transaction arbiter (WP3) | No measured contention left apart from property reads, which P6-2 handles. Arbiter lanes change capture timing and need hardware to verify; deferred |
| GPU (AGSL) effects (WP10) | Cannot be verified here; effects no longer block the pipeline. First candidate for Phase 07 with a phone |
| Adaptive resolution / `inSampleSize` | Would reduce image quality; the brief forbids it without need. No evidence that decode limits fps (1024×680 decode 2.2 ms on host) |
| UVC request-loop counters (K-3, UVC part) | UVC frames come from Android's camera stack; there is no request loop to count. Pipeline counters apply |
| Monitor+ comparison | Needs the user's phone, camera and Monitor+ (H14). **NOT VERIFIED** |

## 6. Changed source files

**Main**

| File | Change |
|---|---|
| `core/live/PtpPullScheduler.kt` (new) | Reply classes, fingerprint, adaptive scheduler |
| `core/live/FrameBufferPool.kt` (new) | Pooled receive buffers |
| `core/sony/SonyPtpCamera.kt` | Live loop rewritten on the scheduler and pool; live-aware property refresh coalescing |
| `core/live/MonitorPipeline.kt` | Mailbox with release-on-drop, scope worker, SOF sizing, counters |
| `core/analysis/FrameAnalyzer.kt` | Separate overlay / scope passes |
| `core/analysis/MonitorTools.kt` | Allocation-free vectorscope and waveform column map |
| `core/camera/CameraSession.kt` | `LiveFrame.release()` (optional; default no-op) |
| `core/live/LiveViewMetrics.kt`, `LiveViewCounters.kt`, `core/diag/Telemetry.kt` | New counters, export fields, classifier rule |
| `domain/LiveViewController.kt` | Recovery-budget reset; corrected STALL_MS comment |
| `ui/screens/MonitorScreen.kt` | `derivedStateOf` reads for scopes and EV readout (no visual change) |
| `core/ptp/UsbPtpTransport.kt` (P6-5) | Keeps a response merged into the data transfer; fails after 16 empty reads; merged count in link info |
| `core/analysis/FrameAnalyzer.kt`, `MonitorTools.kt` (P6-5) | Row-range variants; two-band overlay pass with an optional helper thread |
| `core/live/MonitorPipeline.kt` (P6-5) | Creates the `lv-overlay` helper on ≥ 4-core phones; `prepareToDraw()` before publish |
| `core/live/FrameBufferPool.kt` (P6-5) | `Lease.ensureCapacity` |
| `core/remoteapi/RemoteApiCamera.kt`, `RemoteApiClient.kt` (P6-5) | Pooled receive, loop counters, parser with an allocator callback |
| `core/live/LiveViewMetrics.kt`, `LiveViewCounters.kt`, `core/diag/Telemetry.kt` (P6-5) | Label and `pushed` flag; `loop.pushed_stream`; push-stream classifier rule |

**Tests:** see the [test results](PHASE_06_TEST_RESULTS.md).
