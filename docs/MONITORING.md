# STEP 6 — Professional monitoring tools

Status vocabulary as in [TESTING.md](TESTING.md). In short: every tool is **implemented** and
**tested with known test images** (unit tests plus a rendered visual check). **No tool has been
tested on a phone with a Sony camera yet.** The numbers below come from a JVM in a build
container, not from a phone.

## Tools and modules

Each tool is its own module in `core/analysis/MonitorTools.kt`. `FrameAnalyzer` only orchestrates
them: it computes the luma plane once and shares it, then runs only the tools that are switched on.
Each tool can be switched on and off and has its own settings (Monitor → Tools panel; persisted in
`MonitorSettings`).

| Tool | Module | Settings | Output |
|---|---|---|---|
| Histogram | `HistogramTool.luma` | on/off | 256-bin luma histogram |
| RGB Histogram | `HistogramTool.rgb` | on/off (separate from luma) | three 256-bin histograms, drawn additively (R+G+B overlap = white) on one shared scale |
| Waveform | `WaveformTool` | Luma / RGB overlay / RGB Parade | ARGB image, ≤360 columns × 256 levels |
| Vectorscope | `VectorscopeTool` | on/off | 256×256 ARGB image, BT.709 Cb/Cr, 75 % targets + skin-tone line |
| False Color | `FalseColorTool` | on/off, opacity | per-pixel image + legend |
| Zebra | `ZebraTool` | high level (%), optional low (shadow) zebra | overlay stripes |
| Focus Peaking | `PeakingTool` | sensitivity, colour | overlay |
| Exposure monitoring | `ExposureTool` | on/off | EV relative to 18 % grey, clipped/crushed % |
| LUT preview | `Lut` (`LutStore`) | LUT on/off, intensity | applied to the display |
| LUT management | `LutStore`, `MonitoringController` | import (.cube, validated), select, **delete** | — |
| Anamorphic desqueeze | `LiveViewGeometry` | off / 1.33× / 1.5× / 1.6× / 1.8× / 2.0× | display geometry only |
| Image magnification | live-view zoom | pinch 1×–8×, focus-assist button = 4× | display only; the caption says the detail is limited by live-view resolution |

`MonitorTool` lists all twelve, and `MonitorTool.enabled(settings)` tells whether each one is on.

### Where the scopes measure (Display / Signal)

The setting **Scopes measure: displayed image / camera signal** (`ScopesSource`) chooses where
the analysis runs:

* **Displayed image** (the default): analysis runs after the LUT and log→Rec.709 conversion, so
  the scopes show what you are looking at.
* **Camera signal**: analysis runs before them, so the scopes show the camera's own S-Log3 or
  HLG code values. Exposure then linearises with that curve (Input profile).

The exposure caption always says which curve it assumed.

## Accuracy conventions

* **Levels.** SCAI works on decoded 8-bit RGB, full range: code 0–255 is 0–100 %. Both camera
  JPEG live view and Android's YUV→RGB decode are full range, so there is no 16–235 legal range
  to remap. Percent and IRE labels mean `code / 2.55`.
* **Luma.** BT.709 (0.2126 / 0.7152 / 0.0722), computed in 16-bit fixed point with rounding:
  13933 / 46871 / 4732, `(… + 32768) >> 16`. The tests confirm this is within ±0.51 of the exact
  value for every colour tested (the bound comes from quantising the coefficients).
* **Vectorscope.** BT.709 Cb = (B′−Y′)/1.8556 and Cr = (R′−Y′)/1.5748. ±0.5 maps to the graticule
  circle. The targets are the 75 % bars. Above 400 k pixels it samples every second pixel in both
  directions, which changes only the brightness of the trace, not where it lands.
* **Waveform.** One column for each slice of the frame's width (at most 360). Brightness is the
  number of pixels at that level, so how bright the trace looks says nothing about the level. The
  level axis is exact: 256 rows.
* **False colour scale.** Luma % bands. Values outside a band are shown in dimmed grey.

  | Band | Colour | Meaning |
  |---|---|---|
  | 0–2 % | purple | crushed black |
  | 3–9 % | blue | near black |
  | 38–44 % | green | mid grey (18 % grey in Rec.709 is 41 %) |
  | 52–58 % | pink | skin / +1 stop |
  | 93–97 % | yellow | near clip |
  | 98–100 % | red | clipped |

  The scale is SCAI's own. It does not copy Sony's or any other vendor's false-colour table.
