# Phase 17.5 — Camera feature implementation report

All results below come from unit tests, Robolectric tests or the build host. **No camera or phone was used.**
Source IDs refer to `PHASE_17_5_OFFICIAL_DOCUMENTATION_INDEX.md`; decisions to
`PHASE_17_5_IMPLEMENTATION_DECISION_LOG.md`.

## 1. Changed and new source files

| File | Change |
|---|---|
| `core/sony/SonyProps.kt` | 8 new property constants; value tables for 11 properties from libgphoto2 (O1); focus indication formatted |
| `core/media/M2tsDataSource.kt` (new) | AVCHD 192-byte packet → 188-byte MPEG-TS `MediaDataSource` |
| `core/media/ArwDecoder.kt` (new) | Basic Sony ARW decoder (uncompressed + cRAW), aligned with LibRaw (O3) |
| `core/media/DecoderSupport.kt` (new) | Phone decoder / HEIF report for the diagnostics export |
| `core/analysis/MonitorTools.kt` | `FalseColorTool.tableFor/bandsFor` for S-Log3 / HLG signals |
| `core/analysis/FrameAnalyzer.kt` | Uses the curve-specific false-colour table |
| `core/connection/ConnectionManager.kt` | Appends the decoder report to the export |
| `ui/screens/LibraryScreen.kt` | AVCHD player, MXF message, video error text, "Decode RAW data" button |
| `ui/screens/MonitorScreen.kt` | False-colour legend follows the curve in use |
| `ui/Vi.kt` | Vietnamese text for every new string |
| `app/build.gradle.kts`, `RELEASE_NOTES.md` | 0.6.5-beta (13) |

New tests: `M2tsDataSourceTest` (3), `SonyNamedValuesTest` (3), `ArwDecoderTest` (9, 1 opt-in timing skipped),
`DecoderSupportTest` (2), `LogFalseColorTest` (3).

## 2. Feature by feature (priority order of the brief)

| # | Feature area | Phase 17 status | Research | Phase 17.5 work | Tests | Hardware |
|---|---|---|---|---|---|---|
| 1 | USB / Wi-Fi / BT connectivity | Implemented, HW not verified | S1–S3: no Android SDK; Camera Remote Command is PTP/PTP-IP (what SCAI speaks) | No code change needed; route confirmed; S3 application prepared (handoff §4) | Existing suites pass | NOT VERIFIED |
| 2 | Live view | Implemented, HW not verified | — | Unchanged (Phase 14 pipeline); decoder report helps diagnose the phone side | Benchmarks (build report) | NOT VERIFIED |
| 3a | Photo controls (ISO, f, shutter, EV, WB, focus, drive) | Implemented | O1 | Shutter type, silent mode, shutter lag, IS, crop, JPEG quality, file format, PC save size/format now **named** | `SonyNamedValuesTest` | NOT VERIFIED (step 3) |
| 3b | Video controls | Partial | O1, S1 | See video report: names where tables exist; S-Log/Cine EI/Base ISO/AEL still not controllable | — | NOT VERIFIED |
| 4 | Capture / transfer / storage | Implemented | — | Unchanged; file format names in capture summary | Existing suites | NOT VERIFIED |
| 5 | Monitoring accuracy | Implemented | R1, O4 | **Fixed:** S-Log3/HLG false colour now in scene stops (was up to ~1.5 stops off) | `LogFalseColorTest` | NOT VERIFIED (step 9) |
| 6 | GPU | Not implemented | A6 | Deferred with plan (D17.5-5) | — | — |
| 7a | RAW | Embedded preview only | O2, O3 | **New:** real ARW decode (uncompressed, cRAW), opt-in, labelled uncalibrated | `ArwDecoderTest` | NOT VERIFIED (step 7) |
| 7b | AVCHD (.MTS/.M2TS) | Unsupported | A1, A2 | **New:** plays through `M2tsDataSource` | `M2tsDataSourceTest` | NOT VERIFIED (step 12) |
| 7c | MXF / ProRes / R3D / BRAW | Unsupported | A1, O5, O6, B1, D1 | Clear viewer message; FFmpeg route documented (D17.5-6) | — | UNSUPPORTED on platform |
| 7d | HEIF / HEVC 10-bit | Device-dependent | A1, A3 | Decoder report in export | `DecoderSupportTest` | NOT VERIFIED (step 2) |
| 8 | Camera / lens compatibility | Documented support only | S1, S5, lens report | Matrix updated with 17.5 feature deltas | Phase 15 suites | NOT VERIFIED |

## 3. What was implemented, and what it is not

- **ARW decode** is a real decode of the sensor data: unpacking, Sony tone curve, black/white levels, crop,
  2×2 demosaic by superpixel, grey-world white balance, sRGB gamma. It is **not** a calibrated converter: no
  camera colour matrix, no lens correction, output ≤ 3000 px long edge. The viewer says so in the status pill.
  Lossless-compressed (LJ92) and tiled files are refused with a reason, and the embedded preview stays.
- **AVCHD** works by repacking; it does not add a decoder. Whether the phone can decode AVCHD's H.264 High
  profile is reported by the decoder report.
- **Named values** are only applied to the numbers the camera itself offers; unknown numbers still show as
  "Code 0x…". No new commands are sent.
- **Log false colour** changes only log signals; Rec.709 output is byte-identical to Phase 17 (tested).
