# Phase 06 performance benchmarks

**Every number in this report is a simulator measurement [SIM]:**
- SCAI's real live-view code (`SonyPtpCamera` → PTP/IP socket → `MonitorPipeline`, with real `BitmapFactory` JPEG decoding) runs against `SimulatedSonyCamera` on the build host.
- Host: Linux container, 4 cores, amd64, JVM 17, Robolectric 4.16 native graphics.
- The camera's behaviour is an **input** to each scenario, not a measurement of any Sony body.
- Host CPU times are not phone CPU times.

**No FPS figure here is a claim about a real camera, phone or Monitor+.** Hardware results are in §6 and are all **NOT VERIFIED**.

**Raw outputs**, committed under [`benchmarks/`](benchmarks/):
- `engine-0-baseline.txt`: before Phase 06.
- `engine-1-scheduler.txt`: after P6-1.
- `engine-2-property-coalescing.txt`: after P6-2.
- `engine-3-pipeline.txt`: after P6-3 (first Phase 06 report).
- `engine-4-p65.txt`, `engine-4-p65-run2.txt`, `engine-4-p65-run3.txt`: after P6-5 (continuation), three independent runs of the same code to show run-to-run variation.
- `bottleneck-0-baseline.txt`, `bottleneck-1-scheduler.txt`, `bottleneck-3-final.txt`: the older E1–E7 benchmark (`LiveViewBottleneckBenchmark`).

## 1. Method

**`LiveViewEngineBenchmark`** (`app/src/test/.../core/sony/`):
- **Frame:** 1024×680 JPEG of 119,131 bytes, made unique per served frame (a 4-byte COM segment), as sensor noise makes real frames differ.
- **Timing:** 1.5 s warm-up, then 5 s of measurement per scenario.

**Measured columns**, each measured separately:
- **served/s:** frames the simulated camera produced and sent.
- **requests/s:** GetObject requests SCAI sent.
- **received/s:** frames reaching the pipeline.
- **displayed/s:** frames published to the display `StateFlow`.
- **drop:** 1 − displayed/received.
- **latency p50/p95:** from frame arrival (`receivedNanos`) to publish, observed by a collector of the display flow.
- **client CPU, alloc MB/s:** `ThreadMXBean` CPU time and allocated bytes of SCAI's coroutine/worker threads only. The simulator runs on its own threads and is excluded.
- **GC:** count and time over the window (whole JVM).
- **polls/s:** full property-table reads.
- **bitmaps:** bitmap allocations since start.
- **receive buffers, mailbox drops, scope runs/skips:** pool and pipeline counters (final run only).

**Not measurable here:**
- **Source frame rate of a real camera.** In the simulator it is the "served" input.
- **USB negotiated speed / throughput.** The simulator uses PTP/IP over loopback. The app records the USB endpoint packet size on hardware (Phase 01 diagnostics).
- **Display (vsync) rate and glass-to-glass latency.** These need a phone.
- **Phone memory.** Bitmap and buffer counts are measured; heap size is not meaningful on the host.

## 2. Before / after: all scenarios

| ID | Scripted camera behaviour | Baseline: displayed/s · requests/s | Final: displayed/s · requests/s |
|---|---|---|---|
| L1 | Instant camera (no delay) | 355 · 3,185 (89 % dropped) | 180 · 180 (0 % dropped) |
| L2 | Blocking 33 ms per GetObject | 29.6 · 29.4 | 29.8 · 29.8 |
| L3 | New frame / 33 ms; early → DeviceBusy | **16.2** · 32.4 | **28.8** · 65.6 |
| L4 | New frame / 33 ms; early → 0x2002 | **4.0** · 8.0 | **28.8** · 65.2 |
| L5 | New frame / 66 ms; early → 0x2002 | **4.0** · 8.0 | **14.8** · 58.6 |
| L6 | New frame / 33 ms; early → repeat of last frame | 427 decodes of 30.2 unique · **7,876** | 28.8 · 65.8 |
| L7 | New frame / 33 ms; early → OK without JPEG | 30.2 · **21,409** | 28.6 · 65.6 |
| L8 | Blocking 33 ms + 100 ms table reads, poll 700 ms | 25.6 · 25.6 | 28.6 · 28.6 |
| L9 | L8 + a property event every 100 ms | **7.4** · 7.4 | **23.2** · 23.4 |
| L10 | Blocking 33 ms, all tools + scopes on | 29.6 · 29.8 | 29.4 · 29.6 |
| L11 | Instant camera, all tools + scopes on | 80.6 · 3,833 | 114 · 179 |