* **Zebra.** Stripes where luma ≥ the chosen level (`level% × 255`, rounded). The optional low
  zebra marks luma ≤ its level. The diagonal stripes cover 3/8 of the qualifying pixels and move
  every 2 frames. Since 0.7.2 the stripes on highlights are dark: until then they were white, and could
  not be seen on what they mark. Their width follows the picture (width ÷ 72, at least 8 pixels), and
  the level ends at 100 %, because the 8-bit preview holds nothing above it.
* **Lines on the picture.** Guides, centre mark and focus frames are drawn over a slightly wider dark
  line, so that they also show on white. `MonitorWithCameraTest.marksShowOnAWhitePicture` measures all
  of these marks on an all-white picture.
* **Focus peaking.** Marks a pixel when the largest of its horizontal, vertical and diagonal
  luma gradients exceeds `110 − sensitivity·85`. It works on the processing-resolution image, not
  on the sensor.
* **Exposure.** Each luma level is linearised through the transfer curve (Rec.709 inverse OETF,
  S-Log3, or HLG), then the linear light is averaged and compared with 0.18. Averaging code
  values first would be biased: on a frame that is half 0.09 and half 0.36 linear, the true
  reading is +0.32 EV, but the 0.4.0 code-value method read about +0.16 EV. A pixel counts as clipped at
  code ≥ 253 and as crushed at ≤ 2.

## Live-view limitations (what the camera's output allows)

* **Remote live view (USB PC Remote or Wi-Fi) is a compressed 8-bit JPEG preview.** The camera
  sends it at roughly VGA to XGA size, depending on the camera and the live-view quality setting.
  It is graded by the camera, not raw sensor data.
  * Scopes and exposure readings are a guide. The FX30 live-view size and quality settings have
    not been confirmed on hardware.
  * Peaking can only see detail that survives the down-scaled preview, so it can show focus as
    sharp when it is not.
  * Magnification enlarges the preview; it is not a 1:1 sensor view.
* **JPEG compression effects** were measured with Android's real codec on 75 % bars, sampling
  at the bar centres:

  | JPEG quality | Luma error | Vectorscope offset | False peaking marks in flat areas (max sensitivity) |
  |---|---|---|---|
  | 90 | ≤ 1 code | ≤ 1 px | 0 |
  | 75 | ≤ 1 code | ≤ 1 px | 0 |
  | 50 | ≤ 1 code | ≤ 2 px | 0 |

  JPEG 4:2:0 chroma subsampling blurs colour across edges. On the vectorscope this shows as
  lines between targets; it is not noise in the camera. Real scenes with fine detail will show
  more artefacts than flat bars.
* **The camera's picture profile is not readable over every protocol.** The input profile
  (Rec.709 / S-Log3 / HLG) is set by the user and is not detected from the camera. Signal-mode
  exposure is only correct if it matches the camera.
* **The log→Rec.709 conversion changes the tone curve only, not the colour gamut.** The UI says
  so. Use a LUT for accurate colour.
* **USB Streaming (UVC) or HDMI capture** gives the least-processed signal SCAI can receive. That
  is still 8-bit and depends on what the capture device outputs.
* **Monitoring runs at the processing resolution** (Settings: 640 / 960 / 1280 px wide), not the
  full frame.

## Performance and memory

* The luma plane is computed once per frame and shared by every tool.
* Tools that are switched off cost nothing. With every scope and meter off, the analyzer returns
  early.
* Results use three rotating slots (one on screen, one being written, one spare), so no arrays
  are allocated per frame. A test checks that the count of large buffers stays constant across
  frames.
* The UI reuses one Bitmap per scope.
* A 1D LUT uses a 256-entry table for each channel (the result is identical to the exact path,
  which a test checks). A 3D LUT stays within 2 codes of the exact path.

Per-tool cost at 960×640 (`MonitoringPerformanceTest`, JVM in a build container, **not a
phone**; use it only to compare tools with each other):

| Tool | ms / frame | Tool | ms / frame |
|---|---|---|---|
| Luma plane | 0.25 | False colour | 0.34 |
| Histogram | 0.80 | Zebra | 0.40 |
| RGB histogram | 1.27 | Peaking | 2.20 |
| Waveform (luma) | 0.71 | Exposure | 0.01 |
| Waveform (RGB parade) | 4.30 | **All tools (analyzer)** | **7.44** |
| Vectorscope | 1.77 | | |

Live view never waits for analysis: frames go through a conflated channel on a worker thread
(see [LIVE_VIEW.md](LIVE_VIEW.md)). Real phone timings still need measuring. The pipeline
counters (frames analysed or dropped, main-thread work) are shown in diagnostics for that.

