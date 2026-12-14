# Phase 14 — Monitoring and image processing performance

Labels as in the [optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md). Host numbers are
not phone numbers; **every phone result is NOT VERIFIED**.

## 1. How the tools are arranged (CODE, unchanged in Phase 14)

* **Frame thread:** decode → read pixels → (camera-signal scopes copy) → tone view or LUT → overlay tools
  (zebra, clip warning, peaking, false colour) on two row bands → sharpening on two row bands → publish.
* **Helper thread "lv-overlay":** the second row band of each per-pixel stage.
* **Scope worker:** luma / RGB histogram, waveform, parade, vectorscope, hue / saturation and the exposure
  meter on a copy of the frame. When it is busy, that frame's scopes are skipped (counted) and the picture
  is never held back, so scopes can trail the picture by about one frame.
* **UI:** guides, digital zoom, rotation / flip and desqueeze are drawn by Compose (GPU) and cost nothing
  on the frame path.
* **Camera communication never waits for monitoring:** the frame mailbox holds one frame and drops older
  ones (`mailbox drops`), so a slow tool lowers the displayed rate, not the request loop.

## 2. Cost of each tool and of combinations (HOST-BENCH, measured alone)

Phase 09 scenario table measured alone today, one run
([raw](benchmarks/monitoring-tools-phase09-scenarios-isolated.txt)); "proc" = decode + tools on the frame
thread:

| Scenario | proc ms | max fps |
|---|---|---|
| B0 no tools | 3.5 | 286 |
| Zebra / false colour / clip warning | 7.4–7.5 | 121–141 |
| Peaking with / without noise filter | 9.1 / 9.5 | 91 / 97 |
| Histogram, RGB histogram, waveform, parade, vectorscope, exposure meter (scope worker) | 5.3–5.7 | 178–215 |
| Sharpening 50 % | 10.3 | 89 |
| S-Log3 → Rec.709 view | 6.9 | 128 |
| M1 peaking + zebra + histogram | 10.6 | 96 |
| M2 peaking + zebra + warning + false colour + histograms + waveform | 12.5 | 76 |
| H1 everything (before Phase 14) | 29.5 | 36 |

With a 30 fps camera the frame budget is 33 ms. On the host, every single tool and every realistic
combination fits with large margin; only "everything on" and "everything + LUT" approach it.

**Correction to earlier reports:** Phases 09–13 listed peaking at 24.6–30.6 ms and "everything" at
29.2 ms from runs made during the full build. Measured alone, peaking is 9.1–9.5 ms. Part of the old
figure was real, though: the peaking edge test slowed down 4–12× in a JVM that had run other code first
(see the [CPU analysis](PHASE_14_CPU_GPU_MEMORY_ANALYSIS.md)). Phase 14 made it branch-free, which
removed that slowdown on the host. The Phase 09–13 tables are kept as they were written, but this
table supersedes them for comparisons.

## 3. Scopes and LUT (HOST-BENCH)

| Item | Result |
|---|---|
| Scopes on the frame thread | none: only a 0.12 ms copy hands the frame to the scope worker |
| Scope worker, all scopes (parade + vectorscope + histograms + meter) | 4.7–6.3 ms per analysed frame, 0 skipped at 30 fps (SIM soak) |
| LUT 33³ on 960 × 638, one thread / two bands | 15.0–15.5 ms / about 8 ms |
| LUT + sharpening (T2) | 26.3 → 24.0 ms (final, within noise of a −9 % gain) |
| Everything + LUT (P9) | 35.4 → 28.2 ms; max 25 → 32 fps; keeps 30 fps. **Still near the limit** |

## 4. Phase 14 optimization of the combined pipeline

When a tone view or LUT is on and sharpening is on, the frame used to be written into a bitmap, read
back, sharpened and written into another bitmap. The first write was never shown. Now sharpening reads
the frame buffer directly and the unused write is skipped; the same happens when the frame is processed
at full width with any tool on. Results in the [optimization report](PHASE_14_PERFORMANCE_OPTIMIZATION_REPORT.md):
final code: T1 −27 %, H1 −27 % (runs do not overlap), P9 −20 % (slight overlap), T2 −9 %.

Accuracy is unchanged by construction and by test: `Phase14PipelineEquivalenceTest` compares the shown
picture with decode → tone / LUT → sharpen computed separately, for 7 JPEG and 4 UVC configurations
(including scopes on the camera signal and on the displayed image), pixel for pixel. All earlier tool
accuracy tests (zebra thresholds, false-colour mapping, peaking, histograms, waveform, vectorscope, LUT
parsing and interpolation) still pass — see the regression report.

## 5. What would help next

1. **GPU sharpening and LUT** (largest remaining costs, display-only). Needs a phone to prove a gain.
2. Uploading the overlay with `copyPixelsFromBuffer` instead of `setPixels` would skip Android's
   per-pixel premultiply, but needs premultiplied, byte-order-specific pixels from every tool — a larger
   change with output risk; not done without phone evidence.

## 6. Hardware

Every per-tool cost and every combination on a phone: **NOT VERIFIED**. Procedure: Phase 09 hardware
plan steps 1–4 plus the 30-minute "everything on" run in the thermal report.
