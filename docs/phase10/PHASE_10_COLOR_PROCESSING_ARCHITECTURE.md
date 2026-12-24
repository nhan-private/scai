# Phase 10 — Colour Processing Architecture

This document describes what SCAI does to colour, in which order, and with which assumptions.
**Colour accuracy against a real camera is NOT VERIFIED.** It cannot be until SCAI knows how the FX30
encodes its live view (see §5).

## 1. Three kinds of data

| Name in this document | What it is | Where it lives |
|---|---|---|
| **Camera input** | The decoded live-view JPEG: 8-bit R'G'B', exactly as the camera encoded it | `MonitorFrame.original` (kept only when a transform is active) and the scope copy when *Scopes measure = Signal* |
| **Converted data** | Camera input after SCAI's view transform: either a user LUT, or the built-in S-Log3/HLG → Rec.709 tone curve | the pipeline pixel buffer `px` after `transform()` |
| **Display data** | Converted data plus the overlays drawn on top (zebra, peaking, clip warning, false colour, guides) and display sharpening | the bitmaps the UI draws; overlays are separate layers and never change `px` |

The overlays and false colour use separate bitmaps, so the converted pixels are never overwritten by a
tool.

## 2. Processing order (MJPEG / PTP path)

```
camera JPEG
  → decode (reused bitmap ring)                           camera input (kept as `original` if a transform runs)
  → scale to the processing width (if > 110 % of it)
  → read pixels into px
  → [Scopes measure = Signal] → copy to the scope worker  (scopes see camera input)
  → transform():
        LUT on  → LUT (1D tables, or 3D fixed-point trilinear, 2 row bands)
        else profile S-Log3/HLG → tone table (tone only, no gamut)
        else nothing
                                                           converted data
  → [Scopes measure = Display] → copy to the scope worker (scopes see converted data)
  → overlay bands: zebra → clip warning → peaking (helper thread for the bottom half)
  → false colour layer
  → display sharpening (optional, its own pool)
  → publish MonitorFrame(image, original, overlay, falseColor, scopes)
  → UI: picture (or before/after split), overlays, guides, scope panels
```

**Rules enforced by the code**

1. **At most one view transform.** `transform()` returns right after the LUT, so the tone curve cannot
   also run. Test: `lutReplacesToneConversionAndOriginalIsKeptForCompare`. With S-Log3 selected and an
   inverting LUT, the result is exactly the inverted input.
2. **A LUT is never applied to its own output.** Each frame is decoded afresh into a pool buffer, and
   `px` is refilled from it every frame.
3. **Overlays never feed back.** Tools read `px` or its luma and write to separate layers.
4. **Before/after uses the same frame.** `original` is the decoded bitmap of the frame being shown, not a
   different or later frame.
5. **No camera file is ever processed.** LUTs and tools exist only in the live-view pipeline.

**USB video (UVC) path.** The TextureView shows the untouched picture. When a LUT or log view is on, the
pipeline produces a transformed copy, using the same `transform()`. Before/after and sharpening are not
available on this path (Known Issues P10-K6).

## 3. Colour spaces and transfer functions used

| Stage | Space / transfer | Notes |
|---|---|---|
| Live view JPEG | unknown R'G'B' (8-bit, gamma-encoded) | The camera's choice; SCAI cannot read it from the protocol (§5) |
| Scopes | BT.709 coefficients on the 8-bit code values | Luma Y' = 0.2126R' + 0.7152G' + 0.0722B'; Cb and Cr scaled by 1.8556 and 1.5748 |
| Built-in S-Log3 → 709 | Sony S-Log3 formula → scene linear → soft clip → Rec.709 OETF | **Tone only**: S-Gamut3.Cine primaries are *not* converted. The UI says so and recommends a LUT for colour. |
| Built-in HLG → 709 | ARIB STD-B67 inverse OETF → Rec.709 OETF | Tone only |
| User LUT | whatever the LUT author intended | `.cube` files do not declare it; SCAI applies the LUT to code ÷ 255 within the file's domain |
| Screen | the phone's display, assumed sRGB / Rec.709-like | No ICC or display colour management in SCAI |

## 4. Why no GPU path in Phase 10

The brief allows GPU processing "if beneficial". I measured the CPU path and optimised it instead, for
these reasons:

- **Cannot be verified here.** The build computer has no Android GPU. A shader path (RuntimeShader /
  AGSL on Android 13+, or GLES) cannot be run, profiled or regression-tested here. Untested shader code
  could produce wrong colours or crash on the user's phone. Phase 09 made the same decision for the same
  reason.
- **The cost was cut on CPU instead.** The fixed-point 3D path brought LUT time from 11.6 to 8.2 ms per
  960 px frame on the 4-core host and freed about 25 % CPU (§6 of the LUT report).
- **Measured fit.** At 30 fps the frame budget is 33 ms. LUT only costs about 14 ms p50 end to end, and
  LUT + waveform + vectorscope about 15 ms.

The phone's cost is unknown, and a phone core is likely slower than this host core. If the hardware
session shows the LUT exceeding the frame budget, the next step is a GPU LUT: a 3D texture lookup in a
fragment shader on the display surface. The handoff document describes that proposal; it is not
implemented.

GPU usage is therefore **not measured**, because no GPU code runs.

## 5. Limits on colour accuracy (what SCAI does not know)

1. **The live view's colour space and gamma.** Sony's PTP live view gives SCAI a JPEG with no colour
   metadata SCAI can rely on. With S-Log3 selected on the FX30, it is **NOT VERIFIED** whether the live
   view carries S-Log3, or a Rec.709-converted preview (as with the camera's "Gamma Disp. Assist").
   The user must set SCAI's *Input profile* or LUT to match what the live view actually shows.
2. **Picture profiles differ.** SCAI does not assume that all picture profiles share one colour space or
   gamma. It reads nothing about the active profile's gamut or gamma from the camera. Phase 07 exposes
   picture profile values only as raw codes.
3. **Full vs legal range.** SCAI treats JPEG codes 0–255 as full range: 0 = black, 255 = white. If the
   camera encodes legal range (16–235), the scopes read about 6 % high at black and low at white. A LUT
   built for legal range will also be offset. NOT VERIFIED for the FX30.
4. **8-bit and JPEG.** Live view is 8-bit with chroma subsampling, so the vectorscope and hue/saturation
   panel show JPEG chroma, not the recorded 10-bit 4:2:2 signal.
5. **Processing resolution.** With a LUT on and a frame more than 10 % wider than the processing width
   (default 960 px), the displayed image is the processed copy at processing width. That is lower
   resolution than the decoded frame; the before/after left half shows the full decoded frame.
6. **Interpolation.** 33-point trilinear LUTs approximate steep curves near black. With a gamma 1/2.2
   test LUT, the error is up to 14 codes below code 8, and within 2 codes above code 32 (measured). This
   is a property of 33-point trilinear interpolation, not specific to SCAI. Tetrahedral interpolation
   (used by some grading tools) would give slightly different results.

## 6. Threads

| Thread | Colour work |
|---|---|
| frame thread (`Dispatchers.Default`, confined) | decode, scale, LUT top band, tone table, overlay top half, sharpening |
| `lv-overlay` helper (1 thread, only on ≥ 4 cores) | LUT bottom band, overlay bottom half |
| scope worker (conflated, skips when busy) | histogram, waveform, vectorscope, hue / saturation |
| UI thread | drawing the bitmaps and scope images only |

Camera communication threads do not do any colour work, so a slow LUT can delay display but never a
camera command or a frame request. The Phase 06 mailbox drops stale frames.
