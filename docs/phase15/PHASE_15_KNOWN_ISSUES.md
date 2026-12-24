# Phase 15 — Known issues

Severity: Critical / High / Medium / Low. No Critical issue is open.

## New or changed in Phase 15

| ID | Severity | Issue | Status |
|---|---|---|---|
| P15-D1 | Medium | Unknown model strings were matched to an older model by prefix (α7 V shown as the 2013 α7; would also hit any future "ILCE-7S…", "ILCE-9M…" body). Wrong name, generation and documented rows on the Connect screen and in diagnostics; capabilities unaffected | **Fixed** (longest separator-prefix rule), tests added |
| P15-K1 | High (verification gap) | No camera model is physically tested; the whole matrix is DOCUMENTED SUPPORT at best | Needs the hardware sessions in the handoff |
| P15-K2 | Medium (unverified) | The model string some bodies report is unknown (FX6: `ILME-FX6V` vs `ILME-FX6`; possible suffixes) | Hardware procedure records the string; unknown strings show as unknown (safe) |
| P15-K3 | Medium | The diagnostics export has no average or percentile display latency (only the last frame's arrival → display) | Procedure uses a slow-motion video for glass-to-glass latency; percentile tracker proposed for Phase 16 |
| P15-K4 | Low | No GPU utilisation is measurable from an Android app; the export reports CPU only | Documented; GPU time could be estimated only with a GPU path (not built) |
| P15-K5 | Low | The α7 V row's Wi-Fi PTP/IP entry is inferred from its menu structure, like other Creators bodies | DOC; hardware check in the procedure |
| P15-K6 | Low | `HardwareResults.ALL` must be edited by hand when exports arrive | By design (D15-9) |
| P15-K8 | Medium (unverified on phone) | The LUT library dialog never lets Compose idle under Robolectric since 2026-12-15 (bisected to its search `BasicTextField`; the same code passed on 2026-12-14 and now fails on Phase 14's commit too). The dialog test is disabled with a reason; app code unchanged | Hardware step: open LUT library on a phone, check it is smooth and the battery/CPU stays calm |
| P15-K7 | Low | Lens names and focal length are not read in a live session (D10) | Unchanged; EXIF after transfer only |

## Carried over (unchanged)

| ID | Severity | Issue |
|---|---|---|
| K-LV | High → pending verification | The user's ~4 fps on several bodies; cause not yet measured by an export |
| P14-K1 | Medium | "Everything + LUT" near the 30 fps limit on the build computer; a phone will likely be slower (EST) |
| P9/P10 CPU-only monitoring | Medium | Phone cost unknown; GPU path deferred |
| P7-K1 / P11-K2 | Medium | Picture profile, movie format and record setting shown as raw codes |
| P11-K1, P11-K3, P7-K2 | Medium | Cine EI, base ISO, gamma, S&Q, exposure lock, custom WB capture not controllable |
| P8-K1 | Medium | Live view pauses while a capture downloads over PTP |
| P10-K1 / K3 | High / Medium (unverified) | S-Log in live view; full vs legal range |
| P12-K1 / K2 | Medium | Phone decoding of HEIF/RAW/video; maker-note fields |
| P13-K1 … K5 | Medium–Low | Focus magnifier unverified and others (see Phase 13) |
| P6-K1 / P11-K6 | Medium | Body-side changes take up to about 2 s to appear |
| P14-K2 … K8 | Low | Benchmark noise, battery current units, thermal headroom availability (see Phase 14) |
| K-10 / D14 | **User action** | Release keystore exists only in this cloud session's scratchpad |
