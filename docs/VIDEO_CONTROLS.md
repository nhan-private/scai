# Video controls (STEP 5)

Date: 2026-11-30 · Primary camera: Sony FX30. **No camera or phone was available.** "Verify all
supported controls against the Sony FX30" therefore **could not be done in this step**. Every
control and recording behaviour below is verified against a simulated Sony camera (protocol level)
and in a rendered UI test; section 6 is the FX30 checklist.

## 1. What is actually documented

Sony does not publish its PTP remote-control properties. SCAI's reference is **libgphoto2**
(`camlibs/ptp2/ptp.h`, `ptp.c`, `config.c`; read again for this step):

| Need | libgphoto2 | Consequence in SCAI |
|---|---|---|
| Start/stop recording | `MovieRecButtonHold` 0xD2C8, value **2 = on, 1 = off** | Used as-is. Whether the camera treats this as a level or as a button press is **not documented**; SCAI confirms the result instead of assuming it |
| Recording state | `MovieRecordingState` **0xD21D**, name only, **values undocumented** | SCAI *learns* the values from its own commands (section 3) |
| Movie / S&Q / HFR exposure modes | Full value table (16- and 32-bit) | Movie P/A/S/M, S&Q P/A/S/M, HFR, F modes labelled and tagged |
| Movie file format, recording setting (resolution / frame rate / bitrate), picture profile, AF tracking sensitivity | `FileFormatMovie` 0xD241, `RecordingSettingMovie` 0xD242, `PictureProfile` 0xD23F, `AFTrackingSensitivity` 0xD255, **names only** | Shown and settable **when the camera reports them**, using the camera's own values, labelled as codes ("Code 0x101"), with a note that Sony does not document them |
| Remaining recording time, slot status, overheating | `MediaSLOT1/2…` 0xD248–0xD24A / 0xD256–0xD258, `DeviceOverheatStatus` 0xD251, names only | Named in "All camera properties" (raw values); not interpreted |
| Codec, bitrate, S&Q frame rate as separate settings | none | Not offered separately. Resolution/frame rate/bitrate appear to be combined in 0xD242, which is shown raw |
| Focus transition speed | none | **Not supported** (stated in the UI) |
| In-camera focus magnifier | `FocusMagnifier` 0xD2CB, status/ratio 0xD22D/0xD22F (no value semantics) | Not used. Focus magnification is SCAI's digital live-view zoom (Monitor) |

### Value-table corrections (also affect STEP 4)
While checking libgphoto2 for this step, several labels SCAI had inherited from 0.4.0 turned out to
be wrong. They are now fixed and pinned by `SonyValueTablesTest`. Values were never affected,
because they always come from the camera's own list.

* Exposure modes 0x8015–0x8018 are Macro / Hand-held Twilight / Night Portrait / Anti Motion Blur,
  **not** "Movie P/A/S/M". 0x8041 is Sweep Panorama, **not** "S&Q P". Movie = 0x8050–0x8054,
  HFR = 0x8080–0x8083, S&Q = 0x8084–0x8087, plus a 32-bit form on newer bodies.
* Self-timer: 0x8005 = **2 s**, 0x8003 = **5 s**, 0x8004 = **10 s** (2 s and 10 s were swapped).
* Exposure brackets follow libgphoto2's encoding (C/S × 0.3–3.0 EV × 3/5/9). Lock-on AF areas,
  DRO/DRO+/HDR 1–6 EV, HEIF qualities and tracking focus-indication states were added.

## 2. Controls (Control tab → Video)

| Area | Controls |
|---|---|
| Recording | REC button, status (Standby / Starting / ● REC / Stopping / not confirmed / Connection lost), duration, "Confirmed by the camera" or why not |
| Recording modes | Movie P / A / S / M, S&Q P / A / S / M, HFR, as offered by the camera (grouped: Still / Movie / S&Q / HFR) |
| Video exposure | ISO (Auto switch), aperture, shutter speed, exposure compensation, EI when reported |
| Video focus | Focus mode (AF-C / MF expected; others if offered), focus area incl. Lock-on AF (tracking), AF tracking sensitivity (raw), touch AF + MF drive + AF hold (focus panel), **Focus Peaking toggle** (shown on the live view), digital magnification in Monitor |
| White balance | Same as photo (presets, Kelvin, shift) |
| Recording settings | Movie file format, recording setting (resolution / frame rate / bitrate), picture profile: as the camera's codes, settable only when the camera allows it remotely (otherwise locked: "use the camera's menu") |

All controls behave as in STEP 4: only reported settings and values, read-back verification,
inline errors, locks with reasons, and "not offered" information.

