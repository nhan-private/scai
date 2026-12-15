# Phase 17.5 — Multi-vendor research report

Source numbers refer to `PHASE_17_5_OFFICIAL_DOCUMENTATION_INDEX.md`.

**Network access.** At the start of this phase, this environment's network allowed only Sony, Android, Apple,
Qt and GitHub hosts. On 2026-12-15 a personal environment named "scai" was created, after your approval, which
also allows www.arri.com, www.blackmagicdesign.com, www.red.com, ffmpeg.org and registry.khronos.org.

Three gaps remained even with that access:
- RED redirects to www.reddigitalcinema.com, which is still not allowed.
- Khronos answered HTTP 403.
- The lens makers' sites were never added.

## Summary by vendor

| Vendor | What was read | Finding | Effect on SCAI | Implemented? |
|---|---|---|---|---|
| **Sony** | S1, S2, S3; libgphoto2 (O1) | The SDK has no Android build and its licence forbids modification. A documented PTP command reference exists, but only on application. | Keep SCAI's own PTP stack. Add value tables from O1. Ask you to apply for S3. | Yes: 10 more named properties (Sony protocol report §2) |
| **Google / Android** | A1–A6 | TS supported, M2TS not. Codec profiles are optional per device. No RAW decoder in the platform. | AVCHD via repacking; codec capability report; own ARW decoder | Yes |
| **ARRI** | R1 (false colour spec), R2, R3, R4 | False colour zones are **defined in scene-linear stops relative to 18 % grey and applied to the log-encoded signal**. ARRI's precomputed LogC3 tables put green about −0.15/+0.13 stop around grey and pink at +1 stop. Blue/purple/yellow/red depend on each sensor's noise floor and clip point. | SCAI applied Rec.709 display bands even when measuring an S-Log3 signal: wrong by about 1.5 stops for "+1 stop". | **Yes:** log-aware false colour (video report §3) |
| **Blackmagic** | B1 | The Blackmagic RAW SDK is public, for "Mac OS, Windows and Linux". No public scope or colour-science specification was found on the reachable pages (the developer page returned 404). | BRAW cannot be decoded on Android with the official SDK. It is not a Sony format, so this does not matter for SCAI's cameras. | No (not applicable) |
| **RED** | D1 blocked | Not accessed. FFmpeg's format list (O6) shows "REDCODE R3D … contains JPEG 2000 frames" (older R3D only). | R3D is outside SCAI's Sony scope. It is listed as unsupported with this evidence. | No |
| **FFmpeg** | O5, O6 | MXF (SMPTE 377M) demuxing, MPEG-TS, ProRes decoding and HEVC are all supported. Shipping is LGPL-2.1 if built without `--enable-gpl`/`--enable-nonfree`, with dynamic linking, source distribution and a notice. | The only realistic route to MXF / XAVC Intra playback on Android, but a large native addition (NDK build, about 10 MB+, LGPL obligations). Software decoding of 4K 10-bit 4:2:2 on a phone CPU would not be real-time. | Deferred with a plan (codec report §4) |
| **Khronos** | O7 blocked | Android's own OpenGL ES documentation (A6) was used instead. | GPU decision unchanged (GPU report) | No |
| **Adobe** | Not accessed (no reachable host) | DNG specification not read | Not needed: SCAI decodes ARW directly | — |
| **RAW projects** | O2 lclevy/sony_raw, O3 LibRaw | ARW layouts documented. LibRaw's `sony_arw2_load_raw` and tag parsing were read and SCAI's decoder was checked against them. | Basic ARW decoder implemented | Yes |
| **colour-science** | O4 | S-Log3 constants match SCAI's (95 / 420 / 261.5 / 171.2102946929). It cites Sony's technical summary (S4, blocked here). | Confirms the S-Log3 curve behind S-Log3 → Rec.709 viewing, the exposure meter and the new false colour | Yes (test cross-check) |
| **Lens makers** | Not accessed (blocked) | — | Lens report: lens data comes through the camera body (EXIF) | — |

## What changed in the product because of this research

1. **AVCHD (.MTS/.M2TS) plays in the viewer** on phones whose decoders accept the stream (Android A1/A2).
2. **ARW sensor data can be decoded** (O2, O3), not only its embedded preview.
3. **False colour is correct on S-Log3 / HLG signals** (R1 method, O4 curve).
4. **Ten more Sony properties show real names** (O1).
5. **The diagnostics export shows which video profiles the phone can decode** (A3), which answers
   "will FX30 files play on this phone?" from one export.
