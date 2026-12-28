# Phase 17.5 — Video and cinema feature report

Each feature is listed with its status before and after Phase 17.5, and with the research behind any change.

| Feature | Phase 17 status | Research (sources) | Phase 17.5 result | Verification |
|---|---|---|---|---|
| Record start/stop | IMPLEMENTED — HW NOT VERIFIED | — | Unchanged | SIMULATED TEST ONLY |
| Resolution / fps / bitrate (recording setting 0xD242) | PARTIAL ("Code 0x…") | O1 has names but no value table; the Sony SDK mentions the setting without codes (S1) | Unchanged: values come from the camera, names need the FX30 export | SOFTWARE VERIFIED (list/select); names NOT VERIFIED |
| Codec / file format (0xD241) | PARTIAL | same | Unchanged | same |
| Picture Profile (0xD23F) | PARTIAL | same | Unchanged | same |
| S-Log2/S-Log3/S-Cinetone/gamma as a *setting* | UNSUPPORTED | No property code in O1. The SDK notes say "Picture profile settings" (v1.07.00) without codes. S3 may document it (application needed). | Still not controllable | UNSUPPORTED until S3 is obtained |
| S-Log3 *picture handling* | Implemented: S-Log3 → Rec.709 view, LUT | O4 confirms the S-Log3 constants | **Improved:** false colour on the S-Log3 signal now uses scene stops (below) | SOFTWARE VERIFIED |
| Cine EI / Cine EI Quick / Base ISO / project frame rate | UNSUPPORTED | No code in O1 or S1 | Unchanged. The exposure index property 0xD216 is still shown when reported. | UNSUPPORTED (without S3) |
| S&Q mode | PARTIAL (modes selectable) | O1 exposure-program tables (S&Q P/A/S/M, HFR, Interval REC) were already in SCAI | Unchanged. The S&Q frame-rate property code is unknown. | SOFTWARE VERIFIED (mode names) |
| AEL | UNSUPPORTED | 0xD2C3 is declared u16 in ptp.c, never sent by libgphoto2 (O1) | Still not sent (toggle vs hold is unknown; a stuck lock is risky). AE-lock *indication* 0xD217 is shown. | UNSUPPORTED (deferred) |
| Shutter type, silent mode, IS, APS-C/S35 crop | Raw codes / not named | O1 value tables | **Named** (Sony protocol report §2) | SOFTWARE VERIFIED |
| AVCHD playback | UNSUPPORTED | A1, A2 | **Implemented** (codec report §2) | SOFTWARE VERIFIED; phone NOT VERIFIED |
| MXF playback | UNSUPPORTED | A1 (no extractor), O5/O6 (FFmpeg can) | Explained in the viewer; FFmpeg route documented | UNSUPPORTED on platform |

## 3. Log-aware false colour (new)

**Problem found in source.** When scopes measure the *camera signal* (`ScopesSource.Signal`) and the input is
S-Log3, `FalseColorTool` applied Rec.709 display bands to S-Log3 code values:
- grey 38–44 % happened to fit S-Log3 18 % grey (≈41 %);
- "Skin / +1 stop" at 52–58 % is +1.4 to +2.2 stops on S-Log3 (S-Log3 +1 stop ≈ 48.5 %);
- "Near clip" 93–97 % sits far above any scene level S-Log3 normally reaches.

**Method (ARRI R1, §2):** zones are defined in scene-linear values relative to 18 % grey and applied to the
encoded signal. ARRI's precomputed LogC3 tables give green ≈ −0.15/+0.13 stop around grey, and pink the
same width around +1 stop.

**Implementation (`FalseColorTool.tableFor/bandsFor`, `FrameAnalyzer`, legend in `MonitorScreen`):**
- for a log signal, each 8-bit code is decoded with Sony's S-Log3 curve (or BT.2100 HLG) to scene stops;
- green = 18 % ± 1/6 stop;
- pink = +1 stop ± 1/6 stop;
- purple = no scene light (at or below the curve's black);
- red = top of the 8-bit signal (253–255);
- ARRI's yellow and blue depend on each sensor's clip point and noise floor, which Sony does not publish per
  body, so they are omitted for log signals rather than guessed;
- the legend shows the zones and code ranges for the curve in use;
- Rec.709 behaviour is byte-identical to before.

**Tests (`LogFalseColorTest`):**
- S-Log3 codes of 0.18 and 0.36 reflectance land in green and pink;
- half a stop away does not;
- the old Rec.709 band would have marked +1.5 stops as "+1 stop";
- black and clip zones are placed correctly;
- the Rec.709 table is unchanged.

**Hardware:** NOT VERIFIED. The hardware plan step 9 compares SCAI's S-Log3 false colour with a grey card at
18 %.
