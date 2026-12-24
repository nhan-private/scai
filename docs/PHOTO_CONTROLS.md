# Photography controls (STEP 4)

Date: 2026-11-30 · Primary camera: Sony FX30. **No camera or phone was available.** Every setting is
tested on its own at protocol level against a simulated Sony camera, and the panel is rendered in
a UI test. Nothing is verified on the FX30 (section 5).

> **Reference screenshots:** none were received in this conversation (only the 0.4.0 APK), so the
> panel follows the written specification and SCAI's existing design. Please send the screenshots
> and the layout will be matched in STEP 8 (UI redesign).

## 1. Principles

* **The camera is the source of truth.** A control appears only if the camera reports the
  property. Only the values the camera lists are selectable, in the camera's order. A new value
  is shown only after the camera reports it back (read-back verification, STEP 1). A change the
  camera ignores produces "The camera kept X instead of Y" on the control itself.
* **No invented values.** SCAI attaches a *meaning* (tag) to values it can identify, such as "ISO
  AUTO", "AF-C" or "colour temperature". Tags come from libgphoto2's Sony value tables (PC Remote)
  and Sony's Camera Remote API reference (legacy Wi-Fi). Unknown values are still listed, with
  their raw hex code, so nothing the camera offers is hidden. A wrong label can never send a wrong
  value, because the value always comes from the camera's own list.
