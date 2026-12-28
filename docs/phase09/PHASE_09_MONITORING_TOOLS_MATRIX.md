# Phase 09 monitoring tools matrix

## Column meanings

- **Status:** *Existing* = present before Phase 09 and re-checked in this phase; *New* = added in Phase 09; *Improved* = changed in Phase 09.
- **Software test:** the algorithm was checked on controlled, exact test images (unit tests). This is **[SIM]**: it says nothing about a camera.
- **Hardware:** every tool is **NOT VERIFIED** on a real camera and phone. No camera or phone was available in this phase.

## A. Exposure monitoring

| Tool | Status | Adjustable | Reference / meaning | Software test | Hardware |
|---|---|---|---|---|---|
| Zebra | Existing | On/off | Striped; marks pixels at or above the level | Marks only at or above the level; 3 of every 8 diagonals are striped | NOT VERIFIED |
| Zebra level | Existing | 70–100 % of full scale (until 0.7.1 up to 105 %, which never marked anything), plus a low zebra for shadows at 0–20 % | Percent of 8-bit luma (255 = 100 %) | Level boundary exact (93.7 % not marked at 95 %, 95.3 % marked) | NOT VERIFIED |
| Highlight warning | **New** | On/off, 80–100 % (default 98 %) | Solid red at or above the level; overrides zebra | Every pixel at or above the level and none below (exact on a 256-step ramp) | NOT VERIFIED |
| Shadow warning | **New** | 0–20 % (default 2 %; 0 = off) | Solid blue at or below the level | Exact on a ramp; pixels in between are untouched | NOT VERIFIED |
| False colour | Existing | On/off, opacity 20–100 % | Fixed bands of luma %: 0–2 crushed, 3–9 near black, 38–44 mid grey (18 % on Rec.709), 52–58 skin / +1 stop, 93–97 near clip, 98–100 clipped. Other levels are shown as dimmed grey. A legend is shown in the scopes dock | Each band maps correctly; Rec.709 18 % grey falls in the mid-grey band | NOT VERIFIED |
| Exposure meter | Existing | On/off | Average **linear** light relative to 18 % grey, using the Rec.709, S-Log3 or HLG curve; also clipped % and crushed % | 0 EV at mid grey; stop counting; linear averaging; S-Log3 curve | NOT VERIFIED |

**Reference and limits (shown in the app):**
- All levels are percent of the live view's **8-bit, full-range** luma (BT.709 Y′), not of the camera's recorded signal.
- Remote live view is a compressed JPEG preview, so readings are a guide.
- With S-Log3 live view, a fixed percent such as 98 % does not mean the same exposure as on Rec.709. To judge a log signal, set "Scopes measure: camera signal" and use the exposure meter, which applies the S-Log3 curve.

## B. Focus monitoring

| Tool | Status | Adjustable | Software test | Hardware |
|---|---|---|---|---|
| Focus peaking | Existing | On/off | Hard edges are marked; soft focus and sensor-like noise are not (sensitivity 50 %) | NOT VERIFIED |
| Peaking colour | Existing | 5 colours | – | NOT VERIFIED |
| Peaking sensitivity | Existing | 0–100 % (gradient threshold 110 → 25 codes) | Monotonic | NOT VERIFIED |
| Peaking noise filter | **New**, on by default | On/off | Keeps **every** mark on straight edges (3 contrasts × 3 sensitivities). On sparse noise it removes 53–82 % of false marks; on dense noise about 3–25 % | NOT VERIFIED |
| Focus magnification | Existing (digital only) | Pinch up to the maximum zoom, double-tap, or the "Focus assist" button (4×) | Geometry tests | NOT VERIFIED |
| Focus area | Existing | On/off ("Focus indicators") | Shows focus frames the camera reports, plus the touch-AF marker | NOT VERIFIED; depends on the camera reporting frames |

Camera-side focus magnifier: no documented PTP command was found (Phase 07). SCAI magnifies the **live view image**, so detail is limited by live-view resolution, and the app says so on screen.

## C. Histogram

| Tool | Status | Software test | Hardware |
|---|---|---|---|
| Luminance histogram | Existing | Exact counts on colour bars | NOT VERIFIED |
| RGB histogram (overlaid) | Existing | Exact per-channel counts | NOT VERIFIED |
| Red / Green / Blue channel | **New** (channel selector) | Uses the same exact channel counts; a single channel is drawn on its own scale | NOT VERIFIED |

Histograms come from the live pixels of each analysed frame. No stored or simulated data is ever drawn.

## D. Composition

| Tool | Status | Adjustable | Software test |
|---|---|---|---|
| Rule of thirds | Existing | Grid type | Geometry |
| Grid overlay (quarters, square, custom 2–12 × 2–12, diagonals) | Existing | Yes | Geometry |
| Centre cross | Existing (grid type "Crosshair") | – | Geometry |
| Centre marker | Existing | On/off | Geometry |
| Safe area: Action safe / Title safe | Existing; labels clarified | 90/80 % or 93/90 % | Geometry |
| Aspect ratio guides | Existing + **new 1.90:1 (DCI) and 1.66:1** | 2.39, 2.0, 1.90, 1.85, 1.66, 4:3, 1:1, 4:5, 9:16 | Geometry, including DCI |
| Custom frame guide | **New** | 0.50–3.00 : 1 | Geometry |
| Guide colour | **New** | 5 colours | – |
| Guide opacity | Existing | 15–100 % | – |
| Saving the layout | Existing | All guide settings are stored in the app's settings and survive a restart. There are no named presets | JSON round-trip test |

Hardware for all composition tools: NOT VERIFIED. They are drawn by the UI from geometry only.

## E. Image display

| Tool | Status | Notes | Software test |
|---|---|---|---|
| Digital zoom | Existing | Pinch, pan, double-tap; display only | Geometry |
| Flip | Existing (horizontal mirror) | Vertical flip = rotate 180° + mirror | Geometry |
| Rotation | Existing | 90° steps | Geometry |
| Anamorphic desqueeze | Existing | 1.33, 1.5, 1.6, 1.8, 2.0× | Display aspect test |
| Display sharpening | **New** | 0–100 %; display only; off by default | Exact overshoot on an edge, flat areas unchanged, banded equals single pass |
| Screen lock | **New** | Lock button; a long press unlocks; Back is blocked while locked; not saved | Compiled only. **Not run on a device** |

Sharpening and the LUT / log view do not apply to a USB video-class (UVC/HDMI) source unless a view transform is on, because that source is shown by a TextureView. See the known issues.

## Running tools together

All tools can be switched on at once. Nothing is disabled automatically. See the [benchmarks](PHASE_09_PERFORMANCE_BENCHMARKS.md) for the measured cost of combinations [SIM].
