# Phase 11 photo workflow report

**No camera and no phone were used in Phase 11.** Every hardware result is **NOT VERIFIED**. The results below come from unit tests, Robolectric UI tests and the simulated Sony PTP/IP camera.

## 1. Phase gate

The brief allows Phase 11 to start only once Phases 07, 09 and 10 are complete and approved.

- All three are complete, and their reports are in `docs/phase07`, `docs/phase09` and `docs/phase10`.
- Phase 10's test results and build report were written from its final build before any Phase 11 work was committed (commit `bb7b336`).
- **No explicit approval was given** for Phase 09 or 10. As in earlier phases, sending the next phase's brief was taken as approval. This is stated again in the final message so you can correct it.
- Checked before starting: the Phase 06 live-view engine (benchmark unchanged, see `PHASE_11_BUILD_REPORT.md`), the Phase 07 control engine (`CameraControlsController`, `ControlSupport`), Phase 08 shooting and media (`ShootingController`, `VideoController`, `TransferManager`), the Phase 09 monitoring tools and the Phase 10 scopes and LUT.

## 2. Approach: integrate, don't rebuild

Most of what the brief lists already existed from Phases 07 and 08. Phase 11 did **not** reimplement any of it. It added only what was missing:

| Added in Phase 11 | File |
|---|---|
| Per-camera workflow classification: photo modes, video modes, cinema features, exposure lock | `core/camera/WorkflowSupport.kt` |
| Preset system: capture, plan, apply with verification, persistence | `domain/PresetController.kt` |
| Preset apply holds the per-setting lock used by the UI | `domain/CameraControlsController.kt` (`setVerifiedExclusive`) |
| Custom exposure-strip layout (frequently used settings) | `settings/Settings.kt` (`stripLayout`), `ui/components/CameraSettingsUi.kt`, `ui/screens/MonitorScreen.kt` |
| Workflow card, colour card, preset / layout / support dialogs | `ui/screens/WorkflowPanels.kt`, `ui/screens/ControlScreen.kt` |
| Workflow and preset lines in the diagnostics export | `ScaiApplication.kt` |
| Vietnamese strings | `ui/Vi.kt` |

## 3. Photo workflow: what the user gets

The **Control → Photo** tab now shows, top to bottom:

1. **Workflow card.**
   - The camera's reported mode (for example "Camera: M"). The pill is green when the mode is a photo mode and amber when the camera is in a movie mode, with a sentence explaining this.
   - The photo modes the camera itself lists. Tapping one sends that mode, and this is the only time anything is sent.
   - Buttons for **Presets**, **Strip** (exposure-strip layout) and **Support** (what this camera supports).
2. **Photo controls** (Phase 07, unchanged).
3. **Colour card**: what the camera records versus what only SCAI shows (see the video report §4).

### 3.1 Shooting modes (Auto / P / A / S / M)

- Modes come from the camera's exposure-mode value list. `WorkflowSupport.workflowOf` sorts each value into PHOTO (Auto, P, A, S, M, and untagged scene modes) or VIDEO (Movie P/A/S/M, S&Q, HFR).
- Only modes the camera lists are shown. If the camera reports the mode as read-only (set by the mode dial), the chips still show the current mode and a line explains that it can't be changed from SCAI.
- Tested: `modesAreSplitIntoPhotoAndVideoFromTheCamerasOwnList`, `nothingIsListedWhenTheCameraReportsNoModeProperty`, `dialOnlyModeIsPartialAndDiagnosticsSayNotVerified`, and `WorkflowUiTest.modeChipSendsOnlyWhenTapped` (nothing is sent until a chip is tapped).

### 3.2 Exposure

| Item | Status | Notes |
|---|---|---|
| ISO, aperture, shutter, EV, metering | Existing (Phase 07) | Values are the camera's reported values. A change counts only when the camera reports it back |
| Exposure index | Existing (Phase 07) | Shown when reported; often read-only |
| Exposure meter | Existing (Phase 07/09) | Camera meter when reported, plus SCAI's picture-based meter |
| Auto / Manual state | Existing (Phase 07) | Auto toggles on ISO and WB; settings not in effect in the current mode are dimmed, and read-only ones show a lock |
| Body-side changes | Existing (Phase 06/07) | Detected from camera events and polling. While live view runs this can take up to about 2 s (Phase 06 known issue) |
| **Exposure lock (AEL)** | **Unsupported** | SCAI knows only the AE-lock *indication* property 0xD217, whose values are undocumented. No lock command is known, so no button is shown |

### 3.3 Focus

AF-S / AF-A / AF-C / DMF / MF, focus area, focus point (touch AF) and MF drive are shown only when the camera reports them (Phase 07). **Focus magnification on the camera is unsupported**: no PTP command is known. SCAI's digital magnifier (Phase 09) enlarges only SCAI's view.

### 3.4 Capture

Single, continuous, self-timer, bracket (as drive-mode values), image quality including JPEG / RAW / RAW+JPEG / HEIF / RAW+HEIF where the camera lists them, image size and aspect ratio all exist from Phases 07–08. After a capture, the Phase 08 path shows camera → transfer → verify → saved status. Phase 11 did not change that path.

## 4. Presets and strip layout

See `PHASE_11_PRESET_SYSTEM_REPORT.md`.

## 5. Hardware status

| Item | FX30 | Other bodies |
|---|---|---|
| Mode list, photo/video split | NOT VERIFIED | NOT VERIFIED |
| Mode change from the workflow card | NOT VERIFIED | NOT VERIFIED |
| Photo preset save/apply | NOT VERIFIED | NOT VERIFIED |