**Reading the table:**
- **L4/L5:** the scheduler fix.
  - The baseline's fixed 250 ms back-off after a non-Busy not-ready reply gave **exactly 4.0 fps whatever the camera produced**. This is the reported symptom.
  - Final: 28.8 of 30 and 14.8 of 15.
- **L1, L6, L7:** busy loops removed. In L6 the baseline decoded the same picture 14× per unique frame.
- **L1:** the final 180/s is the simulator's own maximum over loopback, not a limit SCAI sets. Requests equal frames, so nothing is wasted.

## 3. Latency, CPU, memory and GC

| ID | Latency p50 / p95 ms (baseline → final) | SCAI CPU % | Alloc MB/s | GC count (time) in 5 s |
|---|---|---|---|---|
| L1 | 3.2 / 4.3 → 2.5 / 3.8 | 155 → 54 | 764.9 → **0.8** | 34 (105 ms) → 6 (20 ms) |
| L2 | 3.3 / 4.1 → 2.5 / 3.5 | 11 → 9 | 7.2 → **0.1** | 0 → 1 (4 ms) |
| L4 | 2.5 / 3.3 → 3.1 / 3.6 | 2 → 11 | 1.1 → 0.2 | 0 → 2 (7 ms) |
| L6 | 2.4 / 3.4 → 2.6 / 3.5 | 176 → 10 | 1,893 → 0.2 | 29 (64 ms) → 0 |
| L7 | 2.5 / 3.6 → 2.5 / 3.3 | 63 → 9 | 31.0 → 0.2 | 1 (3 ms) → 1 (5 ms) |
| L9 | 2.5 / 3.3 → 2.6 / 3.8 | 3 → 8 | 2.3 → 0.2 | 0 → 0 |
| L10 (tools on) | **12.7 / 15.6 → 9.1 / 13.7** | 40 → 38 | **52.1 → 0.1** | 0 → 0 (5 in 5 s at P6-2) |
| L11 (tools on) | 11.9 / 16.1 → 11.8 / 14.7 | 151 → 139 | 1,041 → 0.6 | 42 (114 ms) → 8 (33 ms) |

**Notes:**
- **L4 CPU** rises from 2 % to 11 % because SCAI now handles 7× more frames per second.
- **Small GC counts** (0–8) are whole-JVM and include Robolectric and the simulator, so single-digit differences are noise.
- **Latency** here is SCAI's processing latency only: arrival → publish. It excludes the camera's capture and encode, the transfer, and display composition, all of which are hardware-dependent and **NOT VERIFIED**.

## 4. Per-step effect

Displayed frames/s for the key scenarios after each step:

| Step | L4 (0x2002) | L3 (Busy) | L9 (event storm) | L10 latency p50 | L2 alloc MB/s |
|---|---|---|---|---|---|
| P6-0 baseline | 4.0 | 16.2 | 7.4 | 12.7 ms | 7.2 |
| P6-1 scheduler | 28.8 | 28.8 | 7.4 | 10.9 ms | 7.3 |
| P6-2 property coalescing | 28.6 | 28.6 | 22.8 | 13.9 ms | 7.2 |
| P6-3 pipeline (final) | 28.8 | 28.8 | 23.2 | 9.1 ms | 0.1 |

**L9 detail:**
- Lock wait per frame fell from 98.8 ms to 9.4 ms.
- Full table reads fell from 7.6/s to 2.0/s; they still happen.
- The remaining gap to 30 fps is the time the coalesced reads still hold the session, by design: about 25 % at most.

**L10 run-to-run variation:** latency p50 varied between 10.9 and 13.9 ms between the P6-1 and P6-2 runs without any pipeline change. Treat ±2 ms as noise on this host.

