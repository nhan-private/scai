# Phase 11 preset system report

**Hardware: NOT VERIFIED.** Presets were tested against an in-memory session and against the simulated Sony camera over PTP/IP, but not against a real body.

## 1. Rules

| Rule (from the brief) | How it is enforced |
|---|---|
| Store presets on Android | `filesDir/presets.json`, written to a `.tmp` file then renamed. An unreadable file is copied to `presets.json.unreadable` instead of being overwritten |
| Never lose user presets | Atomic write. Corrupt entries are dropped one by one, not the whole file (`presetsSurviveAppRestartAndCorruptEntriesAreDropped`) |
| No default values that change the camera | **SCAI ships no presets** and never creates one on its own. Saving, renaming and deleting send nothing to the camera (`saveRenameDeletePersistThroughTheController`) |
| Check compatibility before applying | `plan()` marks each saved value: Will be sent / Already set / Not reported now / Read-only now / Value not offered / Steps only. The plan is shown before anything is sent and is recomputed whenever the camera's report changes |
| Don't send unsupported commands in bulk | Only *Will be sent* values are sent, **one at a time**, each re-planned against the camera's latest report (a mode change can add or remove settings) |
| Report partial application honestly | Every value gets Confirmed / Already set / Skipped (reason) / Failed (camera's message). "Applied" appears only when every value is confirmed or already set; otherwise "Partly applied: x of y" or "No setting was changed" |
| No duplicate commands | Values already on the camera are not sent. Only one preset applies at a time (`onlyOnePresetAppliesAtATime`). Each value uses the same per-setting lock as the UI controls, so a tap and a preset cannot interleave on one setting |
| Don't disturb shooting and transfer | Not applied while recording; stops if recording starts. Zoom, save destination and postview size are never stored, because the Phase 08 transfer path depends on them |

## 2. What a preset contains

`ShootingPreset(id, name, kind PHOTO|VIDEO, values, cameraModel, createdAt)`.

- `values` are the writable settings the camera reported at save time, using the camera's own value keys and labels.
- Read-only settings are not stored. Neither are step-only settings: a saved value can't be set directly on those.
- Photo presets exclude video-only settings, and video presets exclude photo-only settings.

Value keys are camera-specific, so the plan warns when the preset came from another model. Only values the connected camera offers are sent (`unsupportedValuesAreSkippedWithoutSendingAnything`).

## 3. Apply order

The order is:

1. Shooting mode, then exposure mode (they decide which other settings exist).
2. White-balance mode before Kelvin and shift.
3. Focus mode, then ISO.
4. Everything else, in saved order.

The test `applySendsModeFirstVerifiesEachValueAndReportsComplete` checks this order.

## 4. Verification

Each value goes through `CameraControlsController.setVerifiedExclusive`. It uses the Phase 07 read-back rule: the value counts only when the camera reports it, within 2 s.

- If the camera keeps its old value, the item is **Failed** with "The camera kept X instead of Y".
- If the camera's settings can't be read, the item is **Failed** with "not confirmed".

**Simulator round trip** (`AppIntegrationTest.presetSaveAndApplyRoundTripsThroughTheCamera`, real `AppGraph`, PTP/IP to the simulated camera):

- Saved 14 photo settings.
- Changed ISO and WB through the normal controls.
- Applied the preset: ISO and WB were sent and confirmed; 12 values were already set.
- The simulator's values matched the preset.

Output: `benchmarks/scai-preset-apply-sample.txt`.

## 5. Custom control layout / frequently used settings

**Control → Photo/Video → Strip** chooses and orders the settings on the Monitor exposure strip.

- Stored in `InterfaceSettings.stripLayout` (SharedPreferences JSON "v4.ui").
- `null` means SCAI's default; **Reset layout** returns to it.
- It is a display preference only and never touches the camera.
- Unknown names from older or newer versions are ignored (`stripLayoutDefaultsAndIgnoresUnknownNames`).

## 6. Limits

- Presets cannot hold features SCAI has no command for (Cine EI, base ISO, gamma, S&Q frame rate).
- Picture-profile and record-setting values are raw codes. A preset restores the same code on the same body, but cannot say what it means.
- There is no import/export of presets between phones.
- Presets are applied only while the camera's settings can be read. If they are stale, the plan is blocked with a reason.
