# Phase 09 image processing architecture

How a live-view frame becomes the picture, the overlays and the scopes on the Monitor screen. This document covers the state after Phase 09. The design follows the Phase 04 architecture and the Phase 06 live-view engine; Phase 09 added tools to it and did not change its structure.

Tags: **[SIM]** = measured on the build computer (host JVM, 4 cores), not on a phone. **NOT VERIFIED** = not tested on real hardware.

## 1. Threads and hand-offs

```
camera link thread ──► 1-slot mailbox (newest frame wins) ──► frame thread
                                                               │ decode JPEG into pooled bitmap
                                                               │ read pixels at processing width
                                                               │ LUT / S-Log3 / HLG view (optional)
                                                               │ per-pixel layers (two row bands: frame thread + "lv-overlay")
                                                               │ display sharpening (optional, two row bands)
                                                               │ publish MonitorFrame  ──► UI (Compose Canvas draws it)
                                                               └ copy pixels ──► scope worker (only if idle)
                                                                                  histograms, waveform, vectorscope, exposure
```

- **Camera communication is never blocked by the tools.** The camera link only writes into the one-slot mailbox. If the frame thread is busy, the older waiting frame is replaced and counted as a mailbox drop. Latency therefore never builds up.
- **Present before analyse** (from Phase 06). The frame thread does only the work that must match the picture exactly. That means the picture itself, zebra, highlight/shadow warning, peaking and false colour. Scopes and meters run on a separate worker using a copy of the pixels.
- **Scopes are never silently switched off.** If the scope worker is still busy, that frame's scopes are skipped. Each skip is counted (`scopeSkips`) and shown in the diagnostics report. The picture keeps flowing, and the scopes may trail it by about one frame.
- **UI.** Composition guides, focus frames and the touch-AF marker are drawn by the Compose `Canvas` on the UI thread from geometry (`GuideGeometry`, unit-tested). They do not touch pixels. Their cost is not part of the pipeline benchmark (**NOT VERIFIED** on a phone).

## 2. Data separation (original vs. processing layers)

| Layer | Buffer | Used by | Changes the camera's data? |
|---|---|---|---|
| Decoded frame | `displayPool` bitmap (3-ring) | Display, when no view transform is on | No |
| Processing pixels | `px` IntArray at the processing width | All tools | No (a copy) |
| View transform (LUT, S-Log3/HLG → Rec.709) | `smallPool` bitmap | Display | No |
| Overlay (zebra, warnings, peaking) | `overlayPx` → `overlayPool` bitmap, transparent | Drawn over the picture | No |
| False colour | `falsePx` → `falsePool` bitmap | Drawn over the picture with opacity | No |
| Sharpened picture | `sharpIn/sharpOut` → `sharpPool` bitmap | Display only | No |
| Scope copy | `scopeIn` IntArray | Scope worker | No |

- Nothing is ever written back to the camera, and recorded files are never touched.
- The setting "Scopes measure: camera signal / displayed image" chooses whether the tools read the pixels before or after the LUT / log view.
- Sharpening always runs after the tools have read their pixels, so it never changes a measurement.

## 3. Order inside the overlay layer

Each row band does the following, in order:

1. **Zebra**, which writes every pixel of its rows. If zebra is off, the rows are cleared instead, so no stale marks remain.
2. **Highlight/shadow warning**, painted on top of zebra.
3. **Peaking**, painted on top of both. With the noise filter on, pass 1 builds an edge mask. After both bands have finished, pass 2 draws only edge pixels that have an edge neighbour.

Tests check that this order is followed (`overlayLayerOrderIsZebraThenClipWarningThenPeaking`) and that the one-band and two-band results are identical.

## 4. Memory

- Bitmaps come from rings of three per stage: one on screen, one being written, and one spare for a late draw. A new bitmap is allocated only when a stage's size changes, for example when sharpening switches between the full frame and the processing-size image.
- In a steady configuration, a test that toggles tools on and off measures **0** bitmap allocations once the toggling stops [SIM].
- Analysis buffers (luma, edge mask, scope images) are allocated once per size. With every tool on, analysis allocates **0.1 KB per frame** [SIM].

## 5. Phase 09 change to the fixed cost

Before Phase 09, turning on any tool always drew a scaled copy of the frame (for example 1024 → 960 px) and then read that copy's pixels. Phase 09 adds `processingWidthFor`: if the frame is at most 10 % wider than the processing width, its pixels are read directly at the frame's own size. Frames are never scaled up.

Measured stage costs [SIM, host Skia]:

| Stage | Cost |
|---|---|
| Scale | 1.4 ms |
| getPixels on the scaled copy | 1.8 ms |
| getPixels on the original frame | 0.8 ms |

See the [benchmarks](PHASE_09_PERFORMANCE_BENCHMARKS.md) for the before/after effect.

## 6. GPU

- No GPU shader path was added in Phase 09.
- The display layers are uploaded to the GPU through `Bitmap.prepareToDraw()` and composited by Android's hardware renderer. That part already used the GPU before Phase 09.
- The pixel tools run on the CPU. The most expensive single tool, display sharpening, is a candidate for a GPU path: Android 13+ `RuntimeShader` / `RenderEffect`.
- A shader cannot be compiled or checked on this computer. A shader that fails on a particular phone's GPU driver would fail only there. So the GPU path is proposed in the [handoff](PHASE_09_NEXT_PHASE_HANDOFF.md) for when a phone is available, rather than shipped untested.
