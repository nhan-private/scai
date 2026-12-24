# Phase 08 camera compatibility matrix (remote shooting and media)

**Hardware verification: NOT VERIFIED for every row.** No physical camera has been connected to SCAI.

## 1. How support is decided

`MediaSupport` (new) works like `ControlSupport` in Phase 07:
- The support level comes only from what the connected session reports: capabilities, connection kind, and whether a recording-state property exists. It never comes from the model name.
- The result is printed in the diagnostics export under "Media support".
- Hardware verification is tracked separately and is "NOT VERIFIED" everywhere.

Brief categories:
- **Fully Supported:** reported, and SCAI has a complete path.
- **Partially Supported:** reported, but limited.
- **Unsupported:** not reported, or the protocol has no way to do it.
- **Not Yet Verified:** applies to every cell, because nothing has been tested on hardware.

## 2. Feature × connection

F = Fully, P = Partially, U = Unsupported (software level). **All cells: Not Yet Verified on hardware.**

| Feature | USB PC Remote | Wi-Fi PTP/IP (PC Remote) | Wi-Fi Remote API (2013–2020 bodies) | USB MTP | Bluetooth |
|---|---|---|---|---|---|
| Remote photo capture | F | F | F | U | P (shutter button only, no confirmation) |
| Remote video recording | F if the body reports its recording state, else P | same | F/P (API status) | U | P (REC button only, never confirmed) |
| Media listing | U | U | F if the camera offers contents transfer | F | U |
| Thumbnails | U | U | P | P (embedded camera thumbnail) | U |
| Photo transfer | F (original of every capture) | F | P (postview; original JPEG when "Original" postview is offered) | F (card import) | U |
| Video transfer | U (protocol limit) | U | P (when the camera offers the format) | F | U |
| RAW transfer | F | F | U (API never sends RAW) | F | U |
| HEIF transfer | F (byte copy if the camera records HEIF) | F | U | F | U |
| Delete on camera | U | U | U (not implemented) | F only if the camera lists DeleteObject | U |

## 3. Per body family (from the Phase 05 registry and `docs/COMPATIBILITY.md`; documented capabilities, not tests)

| Family | Example models | Paths SCAI can use for shooting / media | Hardware |
|---|---|---|---|
| Creators' App generation (2020+) | FX30, FX3, α7 IV, α7S III, ZV-E1 | USB PC Remote ("Remote Shooting"), Wi-Fi PTP/IP with Access Authentication off, USB MTP, BLE remote | NOT VERIFIED |
| PlayMemories / Remote API generation | α7 III, α6400, ZV-1, ZV-E10, α7C | Wi-Fi Remote API, USB PC Remote, USB MTP, BLE | NOT VERIFIED |
| Cinema line, network-only | FX6, FR7 | USB MTP / HDMI only; no remote shooting in SCAI | NOT VERIFIED |

**Sony FX30 (primary test body)**

Firmware tested: none.

The following are **expected from the documentation, not tested**:
- capture and RAW/JPEG/HEIF transfer over USB "Remote Shooting";
- movie recording with the confirmation dependent on the recording-state property;
- movies imported in MTP mode;
- deletion on the camera only if the FX30's MTP DeviceInfo lists DeleteObject, which is unknown.

## 4. What one FX30 session settles

The diagnostics export contains the "Media support" table, the capability list with its evidence, and the DeviceInfo operations. One USB export in Remote Shooting mode and one in MTP mode answer:
- whether a recording state is reported;
- whether DeleteObject is offered;
- the real capture transfer speed.

That speed decides how long live view pauses after each shot (transfer report §4).
