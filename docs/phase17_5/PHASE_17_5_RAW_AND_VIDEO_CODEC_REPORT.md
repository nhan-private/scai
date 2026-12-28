# Phase 17.5 — RAW and video codec report

## 1. RAW (ARW)

**Before:** only the JPEG preview embedded in the file was shown (Phase 12/13). The Phase 17 matrix said
"PARTIALLY IMPLEMENTED — embedded preview only".

**Research:**
- **lclevy/sony_raw (O2):** structure of the raw SubIFD: CFA photometric 32803, CFA pattern 0x828E (RGGB on
  documented bodies), black 0x7310, white 0xC61D, tone curve 0x7010, crop 0x74C7/0x74C8. It also lists the
  ARW versions: 2.1/2.3 (uncompressed or "cRAW"), 4.0 (lossless LJ92, from α1, 2021), 5.0 (α9 III / α1 II)
  and 6.0 ("lightweight raw", α7 V).
- **LibRaw (O3):** `sony_arw2_load_raw` was read. It decodes 16-photosite blocks: 11-bit max and min, 4-bit
  index of each, 7-bit deltas shifted by `sh`, then `RAW(row,col) = curve[pix << 1]`. `tiff.cpp` builds the
  0x7010 curve with slopes 1, 2, 4, 8, 16 and reads 0x74C7 as (left, top) and 0x74C8 as (width, height).

**Implementation:** `core/media/ArwDecoder.kt`, about 330 lines of Kotlin, no NDK, no third-party code.
- **Decodes:**
  - uncompressed ARW (Compression 1, 16-bit words, 12–14-bit data);
  - compressed ARW 2.x cRAW (Compression 32767, 8 bpp).
- **Refuses, with a reason:**
  - tiled data (ARW 4.0+ lossless);
  - several strips;
  - packed 12-bit;
  - any byte count that does not match the layout.
- **Output:**
  - 2×2 CFA "superpixel" (no interpolation), averaged down to ≤ 3000 px on the long edge;
  - grey-world white balance from unclipped pixels, gains limited to 0.5–4;
  - no camera colour matrix (Sony stores white balance and matrix data in an encrypted private block);
  - sRGB curve;
  - EXIF orientation applied.
- **UI:** a new "Decode RAW data" button in the viewer, shown only for RAW files. The label states "Basic RAW
  decode (uncalibrated colour) · … — the file is unchanged". On failure it says why and keeps the embedded
  preview. The file is opened read-only.

**Tests (`ArwDecoderTest`, 8 tests + 1 opt-in timing):**
- cRAW block round trip (200 random blocks, error within the format's own quantisation);
- the ILCE-9 tone-curve knee points (8000/10400/12900/14100, from O2);
- an uncompressed neutral grey level exact to ±2/255;
- CFA position and white balance;
- a cRAW file through the tone curve;
- crop order (left/top);
- size limit;
- refusal of tiled, packed and non-TIFF files.

**Timing (this 4-core build host, JVM):** a 6240 × 4160 uncompressed 14-bit frame (FX30 still size) took
100–171 ms per decode over 5 runs, output 1560 × 1040. Phone timing is NOT VERIFIED.

**Limits:**
- Lossless ARW 4.0+ and ARW 6.0 "lightweight" are not decoded. An LJ92 tiled decoder needs real files to
  verify the tile layout, and none were reachable.
- Colour is uncalibrated.
- The pixel layout has been checked only against files built to the same layout description (O2/O3). Real FX30
  ARW decoding is **NOT VERIFIED** (hardware plan step 7).
- The FX30's default compression setting is not documented in the sources read.

## 2. AVCHD (.MTS / .M2TS)

**Before:** UNSUPPORTED ("not playable by Android VideoView").

**Research:**
- Android supports MPEG-TS with 188-byte packets (A1).
- AVCHD uses 192-byte packets: a 4-byte arrival timestamp followed by a standard TS packet (Blu-ray/AVCHD
  format, as reflected in the MPEG-TS family). FFmpeg also lists MPEG-TS (O6).

**Implementation:** `core/media/M2tsDataSource.kt`.
- A `MediaDataSource` presents the file as 188-byte TS, mapping each virtual byte to
  `first + (p/188)·192 + 4 + p%188`, without copying or writing anything.
- It detects packet size from ≥ 5 sync bytes.
- `LibraryScreen.AvchdPlayer` (MediaPlayer + TextureView) plays it. Tap pauses or resumes.

**Tests (`M2tsDataSourceTest`, 3):** detection of M2TS, TS and non-TS data; a byte-exact virtual stream across
awkward read sizes; a trailing partial packet is ignored.

**Limits:**
- AVCHD video is H.264 High and audio is usually AC-3. Android does not guarantee either (A1), so playback
  depends on the phone.
- If the phone cannot decode the file, the viewer shows "This phone cannot decode this video…".
- NOT VERIFIED on a phone.

## 3. Other formats

| Format | Status | Evidence |
|---|---|---|
| JPEG | Platform decoder (unchanged) | A4 |
| HEIF (incl. Sony 4:2:2 HEIF) | Platform decoder where `isMimeTypeSupported("image/heif")`. Now recorded in the export. | A1, A4 |
| MP4 XAVC S (H.264, 8-bit 4:2:0) | Platform, normally fine | A1 |
| MP4 XAVC S / S-I / HS 10-bit 4:2:2 | Depends on the phone's declared profiles (now listed in the export) | A1, A3 |
| MXF (XAVC Intra on FX6/FX9) | **Not playable on Android.** No platform MXF extractor. The viewer explains this. | A1; FFmpeg supports MXF (O6) |
| ProRes, ProRes RAW | Not produced by the FX30. No platform decoder. FFmpeg decodes ProRes (O6). | O6 |
| R3D, BRAW | Not Sony formats. The R3D SDK was not accessed. The BRAW SDK is Mac/Windows/Linux only. | B1, O6 |

## 4. FFmpeg option (for MXF, AC-3 audio and 10-bit 4:2:2 software decoding) — deferred

- **What it would solve:** MXF demuxing, AC-3 audio, and decoding H.264/HEVC profiles the phone's hardware
  rejects.
- **Cost:**
  - an NDK toolchain (not installed here; downloadable from dl.google.com);
  - a cross-compiled LGPL build (no `--enable-gpl`);
  - a JNI bridge;
  - about +10 MB per ABI.
- **LGPL obligations (O5):** dynamic linking, shipping the exact source, a notice in the About box, and no
  reverse-engineering ban in the EULA. AC-3 patents should also be checked.
- **Benefit limit:** software decoding of 4K 10-bit 4:2:2 is not real-time on phone CPUs, so it would be a
  preview or seek-only player.
- **Decision:** not in this phase (decision log D17.5-6). It is a self-contained follow-up, if you want MXF.
