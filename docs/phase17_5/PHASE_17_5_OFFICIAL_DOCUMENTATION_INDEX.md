# Phase 17.5 — Official documentation and source index

Every source used in Phase 17.5, as actually accessed from this environment on 2026-12-15. A source that
could not be opened is listed as such; nothing below is quoted from memory as if it had been read.

**Access legend:** READ = fetched and read; HEAD = reached, but only the listing or summary was used;
BLOCKED = refused by this environment's network or by the site; NOT ACCESSED = not attempted.

**Evidence type:** OFFICIAL (manufacturer/standards body), OSS (maintained open-source project),
RE (reverse-engineered by a third party), DERIVED (computed by SCAI from a cited source).

## Sony

| # | Title | URL | Version / date | Access | Type |
|---|---|---|---|---|---|
| S1 | Camera Remote SDK (top page, supported OS / devices, release notes) | https://support.d-imaging.sony.co.jp/app/sdk/en/index.html | v2.02.00, 2026-06-10 | READ | OFFICIAL |
| S2 | Camera Remote SDK licence agreement | https://support.d-imaging.sony.co.jp/app/sdk/licenseagreement/en.html | as served 2026-12 | READ | OFFICIAL |
| S3 | Camera Remote Command (PTP extension) | https://support.d-imaging.sony.co.jp/app/cameraremotecommand/en/index.html | v2.00.00; notice 2026-06-10 | READ | OFFICIAL |
| S4 | S-Gamut3.Cine / S-Log3 technical summary (pro.sony PDF) | https://pro.sony/s3/cms-static-content/uploadfile/06/1237494271406.pdf | — | BLOCKED (HTTP 403 from site) | OFFICIAL |
| S5 | Help Guides (per-model menus) | https://helpguide.sony.net | — | HEAD (used in Phases 13–15) | OFFICIAL |
| S6 | SDK download / release-notes / feature pages | …/app/sdk/en/download.html, release-notes.html, feature.html | — | 404 from site | OFFICIAL |

From S1: the supported OSes are macOS 14.1+/15.1+/26.0+, Windows 11 (x86-64), Linux 64-bit ARMv8, Linux 32-bit
ARMv7 and Linux 64-bit x86. **Android is not listed.** The SDK is free and obtained by application through
regional pro.sony pages.

From S2: the binary library may be redistributed only as part of an application, and the licensee "may not
attempt to derive source code, modify, reverse engineer, decompile, or disassemble".

From S3: the protocol is "Sony's proprietary extension of the ISO standard PTP", with PTP-IP support added on
2024-10-16 and "over 300 types of commands". The 2026-06-10 notice says "Camera Control PTP 2 commands may
become unusable on some models from 2027". Documentation requires an application.

## Google / Android

| # | Title | URL | Access |
|---|---|---|---|
| A1 | Supported media formats | https://developer.android.com/media/platform/supported-formats | READ |
| A2 | MediaDataSource (API 23) | https://developer.android.com/reference/android/media/MediaDataSource | READ |
| A3 | MediaCodecInfo.CodecProfileLevel | https://developer.android.com/reference/android/media/MediaCodecInfo.CodecProfileLevel | READ |
| A4 | ImageDecoder | https://developer.android.com/reference/android/graphics/ImageDecoder | READ |
| A5 | PowerManager (getThermalHeadroom) | https://developer.android.com/reference/android/os/PowerManager | READ |
| A6 | OpenGL ES overview | https://developer.android.com/develop/ui/views/graphics/opengl/about-opengl | READ |
| A7 | USB host, MediaStore, SAF, permissions, background work | developer.android.com guides | READ in Phases 05–16; re-used |

## ARRI

| # | Title | URL | Version / date | Access |
|---|---|---|---|---|
| R1 | ARRI LogC False Color — Exposure Zones and Key, Specification | https://www.arri.com/resource/blob/390448/871b733469a2f2c2099ca51b1516bcd1/arri-logc-false-color-specification-data.pdf | 2025-02-04 (Sean Cooper) | READ |
| R2 | ARRI LogC4 Specification | https://www.arri.com/resource/blob/278790/f3318e8c9c65617d8c5ca3f8b3e32051/2023-05-arri-logc4-specification-data.pdf | 2023-05 | READ (downloaded; not used in code) |
| R3 | ALEXA Log C curve in VFX | https://www.arri.com/resource/blob/31918/66f56e6abb6e5b6553929edf9aa7483e/2017-03-alexa-logc-curve-in-vfx-data.pdf | 2017-03 | READ (downloaded; not used in code) |
| R4 | Log C (image science page; index of the above) | https://www.arri.com/en/learn/image-science/log-c | as served 2026-12 | READ |

## Blackmagic Design, RED

| # | Title | URL | Access |
|---|---|---|---|
| B1 | Blackmagic RAW product page | https://www.blackmagicdesign.com/products/blackmagicraw | READ |
| B2 | Developer page tried | https://www.blackmagicdesign.com/developer/product/camera | 404 from site |
| D1 | RED (www.red.com → www.reddigitalcinema.com) | https://www.red.com | BLOCKED (redirect target not allowed by this environment) |

B1 says: "The .braw SDK is fully documented and publicly available for all developers on Mac OS, Windows and
Linux." Android is not named.

## Open-source projects and multimedia

| # | Project / file | URL | Version | Licence | Access |
|---|---|---|---|---|---|
| O1 | libgphoto2 `camlibs/ptp2/ptp.h`, `config.c`, `ptp.c` | https://github.com/gphoto/libgphoto2 | master, commit 22a5123 (2026-12-14) | LGPL-2.1-or-later | READ (local clone) |
| O2 | lclevy/sony_raw (ARW format notes) | https://github.com/lclevy/sony_raw | v0.55, 2026-05-24 | GPL-3.0 | READ |
| O3 | LibRaw `src/decoders/decoders_dcraw.cpp` (`sony_arw2_load_raw`), `src/metadata/tiff.cpp` | https://github.com/LibRaw/LibRaw | master, 2026-12 | LGPL-2.1 or CDDL-1.0 | READ |
| O4 | colour-science `transfer_functions/sony.py` | https://github.com/colour-science/colour | develop, 2026-12 | BSD-3-Clause | READ |
| O5 | FFmpeg legal page | https://ffmpeg.org/legal.html | as served 2026-12 | — | READ |
| O6 | FFmpeg supported formats | https://ffmpeg.org/general.html | as served 2026-12 | — | READ |
| O7 | Khronos registry | https://registry.khronos.org | — | — | BLOCKED (HTTP 403 from site) |

## Lens manufacturers

The sites of Sigma, Tamron, ZEISS, Samyang, Viltrox, Laowa (Venus Optics) and Tokina were refused by this
environment's network rules (HTTP 403 from the proxy, recorded 2026-12-15). No lens-maker document was read in
this phase. See `PHASE_17_5_LENS_ECOSYSTEM_REPORT.md` for what SCAI can still do through the camera body.

## How the sources were used

- **Copied into SCAI as numbers or facts only:** value tables from O1, tag meanings from O2 and O3, the
  S-Log3 constants (already in SCAI since Phase 10) cross-checked against O4, and the false-colour method
  from R1.
- **No source code** from any of these projects was copied. The ARW decoder is SCAI's own Kotlin. It was
  checked line by line against O3's algorithm, as described in `PHASE_17_5_RAW_AND_VIDEO_CODEC_REPORT.md`.
