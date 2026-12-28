# Phase 09 monitoring implementation report

## 0. Phase gate

- Phases 06, 07 and 08 are complete, and each has its reports in `docs/phase06–08`.
- You did not approve Phase 08 explicitly. As in Phases 07 and 08, I treated the Phase 09 brief as approval, and I said so when I started.
- The Phase 08 Option B question (a UI note during transfers) was not answered, so it was not implemented.

Before changing any code, I read the following:
- the Phase 04 architecture;
- the Phase 06 live-view engine (`MonitorPipeline`, mailbox, scope worker);
- the Phase 07 control engine and Phase 08 media code, to confirm that no monitoring path touches them;
- the existing monitoring code: `MonitorTools.kt`, `FrameAnalyzer.kt`, `GuideGeometry.kt` and `MonitorScreen.kt`.

## 1. Findings before implementing

Most of the brief already existed:
- zebra with high and low levels, peaking (colour and sensitivity), false colour with a legend, the exposure meter;
- luma and RGB histograms, waveform and vectorscope;
- thirds, quarters, crosshair, square and custom grids, diagonals, centre mark, safe areas and aspect guides;
- digital zoom, mirror, rotation, anamorphic desqueeze, LUT and log view.

These items were missing or weaker than the brief asked:

| Gap | Phase 09 change |
|---|---|
| No solid highlight / shadow warning (zebra only) | `ClipWarningTool`: solid red at or above the level, solid blue at or below it, each adjustable |
| No single R / G / B channel view | A histogram channel selector: RGB, Red, Green, Blue |
| Peaking also marked isolated noise specks | An optional noise filter (on by default) that keeps only edge pixels with an edge neighbour |
| No image sharpening | `SharpenTool`: display-only Laplacian sharpening, 0–100 %, off by default |
| No screen lock | A lock button that blocks all touches and Back; a long press unlocks |
| Guide colour fixed to white; no custom frame | Guide colour (5 colours); custom frame 0.50–3.00 : 1; new DCI 1.90 : 1 and 1.66 : 1 guides; Action/Title labels |
| A fixed scaling pass whenever any tool was on (P9-B1) | Pixels are read directly when the frame is no more than 10 % wider than the processing width |
| Diagnostics did not show which tools were on | A diagnostics line listing the tools on, plus scope runs/skips and sharpening time |

## 2. Implementation

- **`core/analysis/MonitorTools.kt`**
  - `PeakingTool` gains `mask`, `draw` and `renderFiltered`; the unfiltered `render` is unchanged.
  - New `ClipWarningTool` and `SharpenTool`.
  - All tools are thread-confined, and write only their own rows when run in bands.
- **`core/analysis/FrameAnalyzer.kt`**
  - The overlay layer order is zebra, then warning, then peaking.
  - The filtered peaking runs as a second banded pass after the whole edge mask is ready.
  - Adds `wantsOverlayLayer` and `activeTools`.
- **`core/live/MonitorPipeline.kt`**
  - The `sharpened()` stage runs after the tools; its two-band pass reuses the existing `lv-overlay` thread.
  - Adds `processingWidthFor` and the direct-read path.
  - Adds a `sharpPool` (3-ring).
- **`settings/Settings.kt`**
  - New fields with JSON keys and clamping, and new aspect entries (Dci, Academy, Custom).
  - `HistogramChannels` and `aspectRatio`.
  - Older stored settings load with the new defaults (tested).
- **`core/live/GuideGeometry.kt`**: uses `aspectRatio`, so the custom ratio is included.
- **`ui/screens/MonitorScreen.kt`**
  - New controls in the existing Monitoring tools panel, using its existing chips, sliders and colour swatches.
  - Lock button in the existing tool strip.
  - Single-channel histogram drawing.
  - No layout, theme or navigation change.
- **`ui/Vi.kt`**: Vietnamese for every new string.
- **`ScaiApplication.kt`**: the monitoring lines in the diagnostics report.

The camera communication, control and media code was not changed.

## 3. Accuracy

Measured on exact test images [SIM]. Details are in the [test results](PHASE_09_TEST_RESULTS.md).

- **Highlight / shadow warning:** exact. Every pixel at or above the level, and at or below the shadow level, is marked, and no other pixel is (256-step ramp).
- **Peaking noise filter:**
  - It kept 100 % of the marks on straight edges (3 contrasts × 3 sensitivities).
  - On Gaussian noise at sensitivity 100 %, false marks dropped from 45 to 8 (σ 5), from 1307 to 609 (σ 7) and from 5998 to 4621 (σ 9).
  - On dense uniform noise (±16, ±20) the drop is only 25 % and 3 %.
  - On 75 % colour bars after JPEG compression (quality 90/75/50), there were 0 marks inside flat bars and edge marks were unchanged (310 → 310).
- **Sharpening:** the expected overshoot on an edge (100/160 → 70/190 at 50 %); flat areas and amount 0 are unchanged; values are clamped to 0–255; banded output is identical to a single pass.
- **Existing tools:** re-run unchanged.
  - Luma is BT.709 within ±0.51 code, and histograms are exact.
  - Waveform and vectorscope targets are within 1.5 px.
  - False-colour bands and zebra levels are exact.
  - Exposure is 0 EV at 18 % grey.

**Hardware accuracy:** **NOT VERIFIED.** Camera live view is a compressed 8-bit preview, so its readings will differ from the camera's own zebra and histograms.

## 4. Performance and effect on live view

Measured with the real pipeline on the build computer [SIM]. The full table is in the [benchmarks](PHASE_09_PERFORMANCE_BENCHMARKS.md).

- **No tools:** about 3.5 ms from arrival to publish.
- **One tool:**
  - before the P9-B1 fix: about 11 ms;
  - after it: about 5–9 ms.
- **Typical set (peaking + zebra + histogram):** about 10 ms.
- **Everything on:** about 24 ms. A 30 fps source is still fully displayed on this computer.
- **No frame drops** at 30 fps in any combination, and **no bitmap allocation** in steady state.
- **Under CPU load** (the same benchmark run inside the full build, with lint and tests competing for the cores): "everything on" fell to 23.7 fps, while the typical set held 30 fps. This is the closest proxy available here for a slower phone.
- **The Phase 06 engine benchmark** was re-run in the full build (see the build report).

**Phone performance:** **NOT VERIFIED** (P9-K1).

## 5. Not done

- **GPU shader path:** proposed in the handoff §3; it cannot be tested here.
- **Camera-side focus magnifier:** no PTP command is known for it (Phase 07).
- **Named guide presets:** guide settings are saved, but there are no presets.
- **A dedicated vertical flip button:** rotating 180° and mirroring gives the same result.
