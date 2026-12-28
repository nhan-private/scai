# Live view system (STEP 3)

Date: 2026-11-30 · Primary camera: Sony FX30. **No camera or phone was available.** Everything
below is verified with unit and integration tests (real JPEG decoding through the real pipeline
and controller); nothing is verified on the FX30. Section 5 lists what needs hardware.

## 1. How it works

```
CameraSession.liveView()  ──►  MonitorPipeline (Dispatchers.Default)                    ──►  MonitorScreen
  Sony PTP: GetObject(0xFFFFC002)  count → buffer(1)+conflate (newest frame wins)           Canvas: frame read in the
  Remote API: JPEG + frame-info      → decode into reused bitmap (3-buffer pools)           draw phase only; guides,
  UVC: TextureView + YUV analysis    → optional LUT/log curve + analysis at 640–1280 px     focus frames, AF marker
                                     → MonitorFrame (image, overlays, scopes, focus frames)
LiveViewController: demand (acquire/release per screen), restart on session/capability change,
                    retry with backoff, health monitor every 0.5 s → LiveViewStatus
```

* **Real frames only.** The image is always the latest decoded camera frame. With no camera the
  screen shows an explanation, never a placeholder image. When frames stop, the last image is
  dimmed and labelled "not live" (phase `STALLED`). When the session is lost, the image is
  cleared.
* **Latency.** Frames are counted on arrival and pass through a one-slot conflated buffer, so a slow
  decode drops older frames instead of queuing them. What is shown is always the newest frame;
  delay never accumulates. The *pipeline latency* (arrival → displayed) is measured per frame and
  shown in the status. **End-to-end latency (sensor → phone screen) cannot be measured without
  hardware.**
* **Rendering.** The frame `State` is read inside the `Canvas` draw lambda, so the info bar, the tools and the rest of the page do
  not recompose at the frame rate (`LivePageWorkTest`). Layout depends only on the frame *size* (`derivedStateOf`). Since 0.8.0 the
  picture, the guides, the focus marks and each graph have a layer of their own: a new frame records the picture and nothing else.
  Before, it recorded the whole Monitor page with it (40 times for 65 pictures in `StillPartsTest`, now 0 times).
* **What stands still.** Android puts the whole window together for every frame all the same: Compose 1.11 hands the clip of a layer
  over as an outline, and a layer without clip *bounds* counts as a change of everything (`GraphicsLayerV29.applyClip`;
  `RenderNode::damageSelf`, `RenderProperties::getClipDamageToBounds`, read in the sources). So the info bar, the settings, the tools,
  the modes, the shutter row and the tab bar are drawn once and kept as pictures (`Modifier.still`, since 0.8.0). Measured on the
  emulated Android 10 with its software GPU and the simulated camera: drawing one frame took 48 ms instead of 251 ms (0.7.1: 196 ms),
  and SCAI showed 4.9 frames per second instead of 2.9. **This tells how much work is saved, not how fast a phone is.** Upright no
  glass blurs any more either (Android 12 and later): there the picture does not lie behind the controls. Sideways it does, and the
  bars over it are blurred with every frame.
* **Nothing darkens the picture.** Upright the shadow of the info bar ends in the gap above the picture. Until 0.7.2 it lay on the
  upper edge of the picture, up to 13 % darker, just where a sky is judged.
* **Memory.** Each pipeline stage (display, analysis, overlay, false colour) uses a pool of 3 bitmaps, and up to 5 while a
  page falls behind. A bitmap is written again only when no page shows it any more: every page tells the pipeline which
  picture it has drawn (`MonitorPipeline.Viewer`, since 0.7.1). Before that the bitmaps were used in turn, and on a busy phone
  a picture could be overwritten while Android was still drawing it. The pools are released when no screen needs live view. Test result: **12 allocations in total for 40 frames with every
  tool enabled**, and 3 for 400 frames on the decode-only path.
* **A window that Android no longer draws.** Android 10 waits half a second for a free buffer (`CanvasContext`,
  `setDequeueTimeout(500_ms)`). Is the screen composer held up for longer, the window's surface counts as dead and is let go
  (`ThreadedRenderer.draw`), and nothing fetches another one until the window's size or place changes: the picture stands still while
  SCAI goes on. Android 11 waits four seconds and then asks for a new surface itself ("Surface lost, forcing relayout").
  `FrozenWindowGuard` (since 0.7.2, Android 10 only) notices a drawing that was announced and left out, and does the same. Read in
  Android's source (`android-10.0.0_r47`, `android-11.0.0_r1`) and checked on an emulated Android 10 whose display driver was
  stopped on purpose.
