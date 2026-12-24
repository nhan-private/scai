# Phase 10 — Advanced Scopes Report

**Scope:** waveform monitor, vectorscope, hue / saturation distributions and scope configuration in SCAI's
live-view monitoring. **Hardware status: NOT VERIFIED.** No Sony camera or Android phone was attached.
Every result here comes from exact test images on the build computer (4-core host JVM, Robolectric).

## 1. Phase gate

The user did not explicitly approve Phase 09. As in Phases 07–09, I treated sending the Phase 10 brief
as approval, and I record that here. Phase 08 "Option B" (a note in the UI explaining that live view
pauses while a capture is transferred) has still not been answered. It is not implemented.

Before changing code I reviewed the following:

| Reviewed | Finding relevant to Phase 10 |
|---|---|
| Phase 04 architecture | Monitoring tools run on the frame thread; scopes run on their own conflated worker |
| Phase 06 live-view engine | The 1-slot mailbox and latest-frame rendering mean scope work can be skipped but cannot queue up |
| Phase 07 control engine | Not touched |
| Phase 08 media | Not touched; LUTs never apply to camera files |
| Phase 09 tools | Luma, RGB overlay and RGB parade waveforms, the vectorscope with targets and skin line, and the LUT parser already existed |

## 2. What was already there (Phase 03–09) and what Phase 10 added

| Requirement | Before Phase 10 | Phase 10 |
|---|---|---|
| Luma waveform | yes | unchanged; graticule labels added |
| RGB Parade | yes | unchanged (now tested against the single-channel waveforms) |
| RGB overlay waveform | yes | unchanged |
| Red / Green / Blue channel waveform | no | **added** (`ScopeMode.RED/GREEN/BLUE`) |
| Waveform scale | none (unlabelled lines) | **added**: percent of full scale, or 8-bit codes (`WaveformScale`) |
| Waveform position / size / opacity | fixed | **added** for the whole scope dock: 4 positions, 3 sizes, opacity 30–100 % |
| Real-time vectorscope | yes | unchanged accumulation |
| Colour targets, skin-tone line | yes | targets now scale with the zoom; targets outside the scope are not drawn |
| Vectorscope zoom | no | **added**: 1× / 2×. The zoom affects the display only; the accumulator stays at 1× |
| Hue distribution, saturation distribution | no | **added**: "Hue / saturation" panel (36 hue bins of 10°, 20 saturation bins of 5 %) |
| Waveform only / vectorscope only / both | yes (independent toggles) | unchanged; the hue/saturation panel is a third independent toggle |
| Configuration saved | toggles only | position, size, opacity, scale, zoom and panel are all persisted in `MonitorSettings` |

## 3. How each scope is computed

All scopes read the pixels the pipeline actually received. Nothing is pre-drawn and there is no
demonstration data. The Phase 06/09 *Scopes measure* setting (Display or Signal) is unchanged, so the
scopes can read either the displayed image (after LUT or log view) or the camera picture.

