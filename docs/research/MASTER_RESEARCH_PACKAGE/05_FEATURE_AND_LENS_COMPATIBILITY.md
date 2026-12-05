# 05 · Feature and lens compatibility

Detail:
- Features: [RELEASE §5](../../RELEASE.md#5-feature-lists), [PHOTO_CONTROLS](../../PHOTO_CONTROLS.md), [VIDEO_CONTROLS](../../VIDEO_CONTROLS.md), [MONITORING](../../MONITORING.md), [MEDIA](../../MEDIA.md), [LIVE_VIEW](../../LIVE_VIEW.md), [CONNECTIVITY](../../CONNECTIVITY.md)
- Lenses: [SONY_LENS_ECOSYSTEM_COMPATIBILITY](../SONY_LENS_ECOSYSTEM_COMPATIBILITY.md) (the thinnest report: Sony licensing pages and third-party maker documentation could not be read)

## Status columns

- **Implemented:** the code exists (VERIFIED).
- **Tested:** JVM or simulator (VERIFIED), or EMU = the Android 10 emulator with a simulated camera (VERIFIED).
- **Camera:** behaviour on a real Sony body. It is **UNVERIFIED for every row.**

## 1. Feature matrix

| Feature | Impl. | Tested | Camera | Notes / source of command knowledge |
|---|---|---|---|---|
| USB PC Remote (PTP) | ✔ | JVM (no USB device here) | UNVERIFIED | Opcodes from libgphoto2 (OBSERVED, community) |
| Wi-Fi PTP/IP | ✔ | JVM + EMU | UNVERIFIED | No SSH → fails with Access Authen. On (OFFICIAL V6) |
| Legacy Remote API | ✔ | JVM simulator | UNVERIFIED | 2013–2016 bodies |
| USB MTP card browse/import (incl. movies) | ✔ | JVM | UNVERIFIED | Mp4 format code corrected to 0xB982 (B9). B8 (full re-enumeration every 3 s) status not re-checked |
| Bluetooth LE remote (shutter/record) | ✔ | none on air | UNVERIFIED | freemote codes 0x0106–0x010F; filter byte 0x03 (OBSERVED C4). FX30 not in its list |
| Auto-reconnect, diagnostics | ✔ | JVM | UNVERIFIED | 6-attempt backoff. No reconnect to the last camera at launch (Low) |
| Live view, recovery, zoom/pan, guides, desqueeze | ✔ | JVM + EMU | UNVERIFIED | Pinch zoom is digital. No focus frames over PC Remote |
| Touch AF | ✔ | JVM | UNVERIFIED | 0xD2DC on a 640×480 grid; mapping unverified (Low) |
| USB Streaming / HDMI capture source | ✔ | none | UNVERIFIED | Camera2 EXTERNAL per phone (OFFICIAL A9) |
| Histogram, RGB histogram, waveform/parade, vectorscope, false colour, zebra, peaking, exposure meter, LUT preview/manage, magnification, audio meters | ✔ | Unit-tested on synthetic frames | UNVERIFIED | On 8-bit JPEG live view. JPEG q50–90 changes luma ≤ 1 code, vectorscope ≤ 1–2 px, 0 false peaking (VERIFIED, synthetic) |
| Picture profile read | ✘ | – | – | Not readable. The input profile (log→709 curve) is set by hand |
| Exposure mode, ISO (+Auto), aperture, shutter, EV, EI | ✔ | JVM (read-back) | UNVERIFIED | Aperture read-only in S and some modes. FX30 still-property set unknown |
| WB (presets, Kelvin, shift) | ✔ | JVM | UNVERIFIED | WB shift / focus area 0xD21C/0xD210/0xD22C unverified |
| Focus mode, area, tracking; MF drive 0xD2D1 | ✔ | JVM | UNVERIFIED | Magnification is digital |
| Metering, DRO, drive, bracketing, self-timer | ✔ | JVM | UNVERIFIED | Self-timer codes 0x8005 = 2 s, 0x8003 = 5 s, 0x8004 = 10 s (corrected) |
| Record start/stop | ✔ | JVM + EMU | UNVERIFIED | 0xD2C8 2/1. 0xD21D values learned by `MovieStateTracker` (3 s confirm) |
| Movie format, recording setting, picture-profile selection | ✔ | JVM | UNVERIFIED | 0xD241/0xD242/0xD23F/0xD255 are names only. No separate codec/bitrate. Focus transition unsupported |
| Movie modes P/A/S/M, HFR, S&Q | ✔ | JVM | UNVERIFIED | Value tables corrected: 0x8050–54, 0x8080–83, 0x8084–87 |
| Photo/Video switch | partial | – | – | Changes SCAI's buttons only; does not switch the camera mode |
| Remote capture: single, burst, self-timer, bracket hold, confirmation thumbnail | ✔ | JVM + EMU (RAW+JPEG → Gallery) | UNVERIFIED | |
| Auto transfer → Gallery / private / SAF folder; verification; dedupe; recovery | ✔ | JVM (Robolectric) + EMU | UNVERIFIED | Android 10 SIZE=0 bug fixed (Critical, STEP 10) |
| Movie transfer in PC Remote mode | ✘ | – | – | The camera does not offer it. Use MTP or Wi-Fi |
| Live view / settings / files over Bluetooth | ✘ | – | – | Bluetooth is shutter/record only |
| Wi-Fi with Access Authen. On (SSH) | ✘ | – | – | Undocumented handshake. Gated (Correction Plan Phase 11) |
| Lens identity | ✘ | – | – | 0x9223 layout unknown |
| Absolute zoom / focus position | ✘ | – | – | SDK only (zoom lists FX30; focus position only 7CR/7CM2) |

## 2. Lens compatibility (three layers)

| Layer | Reachable by an external app? | Tag |
|---|---|---|
| 1. Body functions (exposure, drive, WB, focus mode, SteadyShot on/off, correction on/off, REC) | Yes, via the remote protocol, as far as the body reports them | OFFICIAL (S2/S3) |
| 2. Lens functions mediated by the body (aperture, AF, focus position, zoom, correction data, lens identity) | Partly: only what the body exposes | OFFICIAL (S1) / UNVERIFIED (FX30 PTP) |
| 3. Lens-specific features (switches, rings, focus-hold, lens firmware) | **No documented path** | UNVERIFIED (absence of evidence) |

**An Android app never talks to the lens.** It only sees what the body reports (OFFICIAL/INFERRED).

| Function | FX30 status | Evidence |
|---|---|---|
| Aperture | Partly supported (body property; range depends on the lens) | VERIFIED code; camera UNVERIFIED |
| AF mode | Partly supported; third-party lens AF-mode coverage unknown | UNVERIFIED |
| Focus distance readout | Not for FX30: SDK Focus Position lists ILCE-7CR/7CM2 only and needs per-lens learning | OFFICIAL S1 |
| Power zoom | SDK absolute zoom lists FX30 (Ver. 1.13.00): **desktop SDK only** | OFFICIAL S1 |
| Lens identity / metadata | Unknown (0x9223 named in libgphoto2; layout not seen) | OBSERVED C1 |
| SteadyShot / lens correction | Camera functions. Correction only on "automatic compensation compliant" lenses. Manual SteadyShot focal length 8–1000 mm | OFFICIAL S3f (TP1000882810, TP1000885415) |
| Adapters | "may not be able to use… auto-focus with certain lenses" | OFFICIAL S3f (TP1000844054) |
| Sigma, Tamron, Samyang, Viltrox, Zeiss, Laowa, Tokina… | **Unknown**: no maker documentation read | UNVERIFIED |

**Rules (from the lens report):**
- Show a control only if the camera reports it and allows it to be written.
- Never name or assume a lens before real data exists.
- Never claim focus distance, correction control or switch control.
- Explain missing controls instead of hiding them.
- Collect evidence from Sony and third-party lenses on the FX30 before writing any lens logic (H12).
