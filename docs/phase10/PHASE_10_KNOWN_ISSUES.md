# Phase 10 — Known Issues

Severity: **Critical** (crash, data loss, or wrong result presented as correct) · **High** (feature
unusable in a common case) · **Medium** (wrong or degraded in a specific case) · **Low** (cosmetic,
documentation, or rare).

**No Critical issue is open.** No Phase 10 feature has been tested on a phone or with a camera; every
hardware item is NOT VERIFIED.

## Open

| ID | Severity | Issue | Evidence / impact | Proposed handling |
|---|---|---|---|---|
| P10-K1 | High (unverified) | It is unknown whether FX30 remote live view carries S-Log3 / S-Gamut3.Cine, or a Rec.709 preview, when the camera records S-Log3 | If the camera sends a 709 preview, an S-Log3 → 709 LUT or SCAI's S-Log3 view will look wrong (too much contrast). SCAI cannot read this from the protocol. | Hardware session step H10-3 (handoff): compare a grey card in SCAI with the camera's own screen, Gamma Display Assist on and off |
| P10-K2 | Medium | All-features-on (LUT + all scopes + all overlays + sharpening) exceeds the 33 ms frame budget on the 4-core host: 46 ms p50, 33 fps maximum, 174 % CPU | Latency is bounded by the latest-frame mailbox and frames are dropped rather than queued, but a slower phone will show lower fps in this combination | Measure on the phone. If it is too slow, implement a GPU LUT first (handoff §3) |
| P10-K3 | Medium | Full vs legal range of the live-view JPEG is not known | If the FX30 encodes 16–235, scopes read about 6 % high at black and low at white, and range-specific LUTs are offset | Hardware step H10-4: black cap and white clip → read the waveform in 8-bit codes |
| P10-K4 | Medium | With a LUT on, frames more than 10 % wider than the processing width (default 960 px) are displayed at processing width | Lower display resolution with a LUT on large frames; the before/after left half is at full resolution, so the halves differ in sharpness | Raise the processing width in Settings, or a GPU LUT on the full frame (handoff §3) |
| P10-K5 | Low | 33-point trilinear LUTs approximate steep curves near black: up to about 14 codes for a gamma-1/2.2 curve below code 8 (measured) | A property of trilinear 33³ LUTs, not of SCAI; ≤ 2 codes above code 32 | Use 65³ LUTs for critical work; tetrahedral interpolation could be considered later |
| P10-K6 | Low | Before/after split and display sharpening are not available on the USB video (UVC) path | That path shows a TextureView; a LUT applies, but there is no original frame to split | Not planned unless UVC monitoring is used |
| P10-K7 | Low | The vectorscope is BT.709 on 8-bit JPEG chroma; it is not a measurement of the recorded 10-bit 4:2:2 signal | JPEG chroma subsampling smears chroma at edges | Documented in the UI caption and in the Colour Processing Architecture §5 |
| P10-K8 | Low | With three or more scope panels on a portrait phone, the scope dock runs past the right edge; the extra panels are reached by swiping the dock sideways (existing behaviour from before Phase 10). Seen in `phase10_monitor_lut_split_scopes.png`. | A user may not notice the third panel | Consider wrapping, or Small size by default when 3+ panels are on; check on the phone (H10-9) |
| P10-K10 | Low | No GPU path; GPU usage is not measured | Shader code cannot be run or tested on this build computer | Handoff §3 |
| P10-K11 | Low | "Reset view" also sets the input profile to Rec.709 | A user monitoring S-Log3 with the tone view must re-select S-Log3 after a reset. This is intentional ("back to the picture as received") but may surprise. | Confirm with the user |

## Corrections to earlier reports

| ID | Correction |
|---|---|
| P9-K7 (Phase 09) | Phase 09 stated that "the project has no Compose UI test dependency". **That was wrong.** The project uses `compose-ui-test` with Roborazzi (`ScopesRenderTest`, `UiScreenshotTest`). Phase 09's new controls could have been screenshotted. Phase 10 used this to render the new scopes and found and fixed two defects (clipped "0" label; a test fixture mixing zoom levels). |

## Fixed during Phase 10

| Issue | Fix | Test |
|---|---|---|
| 1D LUT table cache: two fields (intensity key and tables) written separately could be read inconsistently by the helper thread during banded application | One volatile holder for key and tables | `bandedApplicationEqualsSinglePassFor1dAnd3d` |
| Fixed-point 3D path clamped before blending at partial intensity (up to 10 codes off for LUTs with values outside 0–1) | Blend in 1/4096 units before clamping, as the reference does | `fixedPoint3dPathMatchesFloatReference` |
| Waveform "0" label clipped at the bottom of the panel | Labels measured and kept inside | `ScopesRenderTest.phase10Scopes` (visual) |
| LUT library had no import button of its own (found while writing this report) | "+" (Import LUT) button in the library header, same validated import | `phase10_lut_library.png` |
| LUT information preview drew a tiny thumbnail instead of filling its 16:9 box (seen in the Phase 10 screenshot) | Image fills the box (ContentScale.Fit) | `phase10_lut_information.png` |
| Files under 1 KB showed as "0 KB" | Bytes shown below 1 KB | same screenshot |
| Vectorscope caption "75 % colour" was read as a `% c` format specifier by the translation check (first full build: 1 failure of 426) | Reworded to "colour bars at 75 %" | `TranslationFormatTest` |
| Diagnostics export did not show LUT cost or the active colour view | Added `LUT last … ms` and `Colour view:` lines | `AppIntegrationTest` |

## Still open from earlier phases (unchanged)

- Phase 08 Option B (UI note explaining that live view pauses during capture transfer): awaiting your decision.
- P8-K10: flaky Phase 06 scheduling threshold under parallel lint load (passed in Phases 09 and 10 so far).
- All hardware items from Phases 06–09: NOT VERIFIED.