## 3. Recording confirmation and state synchronisation

`MovieStateTracker` (pure, unit-tested) interprets 0xD21D **without assuming its values**:

1. Before a start/stop command SCAI re-reads the camera's properties (fresh baseline).
2. If the value changes after **start** (A → B), the camera confirmed; SCAI learns *B = recording,
   A = idle*. **Stop** confirms (and learns) the same way.
3. Once learned, **REC pressed on the camera body** is recognised ("Recording started on the
   camera"). Before learning, such a change is reported as unknown, never guessed.
4. No change within 3 s → **"The camera did not confirm the recording change"**. If the mapping is
   known, SCAI shows what the camera actually does. This covers a camera that treats 0xD2C8 as a
   toggle button: tested, the stop is detected as not confirmed and SCAI keeps showing *recording*.
5. A camera that does not report 0xD21D still records; the status says the camera does not report
   its recording state, and nothing is marked confirmed.
6. The learned mapping is remembered per camera body for the app's lifetime, so after a
   reconnection SCAI knows whether the camera is still recording.

**Connection loss while recording** (`VideoController`): the recording is kept as
*Connection lost* with its start time ("the camera normally keeps recording to its card"). After
reconnecting to the same body:
* still recording (confirmed) → continues, and the duration continues from the original start;
* idle (confirmed) → "The recording ended while SCAI was disconnected";
* unknown → "SCAI cannot tell whether the camera is still recording — check the camera's REC indicator".

These outcomes stay visible until resolved; they are not erased by routine status updates (a bug
found and fixed in this step). Double presses while starting/stopping are ignored. The Capture tab's
record button uses the same controller.

## 4. Tests

`./gradlew testDebugUnitTest`: **199 tests, all passing** (3 consecutive full runs). New in STEP 5:

| Suite | Covers |
|---|---|
| `VideoProtocolTest` (10, simulated camera; recording-state values deliberately arbitrary 0x10/0x20) | Start/stop confirmed by the camera; camera REC button followed only after learning (never guessed before); toggle-semantics camera → stop not confirmed, real state shown; camera without 0xD21D records unconfirmed; **reconnection knows the camera is still recording**; movie and S&Q modes grouped and settable; 32-bit exposure modes encoded in 4 bytes; recording settings set with the camera's codes; locked recording setting not sent; video focus AF-C/MF |
| `MovieStateTrackerTest` (6) | Learning, camera-initiated changes, unconfirmed timeout, missing property, mapping across reconnection, already-in-state |
| `VideoControllerTest` (8) | Unavailable without movie capability; waits for confirmation; double press ignored; unconfirmed; unreported state; **connection loss → resume with original start**; ended while disconnected; unknown after reconnect; outcomes survive routine updates |
| `SonyValueTablesTest` (7) | Value labels and tags pinned to libgphoto2 (self-timer, brackets, 16/32-bit exposure modes, DRO/HDR, lock-on, raw codes) |
| `VideoControlsUiTest` (1) | Video panel rendered (`build/screenshots/step5_video_controls.png`); REC button action |

Also fixed: live view no longer restarts its stream when two triggers coincide (screen opened while
connecting); restarts are now idempotent and only an explicit retry forces one.

## 5. Limitations

* **Nothing verified on the FX30.** In particular: whether 0xD2C8 = 2/1 starts/stops recording on
  the FX30, whether it reports 0xD21D, and which video properties it exposes and allows remotely.
* Recording settings, picture profile and AF tracking values are **codes, not names**. SCAI will add
  names only after they are observed on the camera (FX30 diagnostics), never by guessing.
* No separate codec / bitrate / S&Q frame-rate controls (no documented properties).
* No focus transition control; no in-camera focus magnifier control.
* Remaining recording time and overheating status are shown raw in "All camera properties" only.
* Movie files cannot be transferred in Remote Shooting (PC Remote) mode; use MTP (STEP 7).

## 6. FX30 verification checklist

1. Camera in movie mode, USB Remote Shooting: export diagnostics. Is 0xD21D present? Which of 0xD241/0xD242/0xD23F/0xD255 are present, with which values and writable flags?
2. Start/stop from SCAI: the camera records; SCAI shows "Confirmed by the camera"; the trace shows the 0xD21D values.
3. Press REC on the camera after one SCAI start/stop: SCAI follows.
4. Pull the cable while recording: SCAI shows "Connection lost"; the camera keeps recording (confirm on the camera); reconnect → SCAI resumes the recording state.
5. Change movie/S&Q modes, ISO, aperture, shutter and focus from SCAI; compare with the camera.
6. For each recording-setting code, note the camera's menu value, so names can be added from facts.
