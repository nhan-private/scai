# Phase 09 performance benchmarks

**Every number here is [SIM].** Each was measured with SCAI's real `MonitorPipeline` on the build computer: a host JVM on 4 cores with host Skia, doing real JPEG decoding. **None was measured on a phone or with a camera.** Phone results are **NOT VERIFIED**.

## 1. Method

Test: `MonitoringToolsBenchmark` (`app/src/test/java/app/scai/core/live/`).

- **Source:** an in-process stream of 1024×680 JPEG frames (4 variants, about 84 KB each). There is no camera or USB, so the measurement isolates the cost of the monitoring tools.
- **Processing width:** 960 px, the app default.
- **Paced run:** one new frame every 33 ms (a 30 fps source) for 4 s, after a 1.2 s warm-up. Reported columns:
  - displayed fps;
  - arrival → publish latency (p50 / p95);
  - frame-thread time (decode + tools, mean / p95);
  - CPU of the pipeline threads (100 % = one core);
  - allocation rate and GC count;
  - scope runs / skips.
- **Max run:** frames are offered as fast as the pipeline accepts them, for 2.5 s. This gives the throughput ceiling.
- **GPU usage:** not measurable on this computer. The pipeline does no GPU work of its own; Android composites the published bitmaps.
- **Not included:** composition guides (drawn by the UI) and the phone's display path.

Raw files are in `benchmarks/`:

| File | Content |
|---|---|
| `monitoring-tools-standalone.txt` | Run on a quiet machine, after the build (the main table below) |
| `monitoring-tools-fullbuild.txt` | Run inside the full build, with lint and the other tests running in parallel: a loaded CPU |
| `monitoring-tools-before-direct-read.txt` | Run before the P9-B1 change |
| `monitoring-stages-*.txt` | Fixed stage costs |
| `engine-after-phase09.txt` | Phase 06 regression benchmark |

## 2. Results, quiet machine (`monitoring-tools-standalone.txt`)

| Scenario | fps (30 fps source) | latency p50 / p95 ms | frame thread ms (mean / p95) | CPU % | scopes run / skipped | max fps |
|---|---|---|---|---|---|---|
| B0 no tools | 29.7 | 3.4 / 4.2 | 2.9 / 3.4 | 12 | – | 421 |
| S1 zebra | 29.7 | 7.0 / 9.3 | 7.0 / 8.9 | 24 | – | 193 |
| S2 peaking, noise filter on | 29.7 | 8.3 / 10.8 | 8.4 / 10.5 | 32 | – | 140 |
| S3 peaking, filter off | 30.0 | 8.0 / 9.5 | 8.0 / 9.3 | 30 | – | 143 |
| S4 false colour | 30.0 | 6.7 / 9.3 | 6.7 / 9.0 | 22 | – | 194 |
| S5 highlight & shadow warning | 30.0 | 7.0 / 9.5 | 7.1 / 9.3 | 24 | – | 180 |
| S6 luma histogram | 30.0 | 5.2 / 6.8 | 5.3 / 6.5 | 22 | 120 / 0 | 262 |
| S7 RGB histogram | 30.0 | 5.0 / 7.9 | 5.1 / 7.7 | 21 | 120 / 0 | 272 |
| S8 waveform (luma) | 30.0 | 4.9 / 6.4 | 5.1 / 6.2 | 21 | 120 / 0 | 266 |
| S9 waveform (RGB parade) | 29.7 | 4.7 / 6.4 | 4.8 / 6.2 | 27 | 119 / 0 | 256 |
| S10 vectorscope | 30.0 | 4.9 / 6.1 | 5.0 / 5.9 | 19 | 120 / 0 | 251 |
| S11 exposure meter | 30.0 | 4.8 / 6.4 | 4.9 / 6.2 | 19 | 120 / 0 | 271 |
| S12 display sharpening 50 % | 30.0 | 9.0 / 11.0 | 8.9 / 10.8 | 35 | – | 131 |
| S13 S-Log3 → Rec.709 view | 30.0 | 7.2 / 8.3 | 7.1 / 8.1 | 22 | – | 200 |
| M1 peaking + zebra + histogram | 30.0 | 9.4 / 11.1 | 9.3 / 10.9 | 40 | 120 / 0 | 114 |
| M2 peaking + zebra + warning + false colour + histogram + RGB + waveform | 30.0 | 10.5 / 12.9 | 10.7 / 12.7 | 55 | 120 / 0 | 98 |
| H1 everything + sharpening + S-Log3 | 30.0 | 23.5 / 28.1 | 23.6 / 28.0 | 118 | 120 / 0 | 45 |

