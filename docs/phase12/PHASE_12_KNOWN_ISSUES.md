# Phase 12 known issues

Severity: Critical / High / Medium / Low. **No Critical or High issue is open.** Hardware status for everything: NOT VERIFIED.

| ID | Severity | Issue | Impact | Proposed handling |
|---|---|---|---|---|
| P12-K1 | Medium | HEIF, RAW-preview and video decoding have not been tried on a phone | A format may show no thumbnail or fail to open on some phones | Hardware session (handoff §2). Robolectric cannot decode HEIF or MP4 |
| P12-K2 | Medium | Picture profile, Sony WB preset, video camera model and lens are not shown | Fewer details than the camera's own playback | Needs Sony maker-note / XML sidecar parsing (undocumented). Not guessed |
| P12-K3 | Medium | Transfers → "Clear" deletes SAVED records (Phase 08 behaviour). Those files then lose "From camera", the camera-model filter value and the "Received from" row | After clearing history, older downloads count as "Unknown camera" | Option: keep SAVED rows and only hide them in Transfers. Needs your decision because it changes Phase 08 behaviour |
| P12-K4 | Low | Resolution filter: files in the SCAI private library and in a chosen folder have no size in Android's index, so they count as "Unknown" | Those files are not found by the 4K / Full HD filters | Reading every file's header would slow the library down. Stated in the filter sheet |
| P12-K5 | Low | The camera filter knows only SCAI-received files; other Sony photos in the Gallery count as "Unknown camera" | Filter by model covers only SCAI downloads | By design (no per-file EXIF scan). Stated in the filter sheet |
| P12-K6 | Low | RAW embedded preview ignores EXIF orientation | A portrait RAW preview may appear sideways | Use Rotate in the viewer; fix when tested with real ARW files |
| P12-K7 | Low | MTS and MXF are listed but cannot be played | — | Android has no player for them |
| P12-K8 | Low | Rename of a Gallery file owned by another app needs Android's consent dialog on API 30+, and is impossible on API 29 | An extra tap, or a clear refusal on Android 10 | Android rule |
| P12-K9 | Low | Thumbnails are blank in the Robolectric screenshots | Screenshots show grey tiles | Robolectric limitation; not an app bug. Thumbnails need a device |
| P12-K10 | Low | Date sections use the phone's time zone at view time | Photos shot abroad group by the phone's current zone | Acceptable; EXIF has no reliable zone on all bodies |
| P12-K11 | Low | Three new uses of deprecated (non-mirrored) icons (Sort ×2, RotateRight) | Compiler warnings only | Same icons are already used elsewhere in the app; switch together later |

## Carried over (still open)
- Phase 08 P8-K1: live view pauses during large postview/original downloads. Option B (explanatory note) still waits for your decision.
- Phase 11 P11-K1/K2: cinema features and "Code 0x…" values need FX30 code mapping.
- Phase 10: scopes and LUT not verified on a camera picture.
- Phase 06: the original FX30 4 fps cause is not confirmed on hardware.
