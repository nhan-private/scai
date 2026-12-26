# Phase 17.5 — Sony protocol research

Source numbers refer to `PHASE_17_5_OFFICIAL_DOCUMENTATION_INDEX.md`.

## 1. What can actually run on Android

| Route | What it is | Android? | Evidence | Decision |
|---|---|---|---|---|
| Camera Remote SDK (`Cr_Core` binary) | Sony's C++ library: USB, wired LAN, Wi-Fi | **No.** It is not built for Android. Linux ARMv8 is listed, but Android's libc (bionic) is not glibc, and the licence forbids modifying or disassembling the binary. | S1, S2 | Not used. No legal or technical way to run it in an APK. |
| Camera Remote Command | The PTP / PTP-IP extension the SDK speaks; documented to applicants | **Yes in principle.** It is a wire protocol, and SCAI already speaks PTP over Android USB Host and PTP-IP over Wi-Fi. | S3 | The documentation needs an application, which is **your action** (handoff §4). |
| Sony PTP as implemented by libgphoto2 | Third-party, reverse-engineered names and value tables | Yes; this is what SCAI uses today (Phases 05–17) | O1 | Kept. Every code is capability-gated: it is used only if the camera lists it. |
| Camera Remote API (HTTP/JSON, older Wi-Fi bodies) | Discontinued Sony API | Yes; implemented in Phase 05 (Remote API client) | Phases 05, 16 | Kept for older bodies. |
| Bluetooth LE | Sony's remote / location service | Discovery and the shutter remote only. Not live view or settings. | Phases 05, 13 | Unchanged. |

**Conclusion:** there is no Sony-supported Android library. The best documented route is Sony's own command
reference (S3). SCAI's PTP layer could implement it directly once the documents are obtained. Until then,
SCAI relies on what the camera reports about itself. Each body sends the list of property codes it supports
and, for each, the allowed values (PTP `GetDevicePropDesc` / Sony `SDIO_GetAllExtDevicePropInfo`), so SCAI
shows only those values and never invents one.

## 2. Property codes: what Phase 17.5 changed

Source: libgphoto2 `ptp.h` (`PTP_DPC_SONY_*`, the full list was read) and `config.c` value tables (O1).

| Code | Name | Before 17.5 | After 17.5 | Source of value meanings |
|---|---|---|---|---|
| 0xD0D9 | Image stabilization | "Code 0x…" | Off / On | config.c `sony_image_stabilization` |
| 0xD0DB | Silent mode | not named | Off / On | `sony_silent_mode` |
| 0xD0DF | Shutter type | "Code 0x…" | Auto / Mechanical / Electronic | `sony_shutter_type` |
| 0xD156 | Shutter lag timing | not named | Off / Stable / Fastest | `sony_shutter_lag_timing` |
| 0xD213 | Focus indication | raw number | Unlocked / Focus locked / No focus / Tracking… | `sony_focus_indication` |
| 0xD219 | APS-C / Super 35 crop | not named | Off / On | `sony_sensorcrop` |
| 0xD231 | Live view setting effect | not named | On (1) / Off (2), inverted relative to the others | `sony_liveviewsettingeffect` |
| 0xD252 | JPEG quality | not named | Extra fine / Fine / Standard / Light | `sony_300_jpegcompression` |
| 0xD253 | Still file format | not named | RAW / RAW + JPEG / JPEG | `sony_300_compression` |
| 0xD268 / 0xD269 | PC save image size / format | not named | Original / 2M; RAW & JPEG / JPEG only / RAW only / RAW & HEIF / HEIF only | `sony_pc_save_image_size/format` |

**Writing:** these properties become writable exactly when the camera's own property descriptor says they
are, and only to the values the camera lists. That is the existing Phase 07 mechanism. No new commands were
added.

## 3. Codes reviewed and still not used, with reasons

| Item | What the research found | Why it is not used |
|---|---|---|
| **AEL button 0xD2C3** | Declared in ptp.c only as type u16 (enumeration). No code in libgphoto2 ever sends it. | It is not documented whether a press toggles the lock or holds it only while pressed. A lock stuck on would silently freeze exposure. Kept deferred (Phase 13 decision B4). It can be enabled once the Camera Remote Command reference (S3) or an FX30 test shows the behaviour. |
| Picture Profile 0xD23F, Movie file format 0xD241, Recording setting 0xD242, Creative Style 0xD240 | Names only. libgphoto2 has no value table for them. | Value names stay "Code 0x…". The FX30 export plus the camera's menu will name them (hardware plan step 10). |
| S-Log2/3, S-Cinetone, gamma, Cine EI, Base ISO, S&Q frame rate | No property code in ptp.h. The Sony SDK release notes mention Picture-profile settings (v1.07.00) but not their codes. | Not controllable without S3. The *picture* can still be handled: S-Log3 → Rec.709 viewing, the LUT path, and log-aware false colour (new, see the video report). |
| Zoom 0xD214, zoom operation 0xD2DD, zoom status 0xD25B–0xD260 | Named. 0xD214 is commented "might be focal length * 1.000.000". | Shown as raw values in the camera settings list when the camera reports them. Power-zoom control is left untouched, because its units are unverified. |
| Focus step near/far 0xD2D7 / 0xD2D8 | Named, never sent by libgphoto2 | SCAI already drives focus through 0xD2D1 (near/far, Phase 07). |
| Lens information op 0x9223, event 0xC21B | Named only. No parser anywhere in libgphoto2. | Layout unknown. The lens is read from the file's EXIF after transfer instead (lens report). |
| QX properties 0xD60E–0xD6FE | QX-series lens-style cameras | Not relevant to the bodies SCAI targets. |

## 4. Model and firmware differences (documented)

- S1 lists supported bodies per SDK version, for example FX3 "Ver 2.00 or later" and FX6 "Ver 3.00 or later".
  This shows that **firmware gates remote features**. SCAI records the firmware string in every export and
  decides features by what the body reports, not by its model name (Phase 15 evidence levels).
- The S3 notice that "PTP 2" commands may stop working on some models from 2027 means the libgphoto2-style
  control path SCAI uses could break on future firmware. This is recorded as a risk in
  `PHASE_17_5_KNOWN_LIMITATIONS.md`.

## 5. Verification status

| Item | Status |
|---|---|
| Value tables decode the documented numbers | SOFTWARE VERIFIED (`SonyNamedValuesTest`) |
| An FX30 actually reports these codes, with these values | NOT VERIFIED (needs hardware plan step 3) |
| Sony Camera Remote Command contents | NOT ACCESSED (needs your application) |

## Correction, 0.8.0

This research missed the version negotiation of `0x9202` in libgphoto2 (commit `c1d16bd`, 2026-04-04): SCAI kept asking for 2.00, in which
cameras since about 2020 report only some 36 properties. See [PROTOCOL_LEVELS](../PROTOCOL_LEVELS.md).
