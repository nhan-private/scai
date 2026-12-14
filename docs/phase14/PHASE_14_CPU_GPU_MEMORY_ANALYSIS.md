# Phase 14 — CPU, GPU and memory analysis

Labels as in the [optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md). **Host JVM numbers
are not phone numbers.**

## 1. Per-kernel CPU cost (HOST-BENCH, `ToolKernelBenchmark`)

One thread, 960 × 638 synthetic "photo" frame (gradients, ±10 noise, a clipped disc, a crushed block),
median of 60 runs after 40 warm-up runs. Raw: [`benchmarks/tool-kernels.txt`](benchmarks/tool-kernels.txt).

| Kernel | ms per frame |
|---|---|
| Luma plane | 0.23 |
| Zebra (writes every pixel) | 0.63–0.65 |
| Overlay clear | 0.10–0.11 |
| Highlight / shadow warning | 0.30–0.49 |
| False colour | 0.24–0.25 |
| Peaking, unfiltered | 2.26–2.27 |
| Peaking mask (pass 1) / noise filter draw (pass 2) | 2.08 / 0.35 |
| **Display sharpening 50 %** | **12.48–12.69** (6.51 in another JIT run) |
| **LUT 33³, intensity 100 % / 60 %** | **14.98–15.49 / 16.32–17.75** |
| `System.arraycopy` of the frame (reference) | 0.16 |

Through `FrameAnalyzer.analyze` (what the frame thread calls), one thread / two row bands:
zebra 0.53 / 0.44 ms; peaking with noise filter 3.33 / 2.25 ms; peaking without 3.04 / 1.67 ms;
zebra + peaking + false colour + warning 4.32 / 4.50 ms.

**Finding:** the peaking cost of 25–31 ms in the Phase 09–13 reports was not the kernel. Measured alone
in the pipeline it is 9.1–9.5 ms, of which decode, pixel read and overlay upload are about 4–5 ms
(HOST-BENCH). Those reports were measured while the build ran other tasks.

### Sensitivity to JIT history (HOST-BENCH)

The same kernel benchmark run after other tests in the same JVM (raw:
[`benchmarks/tool-kernels-during-full-build.txt`](benchmarks/tool-kernels-during-full-build.txt)):

| Kernel | Alone | After the analysis tests (no build load), 3 runs | In the full build | After Phase 14 change, after the analysis tests, 3 runs |
|---|---|---|---|---|
| Peaking unfiltered | 2.26 ms | 12.21 / 11.61 / 9.34 ms | 9.05 ms | 4.47 / 2.34 / 2.27 ms |
| Peaking mask | 2.08 ms | 9.52 / 11.89 / 9.51 ms | 26.56 ms | 3.08 / 2.32 / 2.06 ms |
| Zebra, luma, false colour | 0.2–0.7 ms | 0.2–0.7 ms | 0.2–0.3 ms | unchanged |

Only the peaking edge test slowed down; the other per-pixel kernels did not, so this was not CPU
contention. Its absolute values branched on the sign of luma differences, which noise makes random;
the code HotSpot generated depended on what it had profiled earlier. Phase 14 made the absolute value
branch-free (`(v xor m) − m`, `m = v shr 31`); the output is identical. Whether ART on a phone had the
same sensitivity is **NOT VERIFIED**; the branch-free form cannot be slower in principle (EST).

## 2. Where the frame thread spends its time with everything on (HOST-BENCH, sampling profile)

Thread stacks sampled every millisecond for 4 s, H1 scenario, before the change (samples per frame
thread unless noted):

| Stage | Samples |
|---|---|
| `Bitmap.getPixels` (frame read + read-back before sharpening) | 284 |
| Sharpening (frame thread + helper band) | 264 + 257 |
| `Bitmap.setPixels` (overlay, false colour, transformed image, sharpened image) | 231 |
| JPEG decode | 207 |
| Peaking mask (frame thread + helper band) | 128 + 113 |
| S-Log3 tone table | 112 |
| Scope worker (separate thread): waveform 250, RGB histogram 128, vectorscope 71, luma/histogram 68 | — |

Phase 14 removed one `getPixels` and one `setPixels` per frame in this configuration (see the
optimization report). The remaining `setPixels` calls upload the overlay, false-colour and sharpened
images; they are needed for display.

## 3. Rejected kernel rewrites (HOST-BENCH)

| Variant (pixel-identical, tested) | Original | Variant | Decision |
|---|---|---|---|
| Sharpening with channels extracted once per pixel and a sliding window | 6.51 ms | 8.87 ms | Rejected (slower) |
| Peaking edge test with early exit | 4.08 ms (smooth) / 4.70 ms (noise) | 3.61 / 8.02 ms | Rejected (slower on noisy frames, which real high-ISO frames are) |

## 4. CPU use of the pipeline (HOST-BENCH, % of one core, threads of the pipeline)

| Scenario | Before | After |
|---|---|---|
| B0 no tools | 10 % | 11 % |
| T1 S-Log3 + sharpening | 68 % | 56 % |
| T2 LUT + sharpening | 117 % | 104 % |
| H1 everything | 140 % | 119 % |
| P9 everything + LUT | 168 % | 169 % (158 % with the final code) |

## 5. Memory, allocations and GC

| Measure | Result | Label |
|---|---|---|
| Bitmap allocations in steady state, every Phase 09/10/14 scenario | 0 (asserted by the benchmark) | HOST-BENCH |
| Allocation rate during live view | 0.1 MB/s with any tool set | HOST-BENCH |
| GC during a 4 s measurement window | 0–2 collections | HOST-BENCH |
| Analysis buffers after 25 sessions | 2 (sized once) | SIM |
| Bitmaps per live-view session | 15 (5 pools × 3), freed when live view stops (by design, so a stopped app holds no frame memory) | SIM |
| Heap after GC across 25 sessions | 95.9 → 96.0 MB (Robolectric test JVM, not app heap size) | SIM |
| Phase 14 change | Sharpening no longer needs its 2.4 MB input buffer when the frame's pixels are known; the buffer is only allocated for the sharpening-only case | CODE |

## 6. GPU

**Nothing GPU-side can be measured here** (no Android GPU, no RenderThread). The GPU is used today
only for drawing the bitmaps (Compose / Skia, hardware-accelerated by Android — CODE). The two largest
CPU kernels, sharpening and the 3D LUT, are per-pixel colour operations that a shader does well, and
they only change the displayed picture (the scopes measure before them). They are the first GPU
candidates. Per the brief ("only where benchmarks demonstrate a meaningful benefit") this is **deferred
until it can be measured on the phone**; see the handoff for the plan and the measurement that would
justify it.

## 7. Hardware

Phone CPU %, GPU load, memory and GC on a phone: **NOT VERIFIED**. The new device health block exports
the app's CPU time, Java and native heap, threads and open files for the hardware session.
