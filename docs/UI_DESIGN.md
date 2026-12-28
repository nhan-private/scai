# STEP 8 — UI/UX redesign

> **Replaced in 0.7.0-beta.** The current look, icons and motion are described in [`docs/design/`](design/README.md).
> This report stays as the record of STEP 8. What it says about functions, panels and interaction still holds.

The goal is a professional monitor first and an app second: the camera's state is readable at a
glance, every adjustment works the same way, and glass effects never cost frames or legibility.

**Screenshot status.** The reference screenshots mentioned in STEP 4 and STEP 8 were never
received. The panels follow the functional patterns those references describe (Monitor+ Pro's
bottom tool strip and value rulers, Creators' App's grouped setting choices) and Apple's design
language. They do **not** copy any product's artwork or layout.

The screenshots below are renders of the real app (MainActivity) under Robolectric, with a
**scripted test camera** (`ScriptedCamera`, test sources only). Its properties go through the
same Sony property conversion that real camera data takes, and its live view is a synthetic scene.
It has not been seen on a phone with a real camera yet.

| Monitor (portrait) | ISO panel | White balance panel | Drive mode panel |
|---|---|---|---|
| ![](screenshots/step8_monitor_portrait.png) | ![](screenshots/step8_panel_iso.png) | ![](screenshots/step8_panel_wb.png) | ![](screenshots/step8_panel_drive.png) |

![Monitor (landscape)](screenshots/step8_monitor_landscape.png)

## Main monitoring screen

| Area | Content |
|---|---|
| Info bar | Link (USB/Wi-Fi), camera model, live-view fps (resolution too on screens ≥ 600 dp), battery, card shots / minutes, exposure-meter EV, REC timecode with tally |
| Live view | Portrait: anchored under the info bar, with the picture as the viewport, so zoom, pan and tap-to-focus stay centred on it. Landscape: full-bleed, with controls floating over it |
| Scopes dock | Histogram, RGB histogram, waveform, vectorscope, exposure meter, false-colour legend (STEP 6) |
| **Exposure strip** (new) | Mode · Shutter · Aperture · EV · ISO · EI · WB (Kelvin when set) · Focus (with AF state dot) · Metering · DRO · Drive. Only settings the camera reports are shown, and every value is the camera's own |
| Tool strip | Monitoring tools, overlays, peaking, zebra, false colour, waveform, grid, fit/fill, focus assist, lens zoom (if reported), video source |
| **Capture controls** (new) | Record and shutter buttons, shown only when the camera reports MOVIE_RECORD / STILL_CAPTURE. Holding the shutter shoots a burst when the camera reports CONTINUOUS_SHOOTING. Portrait: at the end of the tool strip. Landscape: a column on the right edge |

Interaction rules:

- A tap on the picture first closes any open panel; only then does it set touch-AF. This stops
  focus being moved by accident while adjusting.
- Panels open above the strip and never resize the live view.
- Tapping a strip cell toggles its panel, and the open setting's cell is highlighted.

## Adjustment panels

One component (`AdjustmentPanel`) serves ISO, aperture, shutter speed, exposure compensation,
exposure index, white balance (with Kelvin), focus mode, metering, DRO, drive mode and shooting
mode (P/A/S/M). The monitor's exposure strip, the Capture screen's drive-mode chip and the
Control tab's cards are all built from the same `PhotoControl` model.

- **Scales** (ISO, aperture, shutter, EV, EI, Kelvin) show the camera's own values on a ruler. A
  tap selects a value and ‹ › step through them. Scrolling only browses, so a fling can never send
  a burst of camera commands. Auto (ISO AUTO) is a separate toggle.
- **Modes** (WB, focus, metering, DRO, drive, shooting mode) show the camera's own values as
  choices, grouped by meaning (for example, drive: single / continuous / self-timer / bracketing).
- **States.** Read-only settings show a lock and the reason (for example, aperture in S mode).
  Settings not in effect are dimmed. A change shows a spinner until the camera confirms it, and a
  refusal is shown in red on the panel. Standard modes this camera does not offer are listed for
  information only.
- Older bodies that accept only relative changes get ‹ › only.

## Design system

- **Theme:** dark by default. Black background with neutral ambient light. Blue means connected.
  Red is used only for the recording tally and errors; before this step, red was also the idle
  background, so it looked like recording.
- **Type:** system sans in display, title, headline, value, caption and label styles. Monospace
  for measured values (fps, timecode, battery).
- **Colour roles:** amber for focus, selection and pending changes; green for good or focused;
  orange for warnings; red for recording and errors.