## 5. Pipeline internals (final run)

| ID | Receive buffers allocated / reused | Mailbox drops | Scope runs / skipped (last ms) | Bitmaps |
|---|---|---|---|---|
| L1 | 3 / 1,148 | 1 | – | 3 |
| L2 | 2 / 192 | 0 | – | 3 |
| L9 | 2 / 150 | 0 | – | 3 |
| L10 | 2 / 191 | 0 | 191 / 0 (3.1 ms) | 12 |
| L11 | 3 / 1,164 | 396 | 769 / 0 (3.2 ms) | 12 |

**Tool cost at 960×640, measured separately** (`LiveViewHandoffTest`, `MonitoringPerformanceTest`):
- **Frame-thread analysis stage** (`analysisMillis`, last frame of the run: down-scale, pixel read, luma + zebra + peaking + false colour, bitmap upload): about 9 ms on the frame thread. The per-pixel tools alone are about 2 ms of that, warmed up (see §5b).
- **Scope pass:** about 3–5 ms on the worker.
- **Allocation per analysed frame with all tools:** 2,393 KB before → **0.1 KB** after (vectorscope fix).

**Acceptance tests from the Phase 04 testing strategy** (simulator):

| Test | Criterion | Result |
|---|---|---|
| T-LV-1 | 33 ms camera, 0x2002 → ≥ 27 fps | Pass |
| T-LV-2 | Busy, and a 66 ms camera → ≥ 90 % of camera rate | Pass |
| T-LV-3 | ≤ 200 requests/s on duplicate / no-JPEG / instant, without fps loss | Pass (≤ 210 asserted, 65–180 measured) |
| T-LV-4 | Property poll contention | Pass: event storm ≥ 18 fps asserted (23 measured); reads still 1–4/s |
| T-LV-6 | Allocation flat in steady state | Pass: no receive buffer or bitmap allocated after warm-up; analysis ≤ 16 KB/frame asserted (0.1 measured) |
| T-LV-7 | Frame-size change mid-stream | Pass |
| T-LV-8 | Tools-on fps ≥ 95 % of tools-off | Pass in the benchmark (L10 29.4 vs L2 29.8 = 99 %) |
| T-LV-9 | Recovery | Pass: interruptions spread over a session never exhaust the retry budget |

### Older bottleneck benchmark (E1–E7), baseline → final

From `bottleneck-0-baseline.txt` and `bottleneck-3-final.txt`. Same caveats: simulator, host JVM.

| Case | Baseline displayed/s | Final displayed/s |
|---|---|---|
| E7: new frame / 33 ms, early → DeviceBusy | 16.3 | 28.8 |
| E7: new frame / 33 ms, early → 0x2002 | 4.0 | 28.8 |
| E7: new frame / 66 ms, early → DeviceBusy | 8.2 | 14.8 |
| E7: new frame / 66 ms, early → 0x2002 | 4.0 | 14.8 |
| E4: 100 ms table read, poll 700 ms | 25.7 | 28.2 |
| E5: 100 ms table read, poll 120 ms | 17.0 | 28.3 |

**E5 caveat.** The configured 120 ms poll is no longer honoured while live view runs: the backup poll becomes 2 s, and refreshes follow events. Capture flows that need fast polling (waiting for a shot, AF confirmation) poll directly and are unaffected.

## 5b. P6-5 continuation (software-only)

All numbers [SIM], host JVM. Three runs of the same code (`engine-4-p65*.txt`), compared with the single P6-3 run.

| ID | P6-3 (`engine-3`) | P6-5 run 1 | P6-5 run 2 | P6-5 run 3 |
|---|---|---|---|---|
| L4 displayed/s (0x2002) | 28.8 | 28.6 | 28.6 | 28.6 |
| L5 displayed/s (66 ms, 0x2002) | 14.8 | 14.8 | 14.8 | 14.8 |
| L9 displayed/s (event storm) | 23.2 | 23.4 | 23.2 | 23.2 |
| L10 displayed/s (tools on) | 29.4 | 29.6 | 29.8 | 29.6 |
| L10 latency p50 / p95 ms | 9.1 / 13.7 | 9.8 / 12.0 | 9.2 / 12.3 | 9.5 / 10.8 |
| L11 displayed/s (instant camera, tools on) | 114.2 | 125.0 | 110.8 | 128.0 |
| L11 latency p50 / p95 ms | 11.8 / 14.7 | 11.0 / 14.4 | 12.1 / 14.8 | 10.9 / 13.8 |