Observations:
- **Frame drops at 30 fps:** none in any scenario (displayed 29.7–30.0 equals the source).
- **Scopes:** never skipped on this machine.
- **Allocation:** 0.1 MB/s in every scenario. No new bitmaps were allocated in steady state; the benchmark asserts this.
- **Scopes cost the frame thread almost nothing** (about 2 ms over B0). They run on their own worker, and the frame thread only copies the pixels to it.
- **Per-pixel tools** add about 4–5 ms each over B0.
- **Costliest single tools:** sharpening (+6 ms) and peaking (+5 ms).
- **The noise filter** costs about 0.3 ms over unfiltered peaking (S2 vs S3).

## 3. Under CPU load (inside the full build, `monitoring-tools-fullbuild.txt`)

The same benchmark was run while lint and the rest of the test suite competed for the 4 cores:

| Scenario | fps (30 fps source) | latency p50 / p95 ms | scopes run / skipped |
|---|---|---|---|
| B0 no tools | 29.7 | 3.9 / 11.7 | – |
| S2 peaking | 28.0 | 35.7 / 67.0 | – |
| M1 typical set | 30.0 | 22.4 / 29.6 | 120 / 0 |
| H1 everything | **23.7** | 58.8 / 79.8 | 95 / 0 |

This is the closest proxy available here for a slower phone.
- When the CPU is short, "everything on" does not keep up with 30 fps: the newest-frame mailbox drops frames, so latency stays bounded rather than growing.
- The typical set held 30 fps.
- This is why the GPU path is proposed (handoff §3), and why phone results matter (P9-K1).

## 4. Before / after the P9-B1 direct-read change (quiet machine)

| Scenario | latency p50 before → after | max fps before → after |
|---|---|---|
| S1 zebra | 10.9 → 7.0 ms | 109 → 193 |
| S2 peaking | 13.8 → 8.3 ms | 81 → 140 |
| S6 histogram | 8.4 → 5.2 ms | 145 → 262 |
| M1 typical set | 13.2 → 9.4 ms | 74 → 114 |
| H1 everything | 25.6 → 23.5 ms | 37.5 → 45 |

Stage costs explain the change (`monitoring-stages-standalone.txt`): scaling 1024 → 960 cost 1.46 ms, and reading the scaled copy 1.85 ms. Reading the original frame costs 0.74 ms. The tools now work on 1024 px instead of 960 px, which is 7 % more pixels, so quality is not reduced. This only applies when the frame is no more than 10 % wider than the processing width. Frames that are much larger are still scaled, and smaller frames are never enlarged.

## 5. Live view regression (Phase 06 engine benchmark, inside the full build)

| Scenario | Phase 08 (displayed fps) | Phase 09 (displayed fps) |
|---|---|---|
| L1 instant camera | 171.4 | 167.7 |
| L2–L7 | 28.8–29.4 | 28.8–29.4 |
| L8 / L9 | 28.2 / 23.4 | 27.8 / 23.0 |
| L10 33 ms camera + tools | 29.4 | 29.6 |
| L11 instant camera + all tools (CPU stress) | 92.4 | **127.4** |

- L1–L10 are within run-to-run variation.
- L11, which has tools on, is higher than in Phase 08. That is consistent with the direct-read change, but this scenario also varies a lot with load.
- `LiveViewSchedulingSimTest` (P8-K10) passed in this build.

## 6. Memory

- With every tool on, analysis allocates 0.1 KB per frame (`MonitoringPerformanceTest`).
- **Toggle test:** tools were switched every 100 ms for 6 s, and no frame was lost. Bitmaps are allocated only when a pool's size changes (15–30 during toggling, depending on the run). Once toggling stopped, a steady state of 42–67 frames allocated **0** bitmaps and **0** analysis buffers.
- `release()` drops all pools when live view stops (existing behaviour).
