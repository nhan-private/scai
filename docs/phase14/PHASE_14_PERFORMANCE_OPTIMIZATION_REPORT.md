# Phase 14 — Performance optimization report

**Scope:** profiling and optimization of SCAI 0.6.0-beta (Phase 13, commit `f382072`) → 0.6.1-beta (9).
**Hardware:** no camera and no phone were available. **Every physical-hardware result is NOT VERIFIED.**

## Evidence labels used in all Phase 14 documents

| Label | Meaning |
|---|---|
| **HOST-BENCH** | Automated benchmark of SCAI's real code on the 4-core build computer (host JVM, Robolectric native graphics). Measured, but not a phone: ART, phone CPUs, Skia on Android and the GPU behave differently. |
| **SIM** | SCAI's real camera code against the PTP/IP camera simulator on localhost. Proves SCAI's own behaviour, not a camera's. |
| **CODE** | Read from the source code. |
| **EST** | Estimate or reasoning, not a measurement. |
| **HW** | Physical camera / phone. **None in Phase 14 — NOT VERIFIED.** |

## Phase gate

The brief asks for Phase 13 to be explicitly approved. It was not approved in words; the Phase 14 brief
was sent instead. As in Phases 07–13, the brief is treated as approval (decision P14-D1). Phase 13's
status was checked, not assumed: its commits `7ae2d21`, `5ae014b` and `f382072` are on the branch, its
final build was successful (480 tests, 0 failed), and its 8 reports are in `docs/phase13/`.

## What was found

1. **The monitoring numbers reported in Phases 09–13 were inflated, and focus peaking was fragile.** They
   came from the full build. Measured alone, focus peaking costs **9.1 ms** per frame in the pipeline
   (HOST-BENCH), not the 30.6 ms of the Phase 13 report. The cause was not only CPU load: in the full
   build the peaking kernel alone took 26.6 ms while zebra, luma and false colour ran at normal speed.
   Running only the analysis tests first in the same JVM (no build load) reproduced it: 9.3–12.2 ms vs
   2.1–2.3 ms alone. The kernel's speed depended on the JIT's history, because its absolute-value
   branches depend on unpredictable data. Every Phase 14 comparison is therefore measured alone, in
   interleaved runs, as the median of 5, and the edge test was made branch-free (below).
2. **No single monitoring kernel is the bottleneck by itself.** Timed alone on one thread
   (HOST-BENCH, 960 × 638): peaking 2.1–2.3 ms, zebra 0.6 ms, false colour 0.2 ms, luma 0.2 ms. The two
   heavy kernels are **display sharpening (6.5–12.5 ms)** and the **3D LUT (15–18 ms)**, both run on two
   row bands.
3. **The "everything on" case spent as much time moving pixels as computing them.** A sampling
   profile of the H1 scenario showed `Bitmap.getPixels` (284 samples) and `Bitmap.setPixels` (231)
   ahead of JPEG decode (207) on the frame thread. With a log view or LUT plus sharpening, the frame
   was written into a bitmap and read straight back before sharpening, and the written bitmap was
   then never shown.
4. **Long sessions do not leak** (SIM): 25 connect / live view / disconnect cycles with every tool on
   left threads, open files and heap where they were.
5. **The camera transport is not the bottleneck in software:** 0.16 ms of SCAI CPU per USB frame of
   1024 × 680 (HOST-BENCH, Phase 06 paths benchmark re-run). The link and camera are, which only the
   FX30 session can measure.

## What was changed

| Change | Files | Evidence |
|---|---|---|
| Sharpening reads the pixels it needs from the frame buffer when they are already known (frame transformed, or read at full width) instead of reading them back from the bitmap; a transformed image that sharpening replaces is not filled. JPEG and UVC paths. | `core/live/MonitorPipeline.kt` | Pixel-identical: `Phase14PipelineEquivalenceTest` (7 JPEG cases, 4 UVC cases). Faster: table below |
| Focus peaking edge test uses a branch-free absolute value. | `core/analysis/MonitorTools.kt` | Same output (all peaking/monitoring tests). After other tests in the same JVM: render 9.3–12.2 → 2.3–4.5 ms, mask 9.5–11.9 → 2.1–3.1 ms (3 runs each); alone unchanged at about 2.1–2.3 ms (HOST-BENCH) |
| Device health telemetry: battery level and drain per hour, battery temperature, thermal status and headroom, app CPU, heap, native heap, threads, open files, from live-view start to export. | `core/diag/DeviceHealth.kt` (new), `domain/LiveViewController.kt`, `ScaiApplication.kt` | `DeviceHealthTest` (3). Values on a phone: NOT VERIFIED |
| Version 0.6.1-beta (9), release notes. | `app/build.gradle.kts`, `RELEASE_NOTES.md` | Build report |

New tests and benchmarks (test sources only): `ToolKernelBenchmark`, `MonitoringToolsBenchmark.phase14Report`,
`Phase14PipelineEquivalenceTest`, `LongSessionSoakTest`, `DeviceHealthTest`.

## Before and after (HOST-BENCH, median of 5 interleaved runs, processing time per frame on the frame thread)

"After sharpening fix" = commit `d238970`; "final" = also the peaking change (`d0d94d7`), measured after
the final build.