## Validation with known test images

`TestPatterns` provides 75 % colour bars, a grey ramp, uniform patches, hard and soft edges, and
noise. The expected values are computed independently, in double precision, from the BT.709 and
Rec.709 formulas.

| Suite | Checks |
|---|---|
| `MonitoringAccuracyTest` (17) | luma within ±0.51 of exact; bar histograms exact; RGB histogram; waveform of a ramp and a step wedge at the exact levels; parade thirds; vectorscope targets for all 6 bars plus white at the centre; false-colour bands at their boundaries, including 18 % grey; zebra coverage and threshold; peaking (hard edge marked, soft edge and noise not marked); exposure for 18 % grey = 0 EV, +1, −2, linear mean versus code mean, S-Log3 18 % grey = 0 EV; clip/crush; 1D LUT fast path identical; 3D LUT ≤ 2 codes; desqueeze geometry; analyzer allocations constant |
| `MonitoringPerformanceTest` (2, real Android graphics) | per-tool cost; JPEG-compression effect |
| `ScopesRenderTest` (1, real Android graphics) | renders every scope from real analyzer output on bars and a ramp → `docs/screenshots/step6_scopes.png` |
| `TranslationFormatTest` (2) | translated format strings take the same arguments as the English ones |

![Scopes rendered from test images](screenshots/step6_scopes.png)

What the render shows: luma spikes at codes 14, 41, 54, 137, 150, 177 and 191 (the seven bars);
R, G and B spikes at 0 and 191 that coincide, so they draw white; a straight diagonal waveform
for the ramp; parade levels at 0 % and 75 %; each bar's vectorscope dot inside its target box;
and +0.9 EV for a linear 0–255 ramp.

## Bugs (STEP 6)

| Severity | Bug | Root cause | Status |
|---|---|---|---|
| **Critical** | The Monitor screen crashed whenever the exposure meter was on | The caption `"vs 18% grey (%s…)"` was passed to `String.format`, which reads `% g` as a format specifier (`IllegalFormatConversionException`) | Fixed: the `%` is escaped. `TranslationFormatTest` checks every translated format string, and `ScopesRenderTest` renders the meter |
| Medium | Luma read up to 1.2 codes low | The fixed-point BT.709 luma truncated instead of rounding | Fixed: 16-bit coefficients with rounding, within ±0.51 of exact (tested) |
| Medium | The exposure meter read too low on mixed-brightness frames | It averaged code values and then linearised the average; the transfer curve is non-linear | Fixed: each level is linearised before averaging (tested against the exact mean) |
| Low | The RGB histogram was misleading | Each channel was scaled to its own peak, and overlapping channels hid each other | Fixed: one shared scale, additive drawing |
| Low | A false-colour label could be misread as a format string | The label `"18 % grey"` contains `% g` | Fixed: renamed to "Mid grey (18 %)" |

## Unresolved issues

| Severity | Issue | Cause |
|---|---|---|
| — (verification gap) | No tool has been tested with a camera or on a phone | No FX30 or Android device is attached to the build environment. Accuracy is proven only on synthetic test images; real live-view size, JPEG quality and phone timings are unknown (see the checklist below) |
| Low | Some Monitor strings from STEP 3 (live-view paused / restarting / stopped) have no Vietnamese translation | They were added in STEP 3 without table entries. They show in English and do not crash, because they pass `TranslationFormatTest` |
| Low | Signal-mode exposure needs the input profile set by hand | SCAI cannot read the camera's picture profile over every protocol, so a wrong setting gives a wrong EV. The caption names the curve it used |
| Info | Lint: 0 errors, 50 warnings (whole project) | Not triaged in this step. None is an error |

## FX30 hardware checklist (not yet done)

1. Record the live-view size and JPEG quality over USB and Wi-Fi (Diagnostics → Live view).
2. Point the camera at a grey card in Rec.709 (with a correct exposure from the camera's own
   meter). Exposure should read about 0 EV, and false colour should be green.
3. Compare zebra at 95 % with the camera's own zebra at 95+ on the same scene.
4. Switch the camera to S-Log3 and set Input profile = S-Log3. With Scopes measure = camera
   signal, a grey card should read about 41 % in code values and about 0 EV.
5. Check that peaking marks the in-focus plane at 1×, and compare with magnification.
6. Measure frame rate and analysis time with all tools on (Diagnostics counters).
7. Load a known .cube LUT (for example Sony's s709) and compare against the camera or
   Catalyst Browse.