| Scope | Input | Maths | Output |
|---|---|---|---|
| Luma waveform | 8-bit R'G'B' | BT.709 luma in 16-bit fixed point `(13933R + 46871G + 4732B + 32768) >> 16` (within 1 code of 0.2126/0.7152/0.0722; tested) | per output column, a count of pixels at each level 0–255 |
| R / G / B waveform | 8-bit R'G'B' | the channel's own code value, no weighting | same |
| RGB parade | 8-bit R'G'B' | three channels, each third of the scope showing the full image width, compressed 3:1 | same |
| Vectorscope | 8-bit R'G'B' | BT.709 Cb = (−29R − 99G + 128B)/256, Cr = (128R − 116G − 12B)/256; plane x = 128 + Cb, y = 128 − Cr (edge = |Cb| or |Cr| of 0.5). Frames over 400,000 px are sampled at every 2nd pixel on both axes | 256 × 256 density plane |
| Hue | vectorscope accumulator | angle atan2(Cr, Cb), 0° = +Cb (3 o'clock), counter-clockwise, 10° bins. Pixels below 2 % saturation are excluded because they have no meaningful hue | 36 counts |
| Saturation | vectorscope accumulator | distance from the centre ÷ 128 × 100 % (100 % = scope edge), 5 % bins; anything beyond 100 % goes in the last bin | 20 counts |

**Waveform graticule.** The trace is always in 8-bit codes, where the top row is 255. The scale setting
changes only the labels. PERCENT labels lines at 0/25/50/75/100 % of full scale. CODE8 labels lines at
0/64/128/191/255. Each line sits at code ÷ 255 of the height, so a label and the trace always agree.
Neither scale is IRE or a legal-range (16–235) reading. Remote live view is a JPEG and SCAI does not
know whether the camera encodes it in full or legal range (see the Colour Processing Architecture §5).

**Vectorscope 2×.** Each display pixel reads the accumulator cell halfway towards the centre. 75 % colour
bars (about 75 % radius) leave the scope at 2×, which is expected: 2× is meant for low-saturation scenes
such as skin and greys. The test `vectorscopeZoomOnlyMagnifiesTheDisplay` checks both behaviours.

## 4. UI integration (no redesign)

Everything lives in the existing Monitoring screen, using its existing glass panels and chips.

- **Scope dock:** the existing bottom row of scope panels can now sit at the bottom or the top, left or
  right (`Scope position`), at three sizes (`Scope size`) and with adjustable opacity (`Scope opacity`).
  At the top it is placed below the info bar or banner, so it does not cover them.
- **Tools panel → Scopes:** waveform mode (6 modes), waveform scale, vectorscope zoom, hue/saturation
  panel, position, size, opacity, and a one-line note explaining the vectorscope's axes.
- **Vietnamese:** every new label has a Vietnamese entry in `Vi.kt`.
- **Rendered:** `ScopesRenderTest.phase10Scopes` renders the new scopes from real analyzer output on
  colour bars and a ramp (`docs/phase10/benchmarks/phase10_scopes.png`). That render exposed two
  defects, both fixed:
  1. The "0" graticule label was clipped. Labels are now measured and kept inside the panel.
  2. The render test drew 2× targets on a 1× accumulator. The test fixture was wrong, not the app: the
     app passes the same zoom to both.

  The full Monitor screen was also rendered with a scripted camera (`MonitorWithCameraTest.phase10ScopesLutAndLibrary`):
  - the LUT before/after split with parade, vectorscope and hue/saturation;
  - the tools panel and its Scopes and Colour sections;
  - the LUT library;
  - LUT information.

  The images are in `docs/phase10/benchmarks/phase10_*.png`. Those renders found two more defects (a
  tiny preview thumbnail; "0 KB" for small files), both fixed. These are JVM renders, not a phone.

## 5. Accuracy

See `PHASE_10_SCOPE_ACCURACY_TESTS.md`. In short, on exact test images:

- Single-channel waveforms place every pixel at its exact channel code.
- The parade equals the three single-channel waveforms.
- Hue and saturation bins match double-precision BT.709 maths to within 1.5° and 1.2 % for every bar.

This verifies the arithmetic only. It does **not** verify colour accuracy against a camera, because
the camera's live-view encoding is unknown (NOT VERIFIED).

## 6. Performance (host JVM, not a phone)

| Scenario | p50 latency | CPU | Scope runs / skipped |
|---|---|---|---|
| no scopes | 3.9 ms | 13 % | — |
| luma waveform | 5.6 ms | 24 % | 120 / 0 |
| red-channel waveform | 5.4 ms | 24 % | 120 / 0 |
| vectorscope | 5.7 ms | 22 % | 120 / 0 |
| vectorscope 2× + hue/saturation | 5.5 ms | 23 % | 120 / 0 |
| parade + vectorscope | 5.4 ms | 36 % | 120 / 0 |

Scopes run on their own worker, so the frame thread only pays for a copy (about 1.5–2 ms here).
Details are in `PHASE_10_PERFORMANCE_BENCHMARKS.md`.

## 7. Changed files (scopes)

- `core/analysis/MonitorTools.kt`: R/G/B single-channel waveform, `WaveformGraticule`, vectorscope zoom and null output, `hueSaturation`, hue/saturation tables.
- `core/analysis/FrameAnalyzer.kt`: `ScopeData.hueHist / satHist / chromaSamples`; runs the vectorscope when either the vectorscope or the hue/saturation panel is on.
- `settings/Settings.kt`: `ScopeMode` R/G/B, `WaveformScale`, `ScopePosition`, `ScopeSize`, `vectorscopeZoom`, `hueSatPanel` (persisted, with safe fallbacks).
- `ui/screens/MonitorScreen.kt`: dock position, size and opacity, graticule labels, `HueSaturation`, zoomed targets, Scopes controls.
- `ui/Vi.kt`: Vietnamese strings.