* **Threading.** Decoding and analysis never run on the main thread (counter
  `mainThreadFrames`, asserted 0 in tests).

### Health phases (`LiveViewStatus`)
`OFF` → `STARTING` (waiting ≤ 6 s for the first frame) → `LIVE` → `STALLED` (no frame for 2 s; image
dimmed, "Restart" offered) / `RECOVERING` (stream failed; up to 5 restarts with backoff 0.8, 1.6,
2.4, 3.2 s) / `FAILED` (with the reason and a Restart button). Also `NO_CAMERA`, `UNSUPPORTED`
(camera does not report live view) and `EXTERNAL` (UVC/HDMI source). A live-view stream that
ends while the session is still alive counts as an interruption and is restarted. When the link
itself drops, the connection layer reconnects (STEP 2) and live view resumes automatically on the
new session. The info bar shows resolution and fps, turning amber when not live.

## 2. Features

| Requirement | Implementation |
|---|---|
| Actual camera live view | Sony PC Remote (USB/Wi-Fi PTP), legacy Remote API (Wi-Fi), UVC/HDMI capture (external camera) |
| Landscape / portrait, orientation | Layout recomputed from the view size (rotation is handled without activity restart). Image rotation in 90° steps and mirroring (Monitoring tools); anamorphic desqueeze 1.33–2.0× |
| Full screen | Hides SCAI's navigation **and Android's status/navigation bars** (swipe shows them briefly) |
| Preview layout | **Fit** (whole frame, letterboxed) or **Fill** (crop to fill the screen); info bar on/off |
| Rule of thirds, quarters, crosshair | Grid picker |
| Diagonals | Corner-to-corner guides (combinable with any grid) |
| Square and custom grids | Square grid with 2–12 rows (square cells, centred); custom 2–12 × 2–12 |
| Aspect-ratio guides | 2.39, 1.85, 2:1, 4:3, 1:1, 4:5, 9:16 with masks. **Grids and safe areas follow the active aspect area** |
| Safe areas | Classic 90/80 % or modern 93/90 % (action/title) |
| Centre mark | Small centre cross |
| Focus-area indicators | Touch-AF marker drawn at the touched point **in frame coordinates**, so it stays on the subject when zooming or panning. Colour follows the camera's reported focus state (Sony focus indication 0xD213 / Remote API `focusStatus`). **Camera focus/face/tracking frames** are drawn where the protocol provides them: the legacy Remote API live-view frame-information packets (`setLiveviewFrameInfo`), parsed per Sony's API reference |
| Overlay visibility | Master "Overlays" switch hides all guides at once; per-guide toggles, guide opacity, and a focus-indicator toggle; all persisted |
| Tap-to-focus | Only when the camera reports `TOUCH_AF`. **Fixed:** the tapped point is now converted with the exact inverse of zoom, pan, rotation and mirroring (previously wrong whenever the view was zoomed, panned, rotated or mirrored) |
| Pinch-to-zoom | Digital magnification 1–8× of the live view (labelled "Digital magnification"), pan **clamped** so the frame never leaves the screen, double-tap 1×/3×. Optical lens zoom buttons appear only when the camera reports `ZOOM` (Remote API power-zoom bodies) |

## 3. Tests

`./gradlew testDebugUnitTest`: **138 tests, all passing** (3 consecutive runs). New in STEP 3:

| Suite | Covers |
|---|---|
| `LiveViewGeometryTest` (9) | Fit/fill rectangles; desqueeze and rotation aspect; **tap mapping is the exact inverse for 2 layouts × 4 rotations × mirror × 50 random zoom/pan cases**; known corners under rotation and mirroring; taps outside the frame ignored; zoomed tap; pan clamping; focus-box mapping |
| `GuideGeometryTest` (9) | Thirds positions; quarters, crosshair, custom counts; square cells; diagonals; aspect masks with guides inside the delivered area; safe-area presets; master switch; settings persistence (and 0.3.0 JSON defaults); Remote API frame-information parsing incl. malformed data |
| `LiveViewHealthTest` (3) | Every phase; stale frame → STALLED; first-frame timeout |
| `LiveViewPipelineTest` (9, real JPEG decode) | Frames delivered and LIVE with fps, focus frames carried, pipeline latency; **400-frame burst: newest frame displayed, 3 bitmaps allocated**; stopped stream → STALLED; **two stream failures → recovered**; permanent failure → FAILED after 5 attempts, Restart works; **session loss clears the image**; camera without live view → UNSUPPORTED (stream never started); release stops the stream and frees buffers; processing cost with every tool on |
| `LutBomTest` (1) | LUT with a UTF-8 byte-order mark (lint fix in `Lut.kt`) |
| `TransferManagerTest` (+2) | Startup races found while testing (see below) |

### Also fixed in this step (found by the test suite)
* **Transfer shown as "receiving" after it was saved:** at app start, the transfer history loaded
  from the database overwrote newer in-memory state of a transfer that had just started (for
  example, a capture delivered right as SCAI opens). History now only fills entries that are not
  already in memory.
* **A transfer started during app start could be marked "Interrupted (app was closed)"** in the
  stored history: the clean-up now only affects transfers created before this app start.

Lint: **0 errors** (was 6 at STEP 0).

**Measured on the JVM, not on a phone** (relative baseline only): 1024×683 frame decode ≈ 1.5 ms,
full analysis (peaking, zebra, false colour, histogram, waveform, vectorscope, exposure, S-Log3
curve) at 960 px ≈ 16 ms per frame.

## 4. Hardware-dependent limitations

* **FX30 live view over PC Remote is a compressed JPEG preview**, served on request. Its
  resolution, frame rate and latency depend on the camera and the link (USB 2 vs USB 3, Wi-Fi).
  They are not documented by Sony for this protocol and are **unmeasured**. Scopes and peaking on
  it are indicative, not reference-grade.
* **No camera focus frames over PC Remote (FX30).** Sony does not document the focus/face frame
  data in the PTP live-view object, so SCAI shows only the touch-AF point and the reported focus
  state there. Frame overlays work only with the legacy Remote API.
* **Tap-to-focus coordinates** for PC Remote use the 640×480 AF-area grid documented by
  libgphoto2. The mapping from SCAI's normalised point is tested; whether the FX30 interprets it
  the same way is **unverified**.
* **Full-resolution video** needs USB Streaming (UVC, up to 1080p59.94 on USB 3.2, 720p on USB 2.0
  per Sony) **and** a phone that exposes external cameras to apps. Many phones do not; SCAI
  reports this. While streaming, the FX30 disables its network functions and Picture Profile.
* **End-to-end latency, real fps, GPU rendering cost, thermal behaviour and battery drain** can
  only be measured on a phone with the camera.

## 5. Requires physical testing

1. FX30 USB Remote Shooting: live view appears; note the resolution and fps in the info bar, and the decode/analysis times from the diagnostics report.
2. Leave live view running 30 min (with tools on): phase stays LIVE, no memory growth (Android Studio profiler), no thermal throttling.
3. Open the camera's MENU or playback while live view runs: SCAI must show STALLED ("not live"), then recover.
4. Pull the USB cable / walk out of Wi-Fi range: image cleared, reconnection, live view resumes.
5. Tap-to-focus at the corners, with 4× zoom + pan, rotated 90° and mirrored: the camera focuses where tapped (if the FX30 reports touch AF 0xD2DC).
6. Rotate the phone during live view; full screen in both orientations; Fit/Fill.
7. USB Streaming on this phone (external camera support) and an HDMI capture card.
8. Older body with the Remote API: focus/face frames match the camera's own display.

## 6. Remaining issues

| # | Issue |
|---|---|
| L1 | All performance figures are JVM measurements; on-device profiling is pending. |
| L2 | Analysis runs on the CPU at the processing resolution (≈16 ms/frame on the JVM). A GPU path (shader-based scopes/LUT) is a later optimisation (STEP 6/10). |
| L3 | Bitmap reuse with 3 buffers can, in theory, briefly tear if the UI stalls for more than two frames while decoding continues. It cannot crash. |
| L4 | Tap, pinch and pan gestures are covered by geometry tests. There is no UI-automation test of the gestures themselves. |
| L5 | Long explanatory texts added in STEP 3 are English-only; short labels are translated to Vietnamese. |