**Reading it honestly:**
- **Frame rates are unchanged** (as expected: P6-5 did not touch the PTP/IP scheduling path the benchmark exercises).
- **L10 latency p50 did not measurably change** (9.1 → 9.2–9.8 ms). p95 was lower in all three runs (10.8–12.3 vs 13.7 ms), but the P6-3 figure is a single run, so this is not claimed as an improvement.
- **Why the two-band overlay pass barely shows end to end:** the isolated overlay pass (luma + zebra + peaking + false colour, 960×640, warmed up) went from **2.1 → 1.4 ms** when the test ran alone, and 2.4 → 2.1 ms during the full build with other test processes competing for the 4 cores (`MonitoringPerformanceTest.overlayPassOnTwoBands`). The gain depends on free cores. The frame-thread analysis stage as a whole (`pipe.analysis_ms`, ≈ 6–9 ms here) also contains the down-scale to processing width (≈ 1.2 ms), `getPixels` (≈ 1.5 ms), two `setPixels` uploads (≈ 0.4 ms each) and the copy handed to the scope worker. Those stages were not changed, so a ~0.7 ms saving is inside this host's run-to-run noise.
- **L11** (camera faster than the phone can process, tools on) shows 111–128 displayed/s across three runs of the same code: this is the noise band for that scenario.
- The two-band split runs only on phones with ≥ 4 cores. Whether it helps on the user's phone is **NOT VERIFIED**; `pipe.analysis_ms` in the export (H3b) will show it.

**Changes that the benchmark cannot show** (tested instead):

| Change | Why not in the benchmark | Evidence |
|---|---|---|
| USB merged response kept (P6-B8) | The benchmark uses PTP/IP; the defect is USB-only | `UsbPtpTransportTest.responseMergedIntoDataTransferIsNotLost`: each of six payload sizes completes without the 3 s timeout wait; the old code failed with "USB read timed out or failed" |
| USB empty-read spin (P6-B9) | Same | `endlessEmptyTransfersFailInsteadOfSpinning`: fails with "stalled"; the old code never returned |
| `prepareToDraw()` before publish | No GPU in the host JVM | None possible here; **NOT VERIFIED** |
| Remote API pooling and counters | Not in the PTP benchmark | `RemoteApiSimulationTest.liveViewReusesBuffersAndReportsCounters`: 5 frames through the real stream parser with ≤ 3 receive arrays |

**Single-probe stage timings** (1024×680 JPEG, host JVM, one probe run; for orientation only): decode ≈ 1.0 ms, down-scale to 960 px ≈ 1.2 ms, `getPixels` ≈ 1.5 ms, overlays ≈ 2.2 ms (one band), `setPixels` ≈ 0.4 ms, array copy ≈ 0.2 ms. The probe was a temporary test and is not committed.

## 6. Hardware and Monitor+ comparison: NOT VERIFIED

| Measurement | Status |
|---|---|
| FX30 live view fps over USB, before/after | **NOT VERIFIED**: no camera or phone reachable from this environment. Procedure: [PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md](PHASE_06_FX30_HARDWARE_TEST_PROCEDURE.md) |
| Other Sony bodies | **NOT VERIFIED** |
| Phone CPU, memory, GC, thermal | **NOT VERIFIED** |
| USB negotiated speed and throughput | **NOT VERIFIED** (the app reports the endpoint packet size on hardware) |
| Monitor+ side-by-side (H14) | **NOT VERIFIED**: needs the same phone, camera, cable and scene, recorded at 240 fps with a millisecond clock (protocol in the handoff) |

**No statement is made about how Monitor+ works internally.**
- The only Monitor+ fact used is the user's observation that it is smoother on the same hardware.
- That observation is consistent with F1: a camera-side limit would cap both apps.