- **Glass:** large panels (info bar, strip, adjustment panels, scopes) blur what is behind them
  with RenderEffect on API 31+. **Small controls no longer do.** Each blurring surface over live
  view costs a GPU blur pass per frame, and the tool strip alone had 10 or more, so icon buttons
  now use a denser tint without blur. The blur effect object is created once per radius instead
  of on every draw. With Reduce transparency, or on API 29–30, the glass becomes near-opaque.
- **Motion:** short springs for press, selection and panel entry. Reduce motion is respected. The
  only continuous animation is the REC tally pulse.

### Motion details (0.5.2-beta)

Every animation is one-shot, starts only when something changes, and goes through the `Motion`
specs, so **Reduce motion** turns each one into an instant change (verified by `MotionTest`).

| Where | What it does | Cost |
|---|---|---|
| Tab switch | Slides in the direction of the tab order (left/right on phones, up/down in the landscape rail), with a slight scale-in | one `AnimatedContent`, only while switching |
| Exposure strip and adjustment panel values | The new value rolls up when it is later in the camera's list and down when it is earlier (e.g. a faster shutter), clipped to the cell | `AnimatedContent` per value, idle when values are unchanged |
| Value ruler | The selected pill colour cross-fades | `animateColorAsState` |
| Shutter button | A ring expands and fades from the button on each press (red for video, white for photo); 420 ms | one `Animatable` drawn in the existing Canvas |
| Live view | The first picture fades in after connecting or switching source; later frames draw at full opacity with no extra work | one float, static after the fade |
| Library grids and transfer list | Items fade in, fade out and slide to new positions when the list changes (new capture, delete, transfer finishing) | `Modifier.animateItem`, only on list changes |

No animation runs over the live-view frame loop, scopes or overlays, and there are no blur, shader or
per-frame effects. The APK size is unchanged: no animation libraries or assets were added.

**Bug fixed in this pass (Medium, accessibility):** `Motion.plain()` is not composable, so it could
not read the Reduce motion setting and always returned a spring. All 23 existing call sites, including the panel and
sheet transitions, kept animating with Reduce motion on. The theme now publishes the setting to
`Motion.reduced`, and `plain()` returns `snap()` when it is set.

## Bugs (STEP 8)

| Severity | Bug | Root cause | Fix |
|---|---|---|---|
| Medium | The monitor screen showed no camera exposure, white-balance or focus information, and had no shutter or record button | Those controls existed only on the Control and Capture tabs | Exposure strip, adjustment panels and capture controls on the monitor |
| Medium | Every glass icon button over live view ran its own backdrop blur on every frame (10+ GPU blur passes per frame) | `GlassSurface` always sampled the backdrop | `sampleBackdrop = false` for icon buttons; blur effect cached |
| Low | In tests, every UI test after the first rendered a stale graph from an earlier test's Application (a test validity problem, not one that affects users) | The default `AndroidViewModelFactory` is a process-wide singleton bound to the first Application it sees | The ViewModel is created with an explicit factory bound to the current Application. A regression test runs in the same JVM order |
| Low | Portrait live view was centred in empty space under the controls | The live-view layer always filled the whole screen | Viewport between the info bar and the controls, anchored at the top |
| Low | Idle background looked like recording (red) | Recording-red was also used as the idle colour | Neutral idle colour |
| Low | The info bar cut off battery and card information on phones | Resolution and fps took the space | Resolution only on screens ≥ 600 dp (**correction, 2026-12-01: it is not in the exported Diagnostics report either; see docs/research/SCAI_CURRENT_COMPATIBILITY_GAP_ANALYSIS.md G17**) |
| Low | The Capture screen's drive-mode chip used a generic list (no read-only, pending or grouping states) | It predates the PhotoControl model | Uses the shared adjustment panel |

No Critical or High bug is open.

## Unresolved issues

| Severity | Issue | Cause |
|---|---|---|
| — verification gap | Not seen on a phone with a real camera. Real blur cost and frame rate with every panel open are unmeasured | No device or camera is attached. Robolectric renders without GPU blur |
| Low | On phones in portrait the tool strip scrolls (5 of 10 icons visible) | Width. Icons have content descriptions and on/off states, but no visible labels |
| Low | The Control tab keeps its full card list rather than one panel per setting | Deliberate: it is the complete reference view of every setting. It uses the same model and actions as the panels |
| Low | Glass tint adapts to the picture's *average* brightness, not to the area behind each panel | Adapting per region would need a luminance read-back per surface per frame. The strip uses the densest tone so its values stay readable |
