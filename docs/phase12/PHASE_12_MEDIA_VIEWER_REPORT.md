# Phase 12 — Media viewer report

The viewer is the existing full-screen pager from Phase 08, extended. **Hardware status: NOT VERIFIED** (no phone in this environment). The viewer was compiled and its code paths reviewed; the Robolectric UI test covers the library around it, not playback or gestures.

| Feature | Status | How it works |
|---|---|---|
| Full-screen photo, swipe between files | Existing | `HorizontalPager`, one page preloaded on each side |
| Zoom / pan | Existing | Pinch to zoom (1–8×), double-tap toggles 2.5×, pan only while zoomed |
| **Rotate** | **New** | Turns the view in 90° steps (animated). **View only**: the file and its EXIF orientation are never changed. Resets when you swipe to another file |
| **LUT before / after** | **New** | Shown only when a LUT is selected in Monitoring (Phase 10). Applies that LUT at the monitor's intensity to a copy of the decoded image (at most 2048 px on the long edge) on a background thread. Tap again for "before". A "LUT preview (view only)" label is shown while it is on. The file is never changed |
| Video player | Existing | Android `VideoView` with system controls; starts only when tapped, and only on the visible page |
| **Image / video information** | **Extended** | Grouped by source: *Read from the file* / *From Android* / *From SCAI's transfer record*. See the metadata report |
| Favourite, share, save to Gallery | Existing | — |
| Delete | **Now confirmed** | Opens the same dialog as the library |

## Decoding

| Format | Viewer path | Verified here? |
|---|---|---|
| JPEG | `ImageDecoder`, at most 4096 px on the long edge, software bitmap | JVM decode only. **Phone: NOT VERIFIED** |
| HEIF / HIF | `ImageDecoder` (API 28+). Depends on the phone's HEVC decoder | **NOT VERIFIED.** Robolectric cannot decode HEIF |
| RAW (ARW) | **The embedded JPEG preview** (`ExifInterface.thumbnailBitmap`), falling back to Android's thumbnail. A "Embedded RAW preview — the original RAW file is unchanged" label is shown | **NOT VERIFIED.** Android has no ARW decoder |
| MP4 (XAVC S / XAVC HS) | `VideoView`. H.264 plays on most phones. H.265 4:2:2 10-bit (XAVC HS from FX30) needs a phone decoder that supports it | **NOT VERIFIED** |
| MTS / MXF | Not supported by Android's player | Listed only, no playback |

Memory: the viewer holds the current page and its neighbours (at most 3 decoded images of up to 4096 px each, about 64 MB at the worst case). The LUT copy is at most 2048 px (16 MB). Bitmaps are released when the page leaves composition. **On-device memory was not measured.**

## Known limits
- No pinch-zoom inside the LUT comparison (zoom works on whichever image is shown).
- Rotation is not applied to video.
- The viewer does not read EXIF orientation for the RAW embedded preview. A portrait RAW may show its preview sideways; use Rotate. (Listed as P12-K6.)
