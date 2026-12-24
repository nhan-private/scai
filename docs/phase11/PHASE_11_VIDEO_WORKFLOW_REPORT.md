# Phase 11 video workflow report

**No camera and no phone were used.** Every hardware result is **NOT VERIFIED**.

## 1. What the Video tab shows

Control → Video now shows, top to bottom:

1. **Workflow card (video).**
   - The camera's reported mode, with a warning if it is a photo mode.
   - The movie, S&Q and HFR modes the camera lists. A tap sends that mode; nothing is sent otherwise.
   - Buttons for Presets, Strip and Support.
2. **Recording card and video controls** (Phase 07/08, unchanged).
3. **Colour card** (new): what the camera records, kept separate from the SCAI-only LUT preview.

## 2. Video shooting modes

| Mode | How SCAI knows | Status |
|---|---|---|
| Movie P / A / S / M | Sony exposure-program values 0x8050–0x8053 | Shown when the camera lists them |
| S&Q P / A / S / M | 0x8059–0x805C and 0x8084–0x8087 | Shown when listed. The S&Q **frame rate** itself has no known PTP property, so S&Q is **Partial** |
| HFR | Tagged as a video mode | Shown when listed |
| Movie Scene, "Movie", Movie F | `EXPO_MOVIE_OTHER` | Shown as video modes |

On bodies where movie mode is chosen with a separate dial or switch, the mode property can be read-only. The card then shows the current mode and says that it is set on the camera.

## 3. Exposure and recording controls

| Item | Status | Why |
|---|---|---|
| ISO, aperture, shutter, EV | Existing (Phase 07) | Verified by read-back |
| Exposure index (EI) | Full / Partial / Unsupported, as reported | Often read-only |
| White balance, Kelvin, WB shift | Existing (Phase 07) | |
| Frame rate, resolution, bitrate | **Partial** | Sony reports them as one combined "movie record setting". Over PTP the values are raw codes, so SCAI can select one but cannot name it or set frame rate, resolution and bitrate separately |
| Codec / recording format | **Partial** | Movie file format is selectable, but its values are raw codes |
| Start / stop recording | Existing (Phase 08) | A recording state is shown only when the camera confirms it ("REC (not confirmed)" otherwise) |
| Recording duration | Existing (Phase 08) | Counted from the camera-confirmed start. It is not the camera's own timecode |
| Disconnect while recording | Existing (Phase 08) | Shows "Connection lost"; SCAI does not guess the camera's state |
| Link to media | Existing (Phase 08) | The movie stays on the card. With MTP, the card browser lists it |

**Presets are not applied while the camera is recording.** A preset that is running stops sending as soon as the camera reports recording. The remaining values are listed as skipped (test `nothingIsSentWhileRecordingAndApplyStopsIfRecordingStarts`).

## 4. Colour workflow: camera versus SCAI view

The colour card shows two separate lines:

| Line | Contents | Source |
|---|---|---|
| **In the camera (recorded)** | WB, Kelvin, picture profile, creative look | The camera's reported values |
| **SCAI view only (not recorded)** | The LUT and its intensity, or "No LUT" | SCAI settings (Phase 10) |

The caption below says that a LUT changes only SCAI's picture, is never sent to the camera or written into its files, and that SCAI changes the picture profile only when you pick one. In code:

- `MonitorPipeline` applies the LUT to the displayed bitmap only.
- No code path sends a LUT to a camera.
- Picture profile changes happen only through the user's own picker, or through a preset the user saved and chose to apply.

Quick switching between colour setups: in-camera WB and picture profile through the existing controls or a video preset; LUT through the Phase 10 quick buttons in Monitor.

## 5. Hardware status

Every item in this report is **NOT VERIFIED** on the FX30 or any other body. Most important to check: which movie / S&Q modes the FX30 lists over USB and Wi-Fi, whether the mode property is writable, and what the picture-profile and record-setting raw codes mean (Phase 07 handoff item).
