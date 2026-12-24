# Phase 11 camera compatibility matrix

**No camera was connected during Phase 11. Every body and every feature is "Not Yet Verified" on hardware.** No body is claimed as supported.

## 1. How it is decided

Same two-question model as in Phase 07:

| Question | Source | Values |
|---|---|---|
| What does the connected camera report **now**? | `ControlSupport.evaluate` (controls) and `WorkflowSupport.evaluate` (modes, cinema features), from the session's properties and capabilities, never from the model name | Fully / Partially / Unsupported |
| Confirmed on a physical body? | `CompatibilityRegistry` | **Not Yet Verified** for every body |

The app shows the live answer under **Control → Photo/Video → Support**, and the diagnostics export prints it.

## 2. Per workflow capability (SCAI capability by connection; hardware: NOT VERIFIED)

R = available when the camera reports it; P = partial; U = SCAI has no command; — = not on that path.

| Capability | USB PTP (PC Remote) | Wi-Fi PTP/IP | Wi-Fi Remote API | USB streaming (UVC) | Bluetooth |
|---|---|---|---|---|---|
| Photo modes (Auto/P/A/S/M) | R | R | R | — | — |
| Video modes (Movie P/A/S/M) | R (if listed) | R | R (shoot mode still/movie) | — | — |
| S&Q mode | P | P | — | — | — |
| HFR mode | R (if listed) | R | — | — | — |
| Exposure controls | R (Phase 07) | R | R | — | — |
| Exposure index | R / P | R / P | — | — | — |
| Exposure lock | U | U | U | — | — |
| Focus controls | R (Phase 07) | R | R (subset) | — | — |
| Focus magnifier (camera) | U | U | U | — | — |
| White balance, Kelvin, shift | R (Phase 07) | R | R (no shift) | — | — |
| Picture profile | P (raw codes) | P | — | — | — |
| S-Log / S-Cinetone / HLG | U | U | U | — | — |
| Cine EI / Cine EI Quick / base ISO | U | U | U | — | — |
| Record setting (res/fps/bitrate) | P | P | R (named by API) | — | — |
| Codec / format | P | P | R | — | — |
| Project frame rate | U | U | U | — | — |
| Start / stop recording | R | R | R | — | R (button only, unconfirmed) |
| Presets | R (values the body reports) | R | R | — | — |
| Strip layout | SCAI-only | SCAI-only | SCAI-only | SCAI-only | SCAI-only |
| LUT preview | SCAI-only | SCAI-only | SCAI-only | SCAI-only | — |

## 3. Per body

| Body | Firmware tested | Photo workflow | Video workflow | Cinema features | Presets |
|---|---|---|---|---|---|
| **FX30** (primary) | none | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED (expected Partial/Unsupported per §2) | NOT VERIFIED |
| FX3, α7 IV, α6700, ZV-E1 and other current bodies | none | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| PC-Remote-generation bodies (α7 III, α6400, …) | none | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED | NOT VERIFIED |
| Remote API bodies (α6000/6300/6500, α7 II family, …) | none | NOT VERIFIED | NOT VERIFIED | Unsupported in the API | NOT VERIFIED |

The FX30 is a cinema-line body with Cine EI and S&Q in its menus, but **SCAI cannot control those over PTP until their property codes are known.** The protocol limit is reported in the cinema matrix §3.

## 4. Extending to other bodies

Nothing in Phase 11 is keyed on a model name:

- Modes come from the body's own value list.
- Cinema rows depend on the properties the body reports.
- Presets store the body's own value keys and warn when applied to another model.

A new body needs no Phase 11 code. It only needs its hardware results recorded in `CompatibilityRegistry` after testing.
