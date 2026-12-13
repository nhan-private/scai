# Phase 12 — Format compatibility matrix

Legend: **Verified (JVM)** = exercised by an automated test on the build machine with files the test made itself. **NOT VERIFIED** = not checked on a phone or with files from a real Sony camera. No format is claimed as verified on hardware.

| Format | Recognised & listed | Library thumbnail | Viewer | Metadata | Rename / delete / share / export | Status |
|---|---|---|---|---|---|---|
| JPEG (.JPG) | Yes | Android `loadThumbnail` | `ImageDecoder` ≤ 4096 px | EXIF | Yes (bytes unchanged) | Verified (JVM) for listing, EXIF, rename, delete. Thumbnail and viewer on a phone **NOT VERIFIED** |
| HEIF (.HIF/.HEIC) | Yes (own collection) | Android `loadThumbnail` | `ImageDecoder`, if the phone's codec supports Sony 4:2:2 10-bit HEIF | EXIF via `ExifInterface` (supports HEIF on API 28+) | Yes | **NOT VERIFIED.** Sony 4:2:2 HEIF may not decode on some phones |
| RAW (.ARW; also SRF, SR2, DNG) | Yes (own collection) | Embedded JPEG preview (`ExifInterface.thumbnailBitmap`) | Embedded preview only, labelled as such | EXIF (TIFF-based) | Yes | **NOT VERIFIED.** No full RAW decoder on Android; SCAI does not develop RAW |
| PNG, TIFF | Yes | Android | `ImageDecoder` | EXIF where present | Yes | NOT VERIFIED (not camera formats) |
| MP4 (XAVC S, XAVC HS) | Yes | Android video thumbnail | `VideoView` | Retriever + extractor (codec, fps, bitrate, duration, transfer) | Yes | **NOT VERIFIED.** H.265 4:2:2 10-bit playback depends on the phone |
| MOV | Yes | Android | `VideoView` if supported | Same | Yes | NOT VERIFIED |
| MTS / M2TS (AVCHD) | Recognised by name | — | Not playable in `VideoView` | — | — | Listed only when present in a folder; **not supported for playback** |
| MXF (XAVC Intra on cinema bodies) | Recognised by name | — | Not playable | — | — | **Unsupported** for viewing |

## Camera-side listing (MTP / Wi-Fi content transfer)

The camera list shows whatever the camera lists. Search, type filter and sort use the name and size from that listing only. Each file's thumbnail is the camera's own embedded thumbnail (Phase 08). Status: **NOT VERIFIED with an FX30.**

## Why RAW and HEIF are not claimed
- Android has no ARW decoder, and adding one (LibRaw and similar) would be a large native dependency. The embedded preview is the honest option; the label says so.
- HEIF decoding depends on each phone's hardware HEVC decoder. Sony's 4:2:2 10-bit HEIF is a profile that some decoders do not accept. It must be tested phone by phone; the hardware procedure in the handoff includes it.
