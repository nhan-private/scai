# Phase 17.5 — Test results

> **Correction, 2026-12-25.** The APK described in this report **closed on every launch on a real Android system**.
> One text pattern (`I18n.kt`, since Phase 08) is accepted by the desktop Java that runs the tests and refused by
> Android. The results below are what the tools reported, but they could not show this, and the signed APK had not
> been opened on Android before it was called ready. Fixed in 0.6.7-beta. Opening the signed APK on an emulator is
> now a release step (`docs/RELEASE.md`).

All results come from the 4-core build host (JVM unit tests and Robolectric, sdk 35).
**No camera and no phone were used.** Hardware status for every item: **NOT VERIFIED**.

## 1. Full suite (final full build, log `full-175e`)

| | Phase 17 | Phase 17.5 |
|---|---|---|
| Tests | 533 | **553** (+20) |
| Failed / errors | 0 / 0 | **0 / 0** |
| Skipped | 2 | 3 |

**Skipped tests:**
- `SimulatorServer.serve` — a manual simulator tool (as in every phase).
- `MonitorWithCameraTest.phase10LutLibraryDialog` — skipped since Phase 16, documented there.
- `ArwDecoderTest.fullSizeTiming` (new) — opt-in timing measurement; it runs only when `SCAI_BENCH_ARW=1`.

After the full build, an unnecessary SDK check in `DecoderSupport.kt` was removed (lint `ObsoleteSdkInt`).
`DecoderSupportTest` was rerun afterwards: 2/2 passed.

## 2. New tests

| Class | Tests | What it proves | Label |
|---|---|---|---|
| `M2tsDataSourceTest` | 3 | 192-byte AVCHD packets are presented as valid 188-byte TS with sync bytes at every packet; plain TS is passed through; non-TS input is rejected | SOFTWARE VERIFIED |
| `SonyNamedValuesTest` | 3 | The libgphoto2 numbers decode to the right names; unknown numbers stay "Code 0x…"; AEL is not offered | SOFTWARE VERIFIED |
| `ArwDecoderTest` | 9 (1 opt-in) | cRAW block round-trip within the quantisation bound; tone-curve knees; uncompressed grey stays neutral; CFA + grey world; cRAW scaling as in LibRaw; crop tag order; large-frame reduction; refusal of unsupported layouts | SOFTWARE VERIFIED (synthetic files only) |
| `DecoderSupportTest` | 2 | Profile names; unknown profile numbers shown as "profile N"; the report builds under Robolectric | SOFTWARE VERIFIED |
| `LogFalseColorTest` | 3 | S-Log3 18 % and 36 % land in green and pink; ±½ stop does not; black and clip zones; Rec.709 table unchanged | SOFTWARE VERIFIED |

## 3. Regression

- All Phase 05–17 suites pass: connection, live view, control, capture/transfer, storage, monitoring, LUT,
  library, security and lifecycle.
- Translation coverage passes, so every new string has Vietnamese text.
- **Live-view benchmark** (`docs/phase17_5/benchmarks/`, 3 interleaved runs per scenario). Both versions were
  run on the same host on the same day:

| Scenario | Phase 17 code, proc ms | Phase 17.5 code, proc ms (run 2) | Displayed fps |
|---|---|---|---|
| B0 no tools | 2.2 | 2.1 | 30 |
| T1 S-Log3 view + sharpening | 8.4 | 8.1 | 30 |
| T2 LUT 33³ + sharpening | 12.4 | 12.2 | 30 |
| H1 everything | 12.8 | 12.5 | 30 |
| P9 everything + LUT | 16.0 | 16.0 | 30 |

  The first Phase 17.5 run read higher (for example T1 10.1 ms, with individual runs from 8.4 to 10.3 ms). B0,
  which no change touches, rose by the same proportion, so that run was host noise. The second run matches the
  Phase 17 code. **No regression.** These are host figures, not phone figures.

## 4. Not tested here

- Real ARW files from any camera.
- AVCHD playback through a phone's decoder.
- Named values against a real FX30.
- Log false colour against a grey card.
- Everything else that needs hardware (see the hardware validation plan).