| Scenario | Before | After sharpening fix | Final | Change before → final | Max fps before → final |
|---|---|---|---|---|---|
| B0 no tools | 3.1 ms | 3.4 ms | 3.3 ms | none (not touched; noise) | 322 → 345 |
| S2 focus peaking | 9.5 ms | 9.4 ms | 9.6 ms | none in a fresh JVM (the peaking change matters after other code has run, see CPU analysis) | 101 → 96 |
| S12 sharpening only | 11.0 ms | 10.8 ms | 10.0 ms | within noise (not touched) | 86 → 90 |
| **T1 S-Log3 view + sharpening** | **18.0 ms** | 14.0 ms | **13.2 ms** | **−27 %**; runs do not overlap (17.1–19.4 vs 12.9–14.5) | 52.5 → 69.4 |
| T2 LUT + sharpening | 26.3 ms | 22.6 ms | 24.0 ms | −9 %; runs overlap (23.4–31.2 vs 19.1–25.2) | 34.4 → 49.5 |
| T3 peaking + zebra + sharpening | 17.3 ms | 16.3 ms | 16.3 ms | −6 %, within noise | 54.5 → 59.0 |
| **H1 everything (Phase 09)** | **28.6 ms**, latency p95 61.3 ms | 22.6 ms | **20.9 ms**, latency p95 25.5 ms | **−27 %**; runs do not overlap (25.6–32.9 vs 20.4–22.6) | 35.0 → 44.0 |
| **P9 everything + LUT (Phase 10)** | **35.4 ms**, latency p50 / p95 47.0 / 65.9 ms, 28.3 fps shown | 33.1 ms | **28.2 ms**, latency p50 / p95 28.0 / 36.9 ms, 30.0 fps shown | **−20 %**; runs overlap slightly (31.4–38.0 vs 26.7–33.5) | 25.0 → 32.4 |

Raw tables: [`benchmarks/pipeline-before-median5.txt`](benchmarks/pipeline-before-median5.txt),
[`benchmarks/pipeline-after-median5.txt`](benchmarks/pipeline-after-median5.txt),
[`benchmarks/pipeline-final-median5.txt`](benchmarks/pipeline-final-median5.txt).

These are host numbers. On a phone the same two bitmap transfers are also removed, so the direction
of the change carries over (CODE), but **the size of the gain on a phone is NOT VERIFIED**.

## What was not changed, and why

| Candidate | Decision | Why |
|---|---|---|
| Rewriting the zebra and sharpening loops; a peaking early exit | Rejected | Two pixel-identical rewrites were measured: sharpening 6.5 → 8.9 ms (slower), peaking early-exit 4.1 → 3.6 ms on smooth content but 4.7 → 8.0 ms on noise (slower). No evidence of a gain. (The branch-free absolute value above is a different, smaller change, kept because it removed the JIT sensitivity.) |
| More helper threads / more row bands | Not done | Host has 4 cores; phones mix big and little cores and a static band split waits for the slowest. Not measurable here |
| GPU (RenderEffect / RuntimeShader) for sharpening and the LUT | Deferred | The largest remaining costs and the natural GPU candidates, but nothing on this computer can run or time Android GPU shaders. The brief allows GPU only where benchmarks show a gain |
| Lowering the processing width or skipping frames | Not done | The brief forbids lowering quality to raise FPS; the user's processing width setting stays the user's |
| Automatic tool reduction under thermal throttling | Not done | Would silently disable tools; the brief forbids that. The thermal state is now exported instead |
| LUT colour memo cache | Not done | Pixel-identical by construction, but gains depend on repeated colours in real camera frames, which only hardware can show |
| PTP transport changes | Not done | 0.16 ms per frame; not a bottleneck |

## Remaining limits

* **P9 (everything + LUT) is still near the limit on the host**: it now keeps up with a 30 fps source
  (max 32.4 fps, latency p95 36.9 ms), with little margin. On a phone it will very likely fall below the
  camera's frame rate (EST). GPU sharpening and LUT are the
  next step; see the handoff.
* **The user's ~4 fps** is still unexplained on hardware. Phase 06 removed the one exact-4-fps mechanism
  found in the code; the FX30 export decides the rest.
* Battery, temperature, GPU load and Monitor+ comparison: **NOT VERIFIED**, now measurable with the
  device health block (procedure in the handoff).

## Related documents

[Live view benchmarks](PHASE_14_LIVE_VIEW_BENCHMARKS.md) ·
[CPU / GPU / memory](PHASE_14_CPU_GPU_MEMORY_ANALYSIS.md) ·
[USB / Wi-Fi](PHASE_14_USB_WIFI_PERFORMANCE_REPORT.md) ·
[Thermal / battery](PHASE_14_THERMAL_BATTERY_REPORT.md) ·
[Monitoring](PHASE_14_MONITORING_PERFORMANCE_REPORT.md) ·
[Regression tests](PHASE_14_REGRESSION_TEST_RESULTS.md) ·
[Decision log](PHASE_14_AUTONOMOUS_DECISION_LOG.md) ·
[Known issues](PHASE_14_KNOWN_ISSUES.md) ·
[Build](PHASE_14_BUILD_REPORT.md) ·
[Handoff](PHASE_14_NEXT_PHASE_HANDOFF.md)