* **Unsupported is shown as information, not as a button.** When the camera's values are
  identifiable, each control lists the standard modes this camera does **not** offer (e.g. "Not
  offered by this camera: AF-A"). Nothing is shown when SCAI cannot tell.
* **Locked settings explain why.** Read-only in the current mode shows a lock and a reason, e.g.
  aperture "Set by the camera in S mode". Settings the camera disables are dimmed. Kelvin is
  inactive unless white balance is colour temperature.

## 2. What is implemented

| Area | Controls | Interaction |
|---|---|---|
| Exposure mode | P / A / S / M, plus Auto/movie/S&Q modes if the camera lists them | Chips. Read-only when the camera reports it so (then: "Changed on the camera") |
| ISO | Camera's ISO list + **Auto switch** (ISO AUTO); last manual value restored when Auto is switched off | ◀ ▶, slider, Auto |
| Aperture, shutter speed | Camera's lists (F-numbers, 1/x and seconds, BULB) | ◀ ▶, slider when ≥ 5 values |
| Exposure compensation | Camera's list (signed 16-bit, e.g. −1.0 … +1.0) | ◀ ▶, slider |
| Exposure index (EI) | Shown when the camera reports Sony property 0xD216 | ◀ ▶ / read-only as reported |
| Focus mode | AF-S, AF-A, AF-C, DMF, MF (those offered) | Chips |
| Focus area | Wide, Zone, Center, Flexible Spot S/M/L, Expand Flexible Spot, … (Sony 0xD22C, if reported) | Chips / picker |
| Focus point, touch AF, AF/MF assist | Touch-to-focus on the preview (mapping fixed in STEP 3), AF hold button (half-press), MF drive near/far with fine and large steps, focus peaking and digital magnification in Monitor | Existing focus panel, now inside the Focus section |
| White balance | Auto, Daylight, Shade, Cloudy, Incandescent, Fluorescent (variants), Flash, Colour temp./filter, Custom, Underwater (those offered) | Chips |
| Kelvin | Camera's colour-temperature range (e.g. 2500–9900 K in 100 K steps); active only in colour-temperature WB | ◀ ▶, slider with numeric value |
| WB shift | A–B (Sony 0xD21C) and G–M (0xD210), when reported | ◀ ▶, slider |
| Metering | Multi, Center-weighted, Spot (standard/large), Entire screen avg., Highlight | Chips |
| DRO / Auto HDR | Off, DRO Auto, Lv1–Lv5, Auto HDR (those offered) | Chips |
| Drive mode | Grouped: Single, Continuous (Hi/Mid/Lo…), Self-timer, Exposure bracketing, WB bracketing, DRO bracketing, *Other modes reported by the camera* | Grouped chips |

**Every control has:** the current value, previous/next buttons (disabled at the ends of the list
and while a change is in flight), a slider for scales with ≥ 5 values (the camera is asked only
when the finger lifts), a busy indicator, and an inline error. **Older bodies** that only accept
relative ±1 steps (Sony "form none" properties) step with SetControlDeviceB.

Where it lives: Control tab → **Photo** (new default tab). The previous per-property grid remains
under *All* for every other camera property.

### Code
* `core/camera/CameraSession.kt`: `ValueTag`, `PropOption.tag`, `CameraProp.currentTag`, new `PropId`s (EI, WB shifts).
* `core/sony/SonyProps.kt`: value tags; focus-area (0xD22C) and A–B shift (0xD21C) codes; DRO and focus-area labels.
* `core/remoteapi/RemoteApiCamera.kt`: tags for the Remote API's documented value strings.
* `domain/PhotoControls.kt`: builds the controls from the camera's properties (pure).
* `domain/CameraControlsController.kt`: `step`, `select`, `setAuto`, per-control `pending` and `feedback`.
* `ui/screens/PhotoControlsPanel.kt`: `PhotoControlsContent` (stateless) + `PhotoControlsPanel` (view-model wrapper).

## 3. Tests

`./gradlew testDebugUnitTest`: **167 tests, all passing.** New in STEP 4:

| Suite | Covers |
|---|---|
| `PhotoSettingsProtocolTest` (16), **one test per setting** over PTP/IP | Exposure mode P/A/S/M; ISO steps + Auto on/off (manual value restored); aperture and shutter; **negative EC encoded as INT16**; focus modes and focus area; **WB presets → Kelvin becomes active → 3200 K set from the camera's range → back to Auto WB**; WB shift signed steps; metering incl. Highlight; **DRO levels as UINT8**; drive groups incl. bracketing, unknown value kept as hex; EI read-only (nothing sent); read-only aperture in S mode (nothing sent); **change ignored by the camera → NOT_APPLIED shown on the control**; **value refused by the camera → CAMERA_REFUSED**; **step-only body uses relative steps**; changing one setting leaves all others unchanged |
| `PhotoControlsTest` (11) | Only reported settings, in order; ISO Auto as a toggle; ends of list; slider threshold; read-only reasons per exposure mode; disabled → inactive; Kelvin only with colour-temperature WB (no guessing when WB is unknown); step-only; drive grouping with nothing dropped or added; "not offered" only when determinable; Auto only for ISO/WB |
| `PhotoControlsUiTest` (2) | Renders every setting from Sony property data (screenshot `build/screenshots/step4_photo_controls.png`); buttons call the right actions; disabled buttons do nothing |

> **Update (STEP 5):** several Sony value labels inherited from 0.4.0 were corrected against
> libgphoto2 (self-timer durations, exposure-mode and bracket labels); see VIDEO_CONTROLS.md §1.

## 4. Known limitations

* **Value labels and tags for Sony PC Remote come from libgphoto2's tables**, not from Sony
  documentation (Sony does not publish them). The FX30 may report values that are not in the
  tables: they appear with their hex code and still work, but have no tag. For example, an
  untagged white balance means Kelvin activation falls back to the camera's own enabled flag.
* **WB shift and focus-area semantics** (0xD21C, 0xD210, 0xD22C) are unverified on the FX30.
* **The FX30 is a cinema-line body.** Which still-photo properties it exposes over Remote
  Shooting, and whether they are writable in movie mode, is unknown until tested.
* **Focus magnification is digital** (live-view zoom). Sony's in-camera focus magnifier is not
  exposed by a documented PC Remote property.
* Bracketing and self-timer **settings** are set on the camera; the shutter (Capture tab) then
  shoots accordingly. Capture behaviour per drive mode is part of STEP 7.

## 5. Requires physical testing (FX30)

1. Connect over USB Remote Shooting in still mode; export diagnostics (full property table with codes and values).
2. For each setting in section 2: change it in SCAI and confirm on the camera's screen; change it on the camera and confirm SCAI follows within about 1 s.
3. Switch P/A/S/M on the camera: aperture/shutter lock and unlock with the right reason.
4. White balance → colour temperature: the Kelvin slider works; WB shift values match the camera's grid.
5. Drive modes including bracketing: labels match the camera.
6. Repeat in movie mode to see which still settings remain available.
