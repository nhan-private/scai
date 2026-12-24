# Phase 07 camera compatibility matrix

**No camera was connected during Phase 07. Every hardware result is NOT VERIFIED.** No body or feature has been moved to a verified state (`CompatibilityRegistryTest` and `ControlSupportTest` enforce this).

## 1. How support is decided

Two separate answers per feature:

| Question | Source | Values |
|---|---|---|
| What does the connected camera report **now**? | `ControlSupport.evaluate` on the session's reported properties and capabilities; never from the model name | **Fully Supported** (reported and changeable), **Partially Supported** (read-only in the current mode, relative steps only, only part reported, or values without documented meaning), **Unsupported** (not reported on this connection or mode, or SCAI has no documented command) |
| Has it been confirmed on a physical body? | `CompatibilityRegistry` hardware results | **Not Yet Verified** for every feature and body |

The live table for a connected camera is printed in **Connect → Info → Export diagnostics** ("Control support …"). The UI shows only controls whose property the camera reports.

## 2. Feature × connection path (SCAI capability; hardware: NOT VERIFIED)

Legend: **R** = available when the camera reports it on that connection; **P** = partial; **—** = not available on that path; **U** = unsupported by SCAI (no documented command).

| Feature | USB PTP (PC Remote) | Wi-Fi PTP/IP | Wi-Fi Remote API (older bodies) | USB Streaming (UVC) | Bluetooth |
|---|---|---|---|---|---|
| Exposure mode (Auto/P/A/S/M) | R | R | R | — | — |
| ISO (incl. AUTO) | R | R | R | — | — |
| Aperture | R | R | R | — | — |
| Shutter speed | R | R | R | — | — |
| Exposure compensation | R | R | R | — | — |
| Exposure index | R (often read-only) | R | — | — | — |
| Metering mode | R | R | — | — | — |
| Focus mode (AF-S/AF-A/AF-C/DMF/MF as listed) | R | R | R | — | — |
| Focus area | R | R | — | — | — |
| Focus point / touch AF | R (if AF-area-position control reported) | R | R (if the API lists touch AF) | — | — |
| Manual focus drive | R (if near/far control reported) | R | — | — | — |
| Focus magnifier | U | U | U | — | — |
| White balance (Auto/presets) | R | R | R | — | — |
| Kelvin | R | R | R | — | — |
| WB shift (A–B, G–M) | R | R | — | — | — |
| Custom WB capture | U | U | U | — | — |
| Drive mode (single/continuous/self-timer/bracket) | R | R | R (+ separate self-timer) | — | — |
| Image quality / file format (JPEG/RAW/RAW+JPEG/HEIF as listed) | R | R | R | — | — |
| Image size, aspect ratio | R | R | — | — | — |
| Movie file format | P (raw codes) | P | R (named by the API) | — | — |
| Movie record setting (resolution + frame rate + bitrate) | P (raw codes) | P | R (named by the API) | — | — |
| Picture profile (S-Log only as an unnamed code) | P (raw codes) | P | — | — | — |
| Cine EI / base ISO | U | U | U | — | — |
| Start / stop recording | R | R | R | — | R (button only, no confirmation) |
| Shutter release | R | R | R | — | R (button only) |
| Read camera state / body-side changes | R (events + poll) | R | R (event stream) | — | — |

## 3. Per body

| Body | Path tested | Control result |
|---|---|---|
| **FX30** (primary test body) | none | **NOT VERIFIED**: needs the hardware session (handoff §2) |
| Other Creators'-generation bodies (FX3, α7 IV, α6700, ZV-E1, …) | none | NOT VERIFIED |
| PC-Remote-generation bodies (α7 III, α6400, α9 II, …) | none | NOT VERIFIED |
| Remote API bodies (α6000/6300/6500, α7 II family, …) | none | NOT VERIFIED |

**Firmware tested:** none. `CameraIdentity.firmware` is recorded at connect and shown in diagnostics, so the first export will name it.

## 4. What the FX30 export will settle

| Export item | Settles |
|---|---|
| "Control support" table | Which features the FX30 reports as Full / Partial / Unsupported over USB and Wi-Fi |
| "Properties (n)" list | Every property code the FX30 reports, including codes SCAI does not name yet (candidates for Cine EI, base ISO, magnifier) |
| "Setting changes: DeviceBusy retries N" | Whether the FX30 answers busy to setting changes |
| Error messages after a change | Whether changes are refused, ignored or not confirmed |
