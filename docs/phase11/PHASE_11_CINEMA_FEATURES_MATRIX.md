# Phase 11 cinema features matrix

**Hardware: NOT VERIFIED for every row.** The level is decided by `WorkflowSupport.evaluate` from what the connected camera reports, never from the model name. The app shows the same table under **Control → Photo/Video → Support**, and the diagnostics export prints it ("--- workflow (Phase 11) ---").

## 1. Feature matrix (SCAI over USB PTP / Wi-Fi PTP/IP)

| Feature | Level when the camera reports it | Level when it doesn't | Evidence / reason |
|---|---|---|---|
| Picture Profile | **Partial** with raw codes; Full only if the session names the values | Unsupported | PTP 0xD23F; values are unnamed codes on the PTP path |
| S-Log2 / S-Log3 / S-Cinetone / HLG | **Unsupported** (cannot be identified or set) | Unsupported | The gamma is configured inside a picture-profile slot on the camera. No property reporting the gamma is known. Selecting a slot is possible, but SCAI cannot tell which gamma that slot uses |
| Gamma / colour mode | **Unsupported** | Unsupported | No documented property known |
| Cine EI | **Unsupported** | Unsupported | No documented property code known (Phase 07) |
| Cine EI Quick | **Unsupported** | Unsupported | Same |
| Base ISO | **Unsupported** | Unsupported | Same |
| Exposure Index (EI) | Full if writable, Partial if read-only | Unsupported | Property reported per mode |
| Recording frame rate / resolution / bitrate | **Partial** | Unsupported | One combined Sony record setting, raw codes |
| Codec / recording format | Partial with raw codes, Full if named and writable | Unsupported | Movie file format property |
| Project (system) frame rate | **Unsupported** | Unsupported | No documented property code known |
| Slow & Quick Motion | **Partial** (S&Q modes selectable) | Unsupported | S&Q exposure modes are known; the S&Q frame rate property is not |
| Start / stop recording | Full | Unsupported | `Capability.MOVIE_RECORD`; state shown only when confirmed (Phase 08) |
| LUT Preview | Full (SCAI display only) | — | Phase 10; never sent to the camera |
| Exposure lock (AEL) | **Unsupported** | Unsupported | Only the indication property 0xD217 is known; no command |

None of these rows is claimed as "Fully Supported" on any physical body. `hardwareVerified` is false for every item, and `cinemaFeaturesAreNeverClaimedWithoutAKnownCommand` enforces it.

## 2. Remote API (older Wi-Fi bodies)

Older bodies on the Remote API have no picture-profile, Cine EI or S&Q control in that API, so these rows are Unsupported there. Movie format and record quality may be named by the API (Phase 07 matrix).

## 3. Protocol limits and proposal (not implemented)

The brief says to report protocol limits with evidence before building a workaround. The evidence:

- **Missing property codes.** SCAI's Sony property table (`SonyProps.kt`) has no code for Cine EI, base ISO, project frame rate, S&Q frame rate or gamma.
- **Unnamed values.** Picture-profile, record-setting and file-format values are listed in `rawValueCodes`, so they show as "Code 0x…".

**Proposal** (as in the Phase 07 handoff):

1. Export diagnostics from the FX30 (its "Properties (n)" list shows every code the body reports, including unnamed ones).
2. Change one setting at a time on the camera menu and export again.
3. Map the codes that change.

Only codes confirmed this way would be added. Nothing has been guessed.
