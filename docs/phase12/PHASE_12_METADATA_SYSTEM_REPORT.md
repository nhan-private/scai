# Phase 12 — Metadata system report

Rule from the brief: **never infer missing values; say where each value came from.** Every row in the info panel is a `MetaRow(label, value, source)`, and the panel groups rows by source:

| Source (`MetaSource`) | Shown as | Where it comes from |
|---|---|---|
| `FILE` | Read from the file | EXIF (`ExifInterface`) for photos; `MediaMetadataRetriever` and `MediaExtractor` for video |
| `ANDROID` | From Android | Name, MIME, size, location, dimensions and date added, as indexed by MediaStore or the file system |
| `TRANSFER` | From SCAI's transfer record | The camera model and connection that delivered the file, its name on the camera, and the SHA-256 recorded when it was verified |

A value that is not present is **left out**, not filled with a guess. If nothing could be read from the file at all, the panel says "No metadata could be read from the file."

## Photo fields

| Brief field | Row | Source | Notes |
|---|---|---|---|
| File name | File | Android | — |
| File format | Format | Android | From extension, then MIME |
| Resolution | Pixels (from file); Dimensions (from Android) | File / Android | Both shown when both exist |
| File size | Size | Android | — |
| Date & time | Captured (EXIF DateTimeOriginal); Added | File / Android | — |
| Camera model | Make, Camera | File | Also "Received from" (transfer record) |
| Lens model | Lens | File | EXIF LensModel. Sony writes it for E-mount lenses; not checked on real files |
| ISO | ISO | File | — |
| Aperture | Aperture | File | Shown as f/x |
| Shutter speed | Shutter | File | Shown as 1/n below 1 s |
| Focal length | Focal length, Focal length (35mm) | File | — |
| White balance | White balance | File | **Only Auto or Manual.** Standard EXIF has nothing more; the actual preset is in Sony's maker note, which SCAI does not decode |
| Picture profile | — | — | **Not shown.** It is not in standard EXIF; it would need Sony maker-note parsing (undocumented). Not guessed |
| Also shown | Exposure comp., Metering, Program, Flash, GPS, Software | File | Only if present |

## Video fields

| Brief field | Row | Source | Notes |
|---|---|---|---|
| File name, size | File, Size | Android | — |
| Resolution | Resolution | File | `MediaMetadataRetriever` |
| Frame rate | Frame rate | File | `MediaExtractor` video track `KEY_FRAME_RATE`. Absent if the container does not declare it |
| Codec | Codec | File | Track MIME → "H.264 / AVC", "H.265 / HEVC", etc. Unknown MIMEs are shown as-is |
| Bitrate | Bit rate (container) | File | Android reports the **average for the whole container** (video + audio). Labelled as such |
| Duration | Duration | File | — |
| Camera model | Received from | Transfer | Sony MP4s do not carry the model in standard tags (it is in an XML sidecar file); not read |
| Lens | — | — | Not in standard MP4 tags. Not shown |
| Recording format | Container, Transfer (HLG / PQ / SDR) | File | Transfer characteristic needs API 30+ |

## Tests (Robolectric; files made by the test, not by a camera)

`LibraryRepositoryTest.metadataIsLabelledByWhereItCameFrom` writes a JPEG with real EXIF tags, then checks:
- camera, lens, f/2.8, 1/50, ISO 800, 35 mm, −0.7 EV and "Manual" WB, all with source FILE;
- file name and format with source ANDROID;
- "Received from ILCE-FX30" with source TRANSFER;
- that **no** picture-profile row and **no** GPS row appear when the file has none.

Video metadata could not be tested here: Robolectric cannot create or parse MP4. **Sony FX30 photo and video files: NOT VERIFIED.**
